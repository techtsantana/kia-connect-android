package io.github.techtsantana.kiaconnect

import android.content.Context
import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.ParkLocation
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AuthApi
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.LoginThrottle
import io.github.techtsantana.kiaconnect.core.auth.ProfileStatus
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.auth.SessionState
import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import io.github.techtsantana.kiaconnect.core.budget.ForceRefreshGuard
import io.github.techtsantana.kiaconnect.core.budget.LimitsStore
import io.github.techtsantana.kiaconnect.core.budget.RequestBudget
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.core.read.SelectedVehicleCodec
import io.github.techtsantana.kiaconnect.core.read.VehicleReader
import io.github.techtsantana.kiaconnect.core.readings.HistoryView
import io.github.techtsantana.kiaconnect.core.readings.ReadingRecorder
import io.github.techtsantana.kiaconnect.core.secure.AccountSecrets
import io.github.techtsantana.kiaconnect.core.secure.SecureStore
import io.github.techtsantana.kiaconnect.data.budget.LimitsStoreFactory
import io.github.techtsantana.kiaconnect.data.net.KiaAuthApi
import io.github.techtsantana.kiaconnect.data.net.KiaEuEndpoints
import io.github.techtsantana.kiaconnect.data.net.KiaHttpClientFactory
import io.github.techtsantana.kiaconnect.data.net.KiaReadApi
import io.github.techtsantana.kiaconnect.data.secure.SecureStoreFactory
import io.github.techtsantana.kiaconnect.ui.AppGateway
import okhttp3.OkHttpClient
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Las piezas de la app, una vez por proceso. ÚNICO sitio de `src/main` que llama a `SecureStoreFactory.create`
 * (SingleSecureStoreTest) y a `LimitsStoreFactory.create` (WiringRulesTest). Una sola instancia de [RequestBudget]
 * hace de `RequestGate` para el login y para las lecturas (#7): toda petición a Kia cuenta. La UI solo lo ve como
 * [AppGateway] (#8): la sesión es privada y su cierre pasa por [logout] (S7 de #7). Desde #9 también son privados el
 * presupuesto y el lector (WiringRulesTest.coreIsNotExposed), y desde #38 quien guarda el historial: la UI los usa solo por
 * los métodos de [AppGateway].
 */
class AppContainer(context: Context) : AppGateway {
    private val clock: () -> Long = System::currentTimeMillis
    private val secureStore: SecureStore = SecureStoreFactory.create(context)
    private val account = AccountSecrets(secureStore)
    private val limitsStore: LimitsStore = LimitsStoreFactory.create(context)
    private val httpClient: OkHttpClient = KiaHttpClientFactory.create()

    private val budget = RequestBudget(limitsStore, clock)

    private val authApi: AuthApi = KiaAuthApi(httpClient, KiaEuEndpoints.PRODUCTION, budget, clock)

    /** Toda escritura de la cuenta pasa por el Mutex de SessionManager (S7 de #6). Privada: S7 de #7 (#8). */
    private val session = SessionManager(account, authApi, clock, LoginThrottle(limitsStore, clock))

    private val reader = VehicleReader(
        session,
        KiaReadApi(httpClient, KiaEuEndpoints.PRODUCTION, budget, clock),
        budget,
        ForceRefreshGuard(limitsStore, clock),
        clock,
    )

    /** Las dos lecturas del estado pasan por aquí (#38): es el único que guarda, y solo con el historial activado. */
    private val recorder = ReadingRecorder(reader, session, clock, ZoneId::systemDefault)

    override suspend fun sessionState(): SessionState = session.state()

    override suspend fun profileStatus(): ProfileStatus = session.profileStatus()

    override suspend fun importSigningProfile(json: String): AuthResult<Unit> = session.importSigningProfile(json)

    override suspend fun login(
        username: String,
        password: String,
        rememberPassword: Boolean,
        truncatePasswordTo20: Boolean,
    ): AuthResult<Unit> = session.login(username, password, rememberPassword, truncatePasswordTo20)

    override suspend fun forgetPassword(): Boolean = session.forgetPassword()

    /** «Cerrar sesión» de la UI (#8): primero el lector (olvida lo que hay en memoria), después la sesión. */
    override suspend fun logout(): Boolean {
        reader.cancelAllAndForget()
        return session.logout()
    }

    override suspend fun vehicles(): ReadResult<List<Vehicle>> = reader.vehicles()

    override suspend fun selectedVehicle(): Vehicle? = session.selectedVehicle()?.let(SelectedVehicleCodec::decode)

    override suspend fun selectVehicle(vehicle: Vehicle): Boolean =
        session.saveSelectedVehicle(SelectedVehicleCodec.encode(vehicle)) is AuthResult.Success

    override suspend fun forgetSelectedVehicle(): Boolean = session.forgetSelectedVehicle()

    override suspend fun cachedStatus(vehicle: Vehicle): ReadResult<VehicleStatus> = recorder.cachedStatus(vehicle)

    override suspend fun forceRefresh(vehicle: Vehicle): ReadResult<VehicleStatus> = recorder.forceRefresh(vehicle)

    override suspend fun readingHistory(vehicle: Vehicle): HistoryView = recorder.history(vehicle)

    override suspend fun turnOnReadingHistory(vehicle: Vehicle): Boolean = recorder.turnOn(vehicle)

    override suspend fun turnOffReadingHistory(vehicle: Vehicle, erase: Boolean): Boolean = recorder.turnOff(vehicle, erase)

    override suspend fun clearReadingHistory(vehicle: Vehicle): Boolean = recorder.clear(vehicle)

    override suspend fun parkLocation(vehicle: Vehicle): ReadResult<ParkLocation> = reader.parkLocation(vehicle)

    override suspend fun monthTrips(vehicle: Vehicle, month: YearMonth): ReadResult<MonthTrips> =
        reader.monthTrips(vehicle, month)

    override suspend fun dayTrips(vehicle: Vehicle, day: LocalDate): ReadResult<DayTrips> = reader.dayTrips(vehicle, day)

    override suspend fun drivingHistory(vehicle: Vehicle, period: DrivingPeriod): ReadResult<DrivingHistory> =
        reader.drivingHistory(vehicle, period)

    override suspend fun budgetStatus(): BudgetStatus? = budget.status()

    override suspend fun setDailyLimit(limit: Int): Boolean = budget.setDailyLimit(limit)
}
