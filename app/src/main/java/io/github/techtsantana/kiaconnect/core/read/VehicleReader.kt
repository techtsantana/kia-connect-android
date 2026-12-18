// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py y ApiImplType1.py.
package io.github.techtsantana.kiaconnect.core.read

import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.ParkLocation
import io.github.techtsantana.kiaconnect.core.api.ServerErrorKind
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AccessGrant
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.budget.Battery12VPolicy
import io.github.techtsantana.kiaconnect.core.budget.BatterySnapshot
import io.github.techtsantana.kiaconnect.core.budget.ForceDecision
import io.github.techtsantana.kiaconnect.core.budget.ForceDenial
import io.github.techtsantana.kiaconnect.core.budget.ForceRefreshGuard
import io.github.techtsantana.kiaconnect.core.budget.RequestBudget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Lecturas de solo lectura sobre `ccapi` (#7): lista de vehículos, estado cacheado, ubicación, viajes, estadísticas y
 * lectura forzada. Cada método público hace **una** petición de datos (salvo [forceRefresh], dos) y todas pasan por el
 * presupuesto, también los reenvíos.
 *
 * - Reenvíos explícitos y acotados, por operación: como mucho un ciclo 401/AUTH (`onAccessRejected`) y uno 4002
 *   (`onDeviceRejected`). Ni red caída, ni 5xx, ni código de límite se reintentan. El despertar solo se reenvía tras
 *   AUTH (S4).
 * - Un código de límite (HTTP 429 o `RATE_LIMIT`) o de bloqueo (`ACCOUNT_BLOCKED`) cierra el presupuesto hasta mañana.
 * - *Single-flight* por (operación, vehículo, parámetro) en un *scope* propio; la entrada se quita al terminar, así que
 *   no queda una caché oculta (S3). En memoria solo se guarda un [BatterySnapshot] por vehículo, nunca el estado.
 * - Código `suspend`: no se captura `Exception` ni `Throwable`; solo la `CancellationException` del *scope* propio, y
 *   se relanza si la cancelación viene del llamante.
 */
class VehicleReader(
    private val session: SessionManager,
    private val api: ReadApi,
    private val budget: RequestBudget,
    private val forceGuard: ForceRefreshGuard,
    private val clock: () -> Long,
    private val wakeDelayMillis: Long = 25_000L,
) {
    private val scopeJob = SupervisorJob()
    private val scope = CoroutineScope(scopeJob)
    private val lock = Any()
    private val inFlight = HashMap<Key, Deferred<ReadResult<Any?>>>()
    private val batteries = ConcurrentHashMap<String, BatterySnapshot>()
    private val epoch = AtomicLong(0)

    private data class Key(val operation: String, val vehicleId: String?, val parameter: String?)

    /** El grant con que se hace la siguiente petición; lo cambian las renovaciones. */
    private class GrantRef(var grant: AccessGrant)

    /** Cómo sigue una operación tras una respuesta. */
    private sealed interface Verdict<out T> {
        class Done<T>(val result: ReadResult<T>) : Verdict<T>

        /** 401 o AUTH. */
        class Auth(val error: ApiError) : Verdict<Nothing>

        /** 4002. */
        class Device(val error: ApiError) : Verdict<Nothing>
    }

    suspend fun vehicles(): ReadResult<List<Vehicle>> =
        guarded(Key(OP_VEHICLES, null, null), null) { read { grant -> api.vehicles(grant) } }

    /** Éxito → guarda el [BatterySnapshot] del estado (para la guarda de 12 V de [forceRefresh]). */
    suspend fun cachedStatus(vehicle: Vehicle): ReadResult<VehicleStatus> =
        guarded(Key(OP_CACHED_STATUS, vehicle.vehicleId, null), vehicle) { started ->
            read { grant -> api.cachedStatus(grant, vehicle) }.also { rememberBattery(vehicle, it, started) }
        }

    suspend fun parkLocation(vehicle: Vehicle): ReadResult<ParkLocation> =
        guarded(Key(OP_PARK_LOCATION, vehicle.vehicleId, null), vehicle) {
            read { grant -> api.parkLocation(grant, vehicle) }
        }

    suspend fun monthTrips(vehicle: Vehicle, month: YearMonth): ReadResult<MonthTrips> =
        guarded(Key(OP_MONTH_TRIPS, vehicle.vehicleId, month.toString()), vehicle) {
            read { grant -> api.monthTrips(grant, vehicle, month) }
        }

    suspend fun dayTrips(vehicle: Vehicle, day: LocalDate): ReadResult<DayTrips> =
        guarded(Key(OP_DAY_TRIPS, vehicle.vehicleId, day.toString()), vehicle) {
            read { grant -> api.dayTrips(grant, vehicle, day) }
        }

    suspend fun drivingHistory(vehicle: Vehicle, period: DrivingPeriod): ReadResult<DrivingHistory> =
        guarded(Key(OP_DRIVING_HISTORY, vehicle.vehicleId, period.name), vehicle) {
            read { grant -> api.drivingHistory(grant, vehicle, period) }
        }

    /**
     * Solo por petición del usuario. Vehículo CCS2; guardas, por orden y sin enviar nada si fallan: batería de 12 V
     * (último [BatterySnapshot] de este proceso), grant y [ForceRefreshGuard.tryStart] (cupo y reserva de 2 peticiones).
     * Después: despertar, espera de [wakeDelayMillis] y `/latest`. Éxito → guarda el [BatterySnapshot] del estado.
     */
    suspend fun forceRefresh(vehicle: Vehicle): ReadResult<VehicleStatus> =
        guarded(Key(OP_FORCE_REFRESH, vehicle.vehicleId, null), vehicle) { started -> runForceRefresh(vehicle, started) }

    /** Cancela lo que esté en marcha, espera y olvida las instantáneas de 12 V. */
    suspend fun cancelAllAndForget() {
        withContext(NonCancellable) {
            epoch.incrementAndGet()
            val running = scopeJob.children.toList()
            running.forEach { it.cancel() }
            running.joinAll()
            batteries.clear()
        }
    }

    /** Solo para tests (CA21b): lo único que el lector retiene de un vehículo. */
    internal fun batterySnapshotOf(vehicleId: String): BatterySnapshot? = batteries[vehicleId]

    /** Solo para tests (CA21b): operaciones en marcha. */
    internal fun inFlightCount(): Int = synchronized(lock) { inFlight.size }

    // --- Lectura forzada -----------------------------------------------------------------------------------

    private suspend fun runForceRefresh(vehicle: Vehicle, started: Long): ReadResult<VehicleStatus> {
        val support = vehicle.ccs2ProtocolSupport
        if (support == null || support == 0) return fail(ReadError.Unsupported)
        Battery12VPolicy.evaluate(batteries[vehicle.vehicleId], clock())?.let { return fail(ReadError.ForceDenied(it, null)) }
        val ref = when (val granted = session.accessGrant()) {
            is AuthResult.Success -> GrantRef(granted.value)
            is AuthResult.Failure -> return authFailure(granted.error)
        }
        val allowed = when (val decision = forceGuard.tryStart()) {
            is ForceDecision.Allowed -> decision
            is ForceDecision.Denied -> return when (decision.reason) {
                ForceDenial.STORAGE -> fail(ReadError.StorageUnavailable)
                ForceDenial.BUDGET -> fail(budgetExhausted())
                else -> fail(ReadError.ForceDenied(decision.reason, decision.retryAtEpochMillis))
            }
        }
        // S4: el despertar solo se reenvía tras AUTH; con 4002 se devuelve el error.
        val woke = withRetries(ref, allowDeviceCycle = false) { grant -> api.wakeForStatus(grant, vehicle, allowed.wake) }
        if (woke is ReadResult.Failure) return blockedAfterReservation(woke)
        delay(wakeDelayMillis)
        return blockedAfterReservation(
            withRetries(ref, allowDeviceCycle = true) { grant -> api.cachedStatus(grant, vehicle, allowed.latest) },
        ).also { rememberBattery(vehicle, it, started) }
    }

    /**
     * S8: tryStart reservó sin bloqueo vigente; si después una petición no sale por un bloqueo, es que Kia lo ha fijado
     * entre medias (otra operación recibió un código de límite) → RateLimited, no «presupuesto agotado».
     */
    private fun <T> blockedAfterReservation(result: ReadResult<T>): ReadResult<T> {
        val error = (result as? ReadResult.Failure)?.error as? ReadError.BudgetExhausted ?: return result
        val until = error.blockedUntilEpochMillis ?: return result
        return fail(ReadError.RateLimited(until))
    }

    // --- Piezas comunes -----------------------------------------------------------------------------------

    /** Valida el vehículo y ejecuta [block] con *single-flight*. */
    private suspend fun <T> guarded(
        key: Key,
        vehicle: Vehicle?,
        block: suspend (startedEpoch: Long) -> ReadResult<T>,
    ): ReadResult<T> {
        if (vehicle != null && !VEHICLE_ID.matches(vehicle.vehicleId)) return fail(ReadError.InvalidVehicle)
        return singleFlight(key, block)
    }

    /**
     * Una sola ejecución por [key] a la vez, en el *scope* propio: un segundo llamante espera al mismo [Deferred]. La
     * entrada se quita del mapa al terminar (éxito, fallo o cancelación), también si se cancela antes de empezar.
     */
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> singleFlight(key: Key, block: suspend (startedEpoch: Long) -> ReadResult<T>): ReadResult<T> {
        val deferred = synchronized(lock) {
            inFlight[key] ?: run {
                val started = epoch.get()
                val created: Deferred<ReadResult<Any?>> = scope.async {
                    try {
                        block(started)
                    } finally {
                        // Antes de completar: quien reciba el resultado ya no ve la entrada.
                        val self = coroutineContext[Job]
                        synchronized(lock) { if (inFlight[key] === self) inFlight.remove(key) }
                    }
                }
                inFlight[key] = created
                // Por si se cancela antes de empezar (el finally no llega a ejecutarse).
                created.invokeOnCompletion {
                    synchronized(lock) { if (inFlight[key] === created) inFlight.remove(key) }
                }
                created
            }
        }
        return try {
            deferred.await() as ReadResult<T>
        } catch (e: CancellationException) {
            // Cancelado por cancelAllAndForget (el llamante sigue activo) → Cancelled; si el cancelado es el llamante, se relanza.
            if (currentCoroutineContext().isActive) fail(ReadError.Cancelled) else throw e
        }
    }

    /** Grant y una petición de datos con sus reenvíos. */
    private suspend fun <T> read(call: suspend (AccessGrant) -> CallOutcome<T>): ReadResult<T> =
        when (val granted = session.accessGrant()) {
            is AuthResult.Success -> withRetries(GrantRef(granted.value), allowDeviceCycle = true, call)
            is AuthResult.Failure -> authFailure(granted.error)
        }

    /** Como mucho un ciclo AUTH y, si [allowDeviceCycle], uno 4002: tres envíos como máximo. */
    private suspend fun <T> withRetries(
        ref: GrantRef,
        allowDeviceCycle: Boolean,
        call: suspend (AccessGrant) -> CallOutcome<T>,
    ): ReadResult<T> {
        var authCycleUsed = false
        var deviceCycleUsed = false
        while (true) {
            when (val verdict = classify(call(ref.grant))) {
                is Verdict.Done -> return verdict.result
                is Verdict.Auth -> {
                    if (authCycleUsed) return fail(ReadError.Api(verdict.error))
                    authCycleUsed = true
                    ref.grant = when (val renewed = session.onAccessRejected(ref.grant)) {
                        is AuthResult.Success -> renewed.value
                        is AuthResult.Failure -> return authFailure(renewed.error)
                    }
                }
                is Verdict.Device -> {
                    if (!allowDeviceCycle || deviceCycleUsed) return fail(ReadError.Api(verdict.error))
                    deviceCycleUsed = true
                    ref.grant = when (val renewed = session.onDeviceRejected(ref.grant)) {
                        is AuthResult.Success -> renewed.value
                        is AuthResult.Failure -> return authFailure(renewed.error)
                    }
                }
            }
        }
    }

    private suspend fun <T> classify(outcome: CallOutcome<T>): Verdict<T> = when (outcome) {
        CallOutcome.NotSent -> Verdict.Done(fail(budgetExhausted()))
        CallOutcome.NetworkFailure -> Verdict.Done(fail(ReadError.Network))
        is CallOutcome.Answered -> when (val result = outcome.result) {
            is ApiResult.Success -> Verdict.Done(ReadResult.Success(result.value))
            is ApiResult.Failure -> classifyError(outcome.httpStatus, result.error)
        }
    }

    /** Orden: límite, bloqueo, auth, 4002, 5xx, otro. */
    private suspend fun classifyError(httpStatus: Int, error: ApiError): Verdict<Nothing> {
        val kind = (error as? ApiError.Server)?.kind
        return when {
            httpStatus == HTTP_TOO_MANY_REQUESTS || kind == ServerErrorKind.RATE_LIMIT -> {
                budget.reportRateLimited()
                Verdict.Done(fail(ReadError.RateLimited(blockedUntil())))
            }
            kind == ServerErrorKind.ACCOUNT_BLOCKED -> {
                budget.reportRateLimited()
                Verdict.Done(fail(ReadError.AccountBlocked(blockedUntil())))
            }
            httpStatus == HTTP_UNAUTHORIZED || kind == ServerErrorKind.AUTH -> Verdict.Auth(error)
            kind == ServerErrorKind.DEVICE_ID -> Verdict.Device(error)
            httpStatus in SERVER_ERRORS -> Verdict.Done(fail(ReadError.ServerUnavailable(httpStatus)))
            else -> Verdict.Done(fail(ReadError.Api(error)))
        }
    }

    private suspend fun authFailure(error: AuthError): ReadResult.Failure = fail(
        when (error) {
            AuthError.BudgetExhausted -> budgetExhausted()
            AuthError.Network -> ReadError.Network
            AuthError.Cancelled -> ReadError.Cancelled
            AuthError.RateLimited -> ReadError.RateLimited(blockedUntil())
            AuthError.Blocked -> ReadError.AccountBlocked(blockedUntil())
            else -> ReadError.Auth(error)
        },
    )

    private suspend fun budgetExhausted(): ReadError.BudgetExhausted {
        val status = budget.status()
        return ReadError.BudgetExhausted(status?.used, status?.dailyLimit, status?.serverBlockedUntilEpochMillis)
    }

    private suspend fun blockedUntil(): Long? = budget.status()?.serverBlockedUntilEpochMillis

    private fun rememberBattery(vehicle: Vehicle, result: ReadResult<VehicleStatus>, started: Long) {
        if (result is ReadResult.Success && epoch.get() == started) {
            batteries[vehicle.vehicleId] = BatterySnapshot.of(result.value)
        }
    }

    private fun fail(error: ReadError): ReadResult.Failure = ReadResult.Failure(error)

    private companion object {
        val VEHICLE_ID = Regex("^[A-Za-z0-9-]{1,64}$")
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_TOO_MANY_REQUESTS = 429
        val SERVER_ERRORS = 500..599

        const val OP_VEHICLES = "vehicles"
        const val OP_CACHED_STATUS = "cachedStatus"
        const val OP_PARK_LOCATION = "parkLocation"
        const val OP_MONTH_TRIPS = "monthTrips"
        const val OP_DAY_TRIPS = "dayTrips"
        const val OP_DRIVING_HISTORY = "drivingHistory"
        const val OP_FORCE_REFRESH = "forceRefresh"
    }
}
