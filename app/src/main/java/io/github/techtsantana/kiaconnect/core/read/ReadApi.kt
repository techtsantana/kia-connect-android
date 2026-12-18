package io.github.techtsantana.kiaconnect.core.read

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.ParkLocation
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AccessGrant
import io.github.techtsantana.kiaconnect.core.budget.PrepaidPermit
import java.time.LocalDate
import java.time.YearMonth

/** Lo que pasó con UNA petición de lectura. */
sealed interface CallOutcome<out T> {
    /** Hubo respuesta. [result] = lo que dio el parser con ese cuerpo y ese código. */
    data class Answered<T>(val httpStatus: Int, val result: ApiResult<T>) : CallOutcome<T>

    /** El RequestGate dijo que no: no se envió nada. */
    data object NotSent : CallOutcome<Nothing>

    /** IOException (incluye timeouts). */
    data object NetworkFailure : CallOutcome<Nothing>
}

/**
 * Las lecturas de `ccapi` (región 1), una petición por método. Lo implementa `KiaReadApi`; los tests, `FakeReadApi`.
 * Ningún método lanza salvo la `CancellationException`.
 */
interface ReadApi {
    suspend fun vehicles(grant: AccessGrant): CallOutcome<List<Vehicle>>

    /**
     * [permit] != null y `consume()` true → no se cuenta (petición ya contada, S5), pero con un bloqueo vigente
     * (`RequestGate.isBlocked()`) tampoco se envía (S8).
     */
    suspend fun cachedStatus(grant: AccessGrant, vehicle: Vehicle, permit: PrepaidPermit? = null): CallOutcome<VehicleStatus>

    suspend fun parkLocation(grant: AccessGrant, vehicle: Vehicle): CallOutcome<ParkLocation>

    suspend fun monthTrips(grant: AccessGrant, vehicle: Vehicle, month: YearMonth): CallOutcome<MonthTrips>

    suspend fun dayTrips(grant: AccessGrant, vehicle: Vehicle, day: LocalDate): CallOutcome<DayTrips>

    suspend fun drivingHistory(grant: AccessGrant, vehicle: Vehicle, period: DrivingPeriod): CallOutcome<DrivingHistory>

    /** Despertar CCS2. Mismo uso de [permit] que [cachedStatus]. */
    suspend fun wakeForStatus(grant: AccessGrant, vehicle: Vehicle, permit: PrepaidPermit?): CallOutcome<Unit>
}
