package io.github.techtsantana.kiaconnect.ui

import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.ParkLocation
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.ProfileStatus
import io.github.techtsantana.kiaconnect.core.auth.SessionState
import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.core.readings.HistoryView
import java.time.LocalDate
import java.time.YearMonth

/**
 * Lo único que la UI puede pedir a la app (#8). Lo implementa el contenedor de la app. No expone la sesión del núcleo
 * ni su cierre directo (S7 de #7): [logout] cancela antes el lector. Desde #9, tampoco el lector ni el presupuesto:
 * las lecturas de datos y el contador pasan por los métodos de aquí (una petición por llamada, salvo [forceRefresh]).
 */
interface AppGateway {
    suspend fun sessionState(): SessionState

    suspend fun profileStatus(): ProfileStatus

    suspend fun importSigningProfile(json: String): AuthResult<Unit>

    suspend fun login(
        username: String,
        password: String,
        rememberPassword: Boolean,
        truncatePasswordTo20: Boolean,
    ): AuthResult<Unit>

    suspend fun forgetPassword(): Boolean

    /** Primero el lector, después la sesión. */
    suspend fun logout(): Boolean

    suspend fun vehicles(): ReadResult<List<Vehicle>>

    /** Decodificado con SelectedVehicleCodec; null si no hay o no se puede leer. */
    suspend fun selectedVehicle(): Vehicle?

    suspend fun selectVehicle(vehicle: Vehicle): Boolean

    suspend fun forgetSelectedVehicle(): Boolean

    suspend fun cachedStatus(vehicle: Vehicle): ReadResult<VehicleStatus>

    suspend fun forceRefresh(vehicle: Vehicle): ReadResult<VehicleStatus>

    /** El historial de lecturas guardado (#38). Local, sin peticiones. */
    suspend fun readingHistory(vehicle: Vehicle): HistoryView

    /** Empieza a guardar con la siguiente lectura que se pida. false: queda como estaba. */
    suspend fun turnOnReadingHistory(vehicle: Vehicle): Boolean

    /** Deja de guardar; con [erase], borra además lo guardado. false: no se ha podido, y sigue como estaba. */
    suspend fun turnOffReadingHistory(vehicle: Vehicle, erase: Boolean): Boolean

    /** Borra lo guardado sin cambiar el modo. */
    suspend fun clearReadingHistory(vehicle: Vehicle): Boolean

    suspend fun parkLocation(vehicle: Vehicle): ReadResult<ParkLocation>

    suspend fun monthTrips(vehicle: Vehicle, month: YearMonth): ReadResult<MonthTrips>

    suspend fun dayTrips(vehicle: Vehicle, day: LocalDate): ReadResult<DayTrips>

    suspend fun drivingHistory(vehicle: Vehicle, period: DrivingPeriod): ReadResult<DrivingHistory>

    /** Lectura local del contador (sin petición); null si no se puede leer. */
    suspend fun budgetStatus(): BudgetStatus?

    /** true si limit ∈ 50..150 y se guardó. */
    suspend fun setDailyLimit(limit: Int): Boolean
}
