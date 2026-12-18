package io.github.techtsantana.kiaconnect.core.read

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.ParkLocation
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AccessGrant
import io.github.techtsantana.kiaconnect.core.auth.RequestGate
import io.github.techtsantana.kiaconnect.core.budget.PrepaidPermit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.LocalDate
import java.time.YearMonth
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * [ReadApi] programable para los tests de [VehicleReader]. Imita las reglas de `KiaReadApi`: con un [PrepaidPermit]
 * que se consume no cuenta, pero respeta `isBlocked()`; si el gate dice que no, devuelve [CallOutcome.NotSent] sin «enviar». Cada
 * envío se anota en [sent] (nombre de la operación) y [grants]. Las respuestas salen de [enqueue] y, si no hay, de
 * las fixtures sintéticas. Solo existe bajo `src/test`.
 */
internal class FakeReadApi(private val gate: RequestGate) : ReadApi {

    val sent: MutableList<String> = Collections.synchronizedList(mutableListOf())
    val grants: MutableList<AccessGrant> = Collections.synchronizedList(mutableListOf())
    val gateChecks = AtomicInteger()
    val permitUses = AtomicInteger()

    /** Si no es null, cada envío espera a que se complete (para provocar carreras). */
    @Volatile var hold: CompletableDeferred<Unit>? = null

    /** Si no es null, se llama al empezar cada operación, antes de mirar el permiso o el gate. */
    @Volatile var beforeSend: (suspend (operation: String) -> Unit)? = null

    /** Se completa en el primer envío tras asignarlo. */
    @Volatile var started: CompletableDeferred<Unit> = CompletableDeferred()

    private val queued = HashMap<String, ArrayDeque<CallOutcome<*>>>()

    fun enqueue(operation: String, vararg outcomes: CallOutcome<*>) {
        synchronized(queued) { queued.getOrPut(operation) { ArrayDeque() }.addAll(outcomes) }
    }

    fun count(operation: String): Int = synchronized(sent) { sent.count { it == operation } }

    override suspend fun vehicles(grant: AccessGrant): CallOutcome<List<Vehicle>> =
        send(VEHICLES, grant, null) { ok(vehicleList()) }

    override suspend fun cachedStatus(grant: AccessGrant, vehicle: Vehicle, permit: PrepaidPermit?): CallOutcome<VehicleStatus> =
        send(CACHED_STATUS, grant, permit) { ok(hevStatus()) }

    override suspend fun parkLocation(grant: AccessGrant, vehicle: Vehicle): CallOutcome<ParkLocation> =
        send(PARK_LOCATION, grant, null) { answered(KiaResponseParser.parseParkLocation(Fixtures.read("location_park.json"))) }

    override suspend fun monthTrips(grant: AccessGrant, vehicle: Vehicle, month: YearMonth): CallOutcome<MonthTrips> =
        send(MONTH_TRIPS, grant, null) {
            answered(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month.json"), month))
        }

    override suspend fun dayTrips(grant: AccessGrant, vehicle: Vehicle, day: LocalDate): CallOutcome<DayTrips> =
        send(DAY_TRIPS, grant, null) { answered(KiaResponseParser.parseDayTrips(Fixtures.read("tripinfo_day.json"), day)) }

    override suspend fun drivingHistory(
        grant: AccessGrant,
        vehicle: Vehicle,
        period: DrivingPeriod,
    ): CallOutcome<DrivingHistory> = send(DRIVING_HISTORY, grant, null) {
        answered(KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_30d.json"), period))
    }

    override suspend fun wakeForStatus(grant: AccessGrant, vehicle: Vehicle, permit: PrepaidPermit?): CallOutcome<Unit> =
        send(WAKE, grant, permit) { ok(Unit) }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> send(
        operation: String,
        grant: AccessGrant,
        permit: PrepaidPermit?,
        default: () -> CallOutcome<T>,
    ): CallOutcome<T> {
        currentCoroutineContext().ensureActive()
        beforeSend?.invoke(operation)
        if (permit != null && permit.consume()) {
            permitUses.incrementAndGet()
            if (gate.isBlocked()) return CallOutcome.NotSent
        } else {
            gateChecks.incrementAndGet()
            if (!gate.tryAcquire()) return CallOutcome.NotSent
        }
        sent += operation
        grants += grant
        started.complete(Unit)
        hold?.await()
        val next = synchronized(queued) { queued[operation]?.removeFirstOrNull() } as CallOutcome<T>?
        return next ?: default()
    }

    companion object {
        const val VEHICLES = "vehicles"
        const val CACHED_STATUS = "cachedStatus"
        const val PARK_LOCATION = "parkLocation"
        const val MONTH_TRIPS = "monthTrips"
        const val DAY_TRIPS = "dayTrips"
        const val DRIVING_HISTORY = "drivingHistory"
        const val WAKE = "wake"

        fun vehicleList(): List<Vehicle> = successOf(KiaResponseParser.parseVehicles(Fixtures.read("vehicles.json")))

        /** Estado HEV de la fixture: 12 V al 90 %, sin avisos, `updatedAt` 2020-01-01T12:00Z. */
        fun hevStatus(): VehicleStatus = successOf(KiaResponseParser.parseCarStatus(Fixtures.read("carstatus_latest_hev.json")))

        fun <T> ok(value: T): CallOutcome<T> = CallOutcome.Answered(200, ApiResult.Success(value))

        fun <T> answered(result: ApiResult<T>): CallOutcome<T> = CallOutcome.Answered(200, result)

        private fun <T> successOf(result: ApiResult<T>): T =
            (result as? ApiResult.Success)?.value ?: throw AssertionError("fixture sintética ilegible")
    }
}
