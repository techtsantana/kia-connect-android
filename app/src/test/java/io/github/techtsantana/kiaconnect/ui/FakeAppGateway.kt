package io.github.techtsantana.kiaconnect.ui

import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.ParkLocation
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleDetails
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.ProfileStatus
import io.github.techtsantana.kiaconnect.core.auth.SessionState
import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import io.github.techtsantana.kiaconnect.core.read.ReadError
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.core.read.SelectedVehicleCodec
import io.github.techtsantana.kiaconnect.core.readings.HistoryView
import io.github.techtsantana.kiaconnect.core.readings.SavingMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.YearMonth
import java.util.Collections

/**
 * [AppGateway] programable para los tests de ViewModel (#8). Anota cada llamada en [calls] con el nombre del método.
 * Con [loginGate], [vehiclesGate], [statusGate], [monthGate] o [forceGate], la llamada espera a que el test los complete; [logout]
 * completa [loginGate] con Cancelled, como hace la sesión real con un login en marcha. Las lecturas de #9 devuelven
 * por defecto `ReadError.Network`, para que un test que no programa el resultado no vea datos. Solo existe bajo
 * `src/test`.
 */
class FakeAppGateway : AppGateway {

    val calls: MutableList<String> = Collections.synchronizedList(mutableListOf())

    var sessionState: SessionState = SessionState.SignedOut
    var profile: ProfileStatus = ProfileStatus.MISSING
    var selected: Vehicle? = null

    var importResult: AuthResult<Unit> = AuthResult.Success(Unit)
    val imported: MutableList<String> = Collections.synchronizedList(mutableListOf())

    var loginResult: AuthResult<Unit> = AuthResult.Success(Unit)
    var loginGate: CompletableDeferred<AuthResult<Unit>>? = null
    var lastRemember: Boolean? = null
    var lastTruncate: Boolean? = null

    var forgetPasswordResult: Boolean = true
    var logoutResult: Boolean = true

    var vehiclesResult: ReadResult<List<Vehicle>> = ReadResult.Success(emptyList())
    var vehiclesGate: CompletableDeferred<ReadResult<List<Vehicle>>>? = null

    var selectResult: Boolean = true
    var forgetSelectedResult: Boolean = true

    var statusResult: ReadResult<VehicleStatus> = ReadResult.Failure(ReadError.Network)
    var statusGate: CompletableDeferred<ReadResult<VehicleStatus>>? = null
    var forceResult: ReadResult<VehicleStatus> = ReadResult.Failure(ReadError.Network)
    var forceGate: CompletableDeferred<ReadResult<VehicleStatus>>? = null
    var locationResult: ReadResult<ParkLocation> = ReadResult.Failure(ReadError.Network)
    var monthResult: ReadResult<MonthTrips> = ReadResult.Failure(ReadError.Network)

    /** Resultado por mes (#37); los que no están usan [monthResult]. */
    val monthResults: MutableMap<YearMonth, ReadResult<MonthTrips>> = Collections.synchronizedMap(mutableMapOf())
    var monthGate: CompletableDeferred<ReadResult<MonthTrips>>? = null
    var dayResult: ReadResult<DayTrips> = ReadResult.Failure(ReadError.Network)
    var historyResult: ReadResult<DrivingHistory> = ReadResult.Failure(ReadError.Network)
    var budget: BudgetStatus? = null

    /** Historial de lecturas (#38). Activar, apagar y borrar lo cambian solo si su resultado es true. */
    var savedHistory: HistoryView = HistoryView.Available(SavingMode.UNDECIDED, emptyList(), null, 0)
    var historyActionResult: Boolean = true

    /** El argumento `erase` de cada turnOffReadingHistory. */
    val erases: MutableList<Boolean> = Collections.synchronizedList(mutableListOf())
    var setLimitResult: Boolean = true

    /** Argumentos de las lecturas con parámetro y de setDailyLimit, en orden. */
    val months: MutableList<YearMonth> = Collections.synchronizedList(mutableListOf())
    val days: MutableList<LocalDate> = Collections.synchronizedList(mutableListOf())
    val periods: MutableList<DrivingPeriod> = Collections.synchronizedList(mutableListOf())
    val limits: MutableList<Int> = Collections.synchronizedList(mutableListOf())

    fun count(name: String): Int = synchronized(calls) { calls.count { it == name } }

    /** Si no es null, sessionState() espera a que se complete (para ver la ruta Loading). */
    var sessionGate: CompletableDeferred<Unit>? = null

    override suspend fun sessionState(): SessionState {
        calls += "sessionState"
        sessionGate?.await()
        return sessionState
    }

    override suspend fun profileStatus(): ProfileStatus {
        calls += "profileStatus"
        return profile
    }

    override suspend fun importSigningProfile(json: String): AuthResult<Unit> {
        calls += "importSigningProfile"
        imported += json
        return importResult
    }

    override suspend fun login(
        username: String,
        password: String,
        rememberPassword: Boolean,
        truncatePasswordTo20: Boolean,
    ): AuthResult<Unit> {
        calls += "login"
        lastRemember = rememberPassword
        lastTruncate = truncatePasswordTo20
        return loginGate?.await() ?: loginResult
    }

    override suspend fun forgetPassword(): Boolean {
        calls += "forgetPassword"
        return forgetPasswordResult
    }

    /** Si no es null, logout() y forgetSelectedVehicle() esperan a que se completen (carreras de S-i1). */
    var logoutGate: CompletableDeferred<Unit>? = null
    var forgetSelectedGate: CompletableDeferred<Unit>? = null

    override suspend fun logout(): Boolean {
        calls += "logout"
        logoutGate?.await()
        loginGate?.complete(AuthResult.Failure(AuthError.Cancelled))
        if (logoutResult) {
            sessionState = SessionState.SignedOut
            profile = ProfileStatus.MISSING
            selected = null
        }
        return logoutResult
    }

    override suspend fun vehicles(): ReadResult<List<Vehicle>> {
        calls += "vehicles"
        return vehiclesGate?.await() ?: vehiclesResult
    }

    override suspend fun selectedVehicle(): Vehicle? {
        calls += "selectedVehicle"
        return selected
    }

    override suspend fun selectVehicle(vehicle: Vehicle): Boolean {
        calls += "selectVehicle"
        if (selectResult) selected = SelectedVehicleCodec.minimal(vehicle)
        return selectResult
    }

    override suspend fun forgetSelectedVehicle(): Boolean {
        calls += "forgetSelectedVehicle"
        forgetSelectedGate?.await()
        if (forgetSelectedResult) selected = null
        return forgetSelectedResult
    }

    override suspend fun cachedStatus(vehicle: Vehicle): ReadResult<VehicleStatus> {
        calls += "cachedStatus"
        return statusGate?.await() ?: statusResult
    }

    override suspend fun forceRefresh(vehicle: Vehicle): ReadResult<VehicleStatus> {
        calls += "forceRefresh"
        return forceGate?.await() ?: forceResult
    }

    override suspend fun readingHistory(vehicle: Vehicle): HistoryView {
        calls += "readingHistory"
        return savedHistory
    }

    override suspend fun turnOnReadingHistory(vehicle: Vehicle): Boolean {
        calls += "turnOnReadingHistory"
        return changeHistory(SavingMode.ON, erase = false)
    }

    override suspend fun turnOffReadingHistory(vehicle: Vehicle, erase: Boolean): Boolean {
        calls += "turnOffReadingHistory"
        erases += erase
        return changeHistory(SavingMode.OFF, erase)
    }

    override suspend fun clearReadingHistory(vehicle: Vehicle): Boolean {
        calls += "clearReadingHistory"
        return changeHistory((savedHistory as? HistoryView.Available)?.mode ?: SavingMode.UNDECIDED, erase = true)
    }

    private fun changeHistory(mode: SavingMode, erase: Boolean): Boolean {
        if (!historyActionResult) return false
        val before = savedHistory as? HistoryView.Available
        savedHistory = if (erase || before == null) {
            HistoryView.Available(mode, emptyList(), null, 0)
        } else {
            HistoryView.Available(mode, before.readings, before.lastAt, before.expiring)
        }
        return true
    }

    override suspend fun parkLocation(vehicle: Vehicle): ReadResult<ParkLocation> {
        calls += "parkLocation"
        return locationResult
    }

    override suspend fun monthTrips(vehicle: Vehicle, month: YearMonth): ReadResult<MonthTrips> {
        calls += "monthTrips"
        months += month
        return monthGate?.await() ?: monthResults[month] ?: monthResult
    }

    override suspend fun dayTrips(vehicle: Vehicle, day: LocalDate): ReadResult<DayTrips> {
        calls += "dayTrips"
        days += day
        return dayResult
    }

    override suspend fun drivingHistory(vehicle: Vehicle, period: DrivingPeriod): ReadResult<DrivingHistory> {
        calls += "drivingHistory"
        periods += period
        return historyResult
    }

    override suspend fun budgetStatus(): BudgetStatus? {
        calls += "budgetStatus"
        return budget
    }

    override suspend fun setDailyLimit(limit: Int): Boolean {
        calls += "setDailyLimit"
        limits += limit
        return setLimitResult
    }

    companion object {
        const val VEHICLE_ID = "00000000-0000-0000-0000-000000000001"
        const val VIN = "TESTVIN0000001234"

        /** Vehículo sintético completo, con VIN y raw (como sale de la lista). */
        fun vehicle(id: String = VEHICLE_ID, nickname: String? = "Coche de prueba"): Vehicle = Vehicle(
            vehicleId = id,
            nickname = nickname,
            vehicleName = "Modelo de prueba",
            vin = VIN,
            typeCode = "HV",
            engineType = EngineType.HEV,
            details = VehicleDetails(modelYear = "2024", registeredOn = "2024-01-01"),
            ccs2ProtocolSupport = 1,
            raw = JsonObject(mapOf("vin" to JsonPrimitive(VIN))),
        )
    }
}
