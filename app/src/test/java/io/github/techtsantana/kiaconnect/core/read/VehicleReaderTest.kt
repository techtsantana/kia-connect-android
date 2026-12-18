package io.github.techtsantana.kiaconnect.core.read

import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.Battery12V
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.ServerErrorKind
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.FakeAuthApi
import io.github.techtsantana.kiaconnect.core.auth.LoginThrottle
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.auth.TestProfiles
import io.github.techtsantana.kiaconnect.core.budget.BatterySnapshot
import io.github.techtsantana.kiaconnect.core.budget.BudgetCalendar
import io.github.techtsantana.kiaconnect.core.budget.ForceDenial
import io.github.techtsantana.kiaconnect.core.budget.ForceRefreshGuard
import io.github.techtsantana.kiaconnect.core.budget.InMemoryLimitsStore
import io.github.techtsantana.kiaconnect.core.budget.RequestBudget
import io.github.techtsantana.kiaconnect.core.read.FakeReadApi.Companion.CACHED_STATUS
import io.github.techtsantana.kiaconnect.core.read.FakeReadApi.Companion.PARK_LOCATION
import io.github.techtsantana.kiaconnect.core.read.FakeReadApi.Companion.WAKE
import io.github.techtsantana.kiaconnect.core.secure.AccountSecrets
import io.github.techtsantana.kiaconnect.core.secure.AesGcmCipher
import io.github.techtsantana.kiaconnect.core.secure.SoftwareKeyProvider
import io.github.techtsantana.kiaconnect.data.secure.DataStoreSecureStore
import io.github.techtsantana.kiaconnect.data.secure.InMemoryPreferencesDataStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** CA21-CA27 del plan de #7: VehicleReader con FakeReadApi, SessionManager con FakeAuthApi y el presupuesto real. */
class VehicleReaderTest {

    /** Una hora después del `Date` de la fixture HEV (2020-01-01T12:00Z). */
    private var now = Instant.parse("2020-01-01T13:00:00Z").toEpochMilli()
    private val limits = InMemoryLimitsStore()
    private val budget = RequestBudget(limits, { now })
    private val account = AccountSecrets(DataStoreSecureStore(InMemoryPreferencesDataStore(), AesGcmCipher(SoftwareKeyProvider())))
    private val authApi = FakeAuthApi()
    private val session = SessionManager(account, authApi, { now }, LoginThrottle(limits, { now }))
    private val api = FakeReadApi(budget)
    private val reader = VehicleReader(session, api, budget, ForceRefreshGuard(limits, { now }), { now }, wakeDelayMillis = 0)

    private val vehicles = FakeReadApi.vehicleList()
    private val hev: Vehicle = vehicles[0]
    private val ice: Vehicle = vehicles[1]

    // --- Una petición por operación ----------------------------------------------------------------------

    @Test
    fun everyOperationIsOneRequest() = runBlocking<Unit> {
        loggedIn()

        assertEquals(2, successOf(reader.vehicles()).size)
        successOf(reader.cachedStatus(hev))
        assertNull(successOf(reader.parkLocation(hev)).latitude)
        successOf(reader.monthTrips(hev, YearMonth.of(2020, 1)))
        successOf(reader.dayTrips(hev, LocalDate.of(2020, 1, 5)))
        assertEquals(DrivingPeriod.ALL_TIME, successOf(reader.drivingHistory(hev, DrivingPeriod.ALL_TIME)).period)

        assertEquals(
            listOf(FakeReadApi.VEHICLES, CACHED_STATUS, PARK_LOCATION, FakeReadApi.MONTH_TRIPS, FakeReadApi.DAY_TRIPS, FakeReadApi.DRIVING_HISTORY),
            api.sent.toList(),
        )
        assertEquals(6, limits.state.used)
        assertTrue(authApi.calls.isEmpty())
        assertTrue(api.grants.all { it.profile.ccspServiceId == TestProfiles.synthetic.ccspServiceId })
    }

    @Test
    fun invalidVehicleIsNotSent() = runBlocking<Unit> {
        loggedIn()
        for (id in listOf("con/barra", "", "a".repeat(65), "con espacio")) {
            val bad = hev.copy(vehicleId = id)

            assertEquals(ReadResult.Failure(ReadError.InvalidVehicle), reader.cachedStatus(bad))
            assertEquals(ReadResult.Failure(ReadError.InvalidVehicle), reader.forceRefresh(bad))
        }
        assertTrue(api.sent.isEmpty())
        assertEquals(0, api.gateChecks.get())
    }

    // --- CA21, CA21b --------------------------------------------------------------------------------------

    @Test
    fun doubleTapIsOneRequest() = runBlocking<Unit> {
        loggedIn()
        val hold = CompletableDeferred<Unit>()
        api.hold = hold

        val first = async(Dispatchers.Default) { reader.cachedStatus(hev) }
        withTimeout(TIMEOUT) { api.started.await() }
        val second = async(Dispatchers.Default) { reader.cachedStatus(hev) }
        delay(50)
        hold.complete(Unit)

        val a = withTimeout(TIMEOUT) { first.await() }
        val b = withTimeout(TIMEOUT) { second.await() }
        assertSame(a, b)
        assertTrue(a is ReadResult.Success)
        assertEquals(1, api.count(CACHED_STATUS))
        assertEquals(1, limits.state.used)
    }

    @Test
    fun singleFlightEntryIsRemoved() = runBlocking<Unit> {
        loggedIn()

        successOf(reader.cachedStatus(hev))
        assertEquals(0, reader.inFlightCount())
        successOf(reader.cachedStatus(hev))
        assertEquals(2, api.count(CACHED_STATUS))

        // Tras un fallo.
        api.enqueue(CACHED_STATUS, CallOutcome.NetworkFailure)
        assertEquals(ReadResult.Failure(ReadError.Network), reader.cachedStatus(hev))
        assertEquals(0, reader.inFlightCount())
        successOf(reader.cachedStatus(hev))
        assertEquals(4, api.count(CACHED_STATUS))

        // Tras una cancelación.
        val hold = CompletableDeferred<Unit>()
        api.hold = hold
        api.started = CompletableDeferred()
        val running = async(Dispatchers.Default) { reader.parkLocation(hev) }
        withTimeout(TIMEOUT) { api.started.await() }
        assertEquals(1, reader.inFlightCount())
        withTimeout(TIMEOUT) { reader.cancelAllAndForget() }
        assertEquals(ReadResult.Failure(ReadError.Cancelled), withTimeout(TIMEOUT) { running.await() })
        assertEquals(0, reader.inFlightCount())
        api.hold = null
        hold.complete(Unit)
        successOf(reader.parkLocation(hev))
        assertEquals(2, api.count(PARK_LOCATION))
    }

    @Test
    fun onlyBatterySnapshotIsKept() = runBlocking<Unit> {
        loggedIn()

        successOf(reader.cachedStatus(hev))

        assertEquals(
            BatterySnapshot(Battery12V(90, false, false), Instant.parse("2020-01-01T12:00:00Z")),
            reader.batterySnapshotOf(hev.vehicleId),
        )
        assertNull(reader.batterySnapshotOf(ice.vehicleId))
        // Ningún campo del lector guarda un VehicleStatus (ni su raw).
        val fieldTypes = VehicleReader::class.java.declaredFields.map { it.type }
        assertFalse(fieldTypes.any { VehicleStatus::class.java.isAssignableFrom(it) })
    }

    // --- CA22, CA23 ---------------------------------------------------------------------------------------

    @Test
    fun oneAuthCyclePerOperation() = runBlocking<Unit> {
        loggedIn()
        val auth = server(ServerErrorKind.AUTH, "7501")
        api.enqueue(CACHED_STATUS, failure(200, auth), failure(200, auth))

        assertEquals(ReadResult.Failure(ReadError.Api(auth)), reader.cachedStatus(hev))

        assertEquals(2, api.count(CACHED_STATUS))
        assertEquals(listOf("refreshCci", "exchangeCcs"), authApi.calls.toList())
        assertEquals("token-ccs-1", api.grants[0].ccsAccessToken)
        assertEquals("token-ccs-2", api.grants[1].ccsAccessToken)

        // Un 401 sin envoltorio también es AUTH; el reintento con éxito termina ahí.
        api.enqueue(CACHED_STATUS, failure(401, ApiError.Http(401)))
        assertTrue(reader.cachedStatus(hev) is ReadResult.Success)
        assertEquals(4, api.count(CACHED_STATUS))
    }

    @Test
    fun oneDeviceCyclePerOperation() = runBlocking<Unit> {
        loggedIn()
        authApi.registerResult = AuthResult.Success(NEW_DEVICE_ID)
        val device = server(ServerErrorKind.DEVICE_ID, "4002")
        api.enqueue(CACHED_STATUS, failure(200, device), failure(200, device))

        assertEquals(ReadResult.Failure(ReadError.Api(device)), reader.cachedStatus(hev))

        assertEquals(2, api.count(CACHED_STATUS))
        assertEquals(listOf("registerDevice"), authApi.calls.toList())
        assertEquals(FakeAuthApi.SERVER_DEVICE_ID, api.grants[0].deviceId)
        assertEquals(NEW_DEVICE_ID, api.grants[1].deviceId)

        // Un 4002 tras un AUTH: tres envíos como máximo, y el último error se devuelve.
        api.enqueue(CACHED_STATUS, failure(200, server(ServerErrorKind.AUTH, "7501")), failure(200, device), failure(200, device))
        authApi.registerResult = AuthResult.Success("00000000-0000-0000-0000-000000000012")
        assertEquals(ReadResult.Failure(ReadError.Api(device)), reader.cachedStatus(hev))
        assertEquals(5, api.count(CACHED_STATUS))
    }

    // --- CA24, CA25 ---------------------------------------------------------------------------------------

    @Test
    fun rateLimitLocksUntilTomorrow() = runBlocking<Unit> {
        loggedIn()
        val unlock = BudgetCalendar.serverUnlockAt(now)
        api.enqueue(CACHED_STATUS, failure(200, server(ServerErrorKind.RATE_LIMIT, "BK02")))

        assertEquals(ReadResult.Failure(ReadError.RateLimited(unlock)), reader.cachedStatus(hev))
        assertEquals(1, api.count(CACHED_STATUS))

        val next = reader.vehicles()
        assertEquals(ReadResult.Failure(ReadError.BudgetExhausted(1, 100, unlock)), next)
        assertEquals(listOf("cachedStatus"), api.sent.toList())
        assertEquals(
            "Kia ha pedido parar las peticiones. La app no volverá a llamar hasta mañana.",
            (next as ReadResult.Failure).error.userMessage,
        )
    }

    @Test
    fun http429LocksUntilTomorrow() = runBlocking<Unit> {
        loggedIn()
        api.enqueue(CACHED_STATUS, failure(429, ApiError.Http(429)))

        assertEquals(ReadResult.Failure(ReadError.RateLimited(BudgetCalendar.serverUnlockAt(now))), reader.cachedStatus(hev))
        assertTrue(reader.cachedStatus(hev).let { it is ReadResult.Failure && it.error is ReadError.BudgetExhausted })
        assertEquals(1, api.count(CACHED_STATUS))
    }

    @Test
    fun accountBlockedLocksUntilTomorrow() = runBlocking<Unit> {
        loggedIn()
        val unlock = BudgetCalendar.serverUnlockAt(now)
        api.enqueue(PARK_LOCATION, failure(200, server(ServerErrorKind.ACCOUNT_BLOCKED, "BK01")))

        assertEquals(ReadResult.Failure(ReadError.AccountBlocked(unlock)), reader.parkLocation(hev))

        assertEquals(ReadResult.Failure(ReadError.BudgetExhausted(1, 100, unlock)), reader.parkLocation(hev))
        assertEquals(1, api.count(PARK_LOCATION))
    }

    @Test
    fun grantRateLimitedIsRateLimited() = runBlocking<Unit> {
        loggedIn()
        now += 2 * 60 * 60_000L
        authApi.refreshResult = AuthResult.Failure(AuthError.RateLimited)
        budget.reportRateLimited()

        assertEquals(ReadResult.Failure(ReadError.RateLimited(BudgetCalendar.serverUnlockAt(now))), reader.vehicles())
        assertTrue(api.sent.isEmpty())

        authApi.refreshResult = AuthResult.Failure(AuthError.Blocked)
        assertEquals(ReadResult.Failure(ReadError.AccountBlocked(BudgetCalendar.serverUnlockAt(now))), reader.vehicles())
    }

    @Test
    fun noHiddenRetries() = runBlocking<Unit> {
        loggedIn()
        api.enqueue(CACHED_STATUS, CallOutcome.NetworkFailure)
        assertEquals(ReadResult.Failure(ReadError.Network), reader.cachedStatus(hev))
        assertEquals(1, api.count(CACHED_STATUS))

        api.enqueue(CACHED_STATUS, failure(503, ApiError.Http(503)))
        assertEquals(ReadResult.Failure(ReadError.ServerUnavailable(503)), reader.cachedStatus(hev))
        assertEquals(2, api.count(CACHED_STATUS))

        val timeout = server(ServerErrorKind.TIMEOUT, "4081")
        api.enqueue(CACHED_STATUS, failure(200, timeout))
        assertEquals(ReadResult.Failure(ReadError.Api(timeout)), reader.cachedStatus(hev))
        assertEquals(3, api.count(CACHED_STATUS))
        assertTrue(authApi.calls.isEmpty())
    }

    // --- CA26, CA26b --------------------------------------------------------------------------------------

    @Test
    fun forceGuards() = runBlocking<Unit> {
        loggedIn()

        assertEquals(ReadResult.Failure(ReadError.ForceDenied(ForceDenial.BATTERY_UNKNOWN, null)), reader.forceRefresh(hev))
        assertTrue(api.sent.isEmpty())
        assertEquals(0, api.gateChecks.get())

        assertEquals(ReadResult.Failure(ReadError.Unsupported), reader.forceRefresh(hev.copy(ccs2ProtocolSupport = 0)))
        assertEquals(ReadResult.Failure(ReadError.Unsupported), reader.forceRefresh(ice))
        assertTrue(api.sent.isEmpty())

        successOf(reader.cachedStatus(hev))
        successOf(reader.forceRefresh(hev))
        now += 31 * 60_000L
        successOf(reader.forceRefresh(hev))
        now += 31 * 60_000L
        val third = reader.forceRefresh(hev)
        assertEquals(
            ReadResult.Failure(ReadError.ForceDenied(ForceDenial.DAILY_LIMIT, BudgetCalendar.startOfNextDay(now))),
            third,
        )
        assertEquals(5, api.sent.size)

        // Con una sola petición libre: BudgetExhausted y sin despertar.
        now = BudgetCalendar.startOfNextDay(now) + 60_000L
        limits.state = limits.state.copy(budgetDay = BudgetCalendar.dayOf(now), used = 99)
        val sentBefore = api.sent.size
        assertEquals(
            ReadResult.Failure(ReadError.BudgetExhausted(99, 100, null)),
            reader.forceRefresh(hev),
        )
        assertEquals(sentBefore, api.sent.size)
    }

    @Test
    fun forceSequence() = runBlocking<Unit> {
        loggedIn()
        successOf(reader.cachedStatus(hev))
        val gateChecksBefore = api.gateChecks.get()

        val status = successOf(reader.forceRefresh(hev))

        assertEquals(Instant.parse("2020-01-01T12:00:00Z"), status.updatedAt)
        assertEquals(listOf(CACHED_STATUS, WAKE, CACHED_STATUS), api.sent.toList())
        assertEquals(gateChecksBefore, api.gateChecks.get())
        assertEquals(2, api.permitUses.get())
        assertEquals(3, limits.state.used)
        assertEquals(1, limits.state.forcedCount)
        assertEquals(now, limits.state.lastForcedAtEpochMillis)
        assertNotNull(reader.batterySnapshotOf(hev.vehicleId))
    }

    @Test
    fun forceStaleBattery() = runBlocking<Unit> {
        loggedIn()
        successOf(reader.cachedStatus(hev))
        val sentBefore = api.sent.size

        now = Instant.parse("2020-01-02T13:00:00Z").toEpochMilli()

        assertEquals(ReadResult.Failure(ReadError.ForceDenied(ForceDenial.BATTERY_STALE, null)), reader.forceRefresh(hev))
        assertEquals(sentBefore, api.sent.size)
        assertTrue(authApi.calls.isEmpty())
        assertEquals(0, limits.state.forcedCount)
    }

    @Test
    fun forceWakeFailure() = runBlocking<Unit> {
        loggedIn()
        successOf(reader.cachedStatus(hev))
        api.enqueue(WAKE, CallOutcome.NetworkFailure)

        assertEquals(ReadResult.Failure(ReadError.Network), reader.forceRefresh(hev))

        assertEquals(listOf(CACHED_STATUS, WAKE), api.sent.toList())
        // El intento y las 2 peticiones reservadas cuentan.
        assertEquals(1, limits.state.forcedCount)
        assertEquals(3, limits.state.used)
    }

    /** S8: un bloqueo fijado tras la reserva para el envío prepagado; la lectura forzada da RateLimited. */
    @Test
    fun forceBlockedAfterReservation() = runBlocking<Unit> {
        loggedIn()
        successOf(reader.cachedStatus(hev))
        val unlock = BudgetCalendar.serverUnlockAt(now)
        // Otra operación recibe un código de límite mientras el coche despierta.
        api.beforeSend = { operation -> if (operation == CACHED_STATUS) budget.reportRateLimited() }

        assertEquals(ReadResult.Failure(ReadError.RateLimited(unlock)), reader.forceRefresh(hev))

        assertEquals(listOf(CACHED_STATUS, WAKE), api.sent.toList())
        assertEquals(3, limits.state.used)
    }

    @Test
    fun wakeResendOnlyAfterAuth() = runBlocking<Unit> {
        loggedIn()
        successOf(reader.cachedStatus(hev))
        val auth = server(ServerErrorKind.AUTH, "7501")
        val device = server(ServerErrorKind.DEVICE_ID, "4002")

        // AUTH: un reenvío, y ese reenvío pasa por el gate.
        api.enqueue(WAKE, failure(200, auth))
        var gateChecks = api.gateChecks.get()
        successOf(reader.forceRefresh(hev))
        assertEquals(2, api.count(WAKE))
        assertEquals(gateChecks + 1, api.gateChecks.get())
        resetForcedQuota()

        // DEVICE_ID: ningún reenvío ni registro.
        api.enqueue(WAKE, failure(200, device))
        assertEquals(ReadResult.Failure(ReadError.Api(device)), reader.forceRefresh(hev))
        assertEquals(3, api.count(WAKE))
        assertEquals(0, authApi.count("registerDevice"))
        resetForcedQuota()

        // AUTH y luego DEVICE_ID: 2 envíos en total.
        api.enqueue(WAKE, failure(200, auth), failure(200, device))
        gateChecks = api.gateChecks.get()
        assertEquals(ReadResult.Failure(ReadError.Api(device)), reader.forceRefresh(hev))
        assertEquals(5, api.count(WAKE))
        assertEquals(gateChecks + 1, api.gateChecks.get())
        assertEquals(0, authApi.count("registerDevice"))
        assertEquals(2, api.count(CACHED_STATUS))
    }

    // --- CA27 ---------------------------------------------------------------------------------------------

    @Test
    fun forgetClearsMemory() = runBlocking<Unit> {
        loggedIn()
        successOf(reader.cachedStatus(hev))
        assertNotNull(reader.batterySnapshotOf(hev.vehicleId))
        val hold = CompletableDeferred<Unit>()
        api.hold = hold
        api.started = CompletableDeferred()

        val running = async(Dispatchers.Default) { reader.dayTrips(hev, LocalDate.of(2020, 1, 5)) }
        withTimeout(TIMEOUT) { api.started.await() }
        withTimeout(TIMEOUT) { reader.cancelAllAndForget() }

        assertEquals(ReadResult.Failure(ReadError.Cancelled), withTimeout(TIMEOUT) { running.await() })
        assertNull(reader.batterySnapshotOf(hev.vehicleId))
        api.hold = null
        hold.complete(Unit)
        assertEquals(ReadResult.Failure(ReadError.ForceDenied(ForceDenial.BATTERY_UNKNOWN, null)), reader.forceRefresh(hev))
    }

    @Test
    fun messagesAreLiteral() {
        val expected = mapOf(
            ReadError.BudgetExhausted(3, 100, null) to "Se ha alcanzado el límite diario de peticiones a Kia (3 de 100).",
            ReadError.BudgetExhausted(null, null, null) to "Se ha alcanzado el límite diario de peticiones a Kia.",
            ReadError.BudgetExhausted(3, 100, 1L) to
                "Kia ha pedido parar las peticiones. La app no volverá a llamar hasta mañana.",
            ReadError.RateLimited(1L) to
                "Kia ha rechazado la petición por exceso de uso. La app no volverá a llamar hasta mañana.",
            ReadError.AccountBlocked(null) to "Kia ha bloqueado el acceso de esta cuenta. La app no volverá a llamar " +
                "hasta mañana; si sigue pasando, revisa la cuenta en la web o la app de Kia.",
            ReadError.ForceDenied(ForceDenial.DAILY_LIMIT, null) to "Ya se han hecho las 2 lecturas forzadas de hoy.",
            ReadError.ForceDenied(ForceDenial.TOO_SOON, 1L) to "Espera 30 minutos entre lecturas forzadas.",
            ReadError.ForceDenied(ForceDenial.BATTERY_LOW, null) to "La batería de 12 V está baja: no se despierta el coche.",
            ReadError.ForceDenied(ForceDenial.BATTERY_UNKNOWN, null) to
                "No se conoce el estado de la batería de 12 V: lee antes el estado guardado.",
            ReadError.ForceDenied(ForceDenial.BATTERY_STALE, null) to
                "El dato de la batería de 12 V tiene más de 24 horas: no se despierta el coche.",
            ReadError.ForceDenied(ForceDenial.BUDGET, null) to "No quedan peticiones suficientes hoy para una lectura forzada.",
            ReadError.ForceDenied(ForceDenial.STORAGE, null) to "No se puede leer el contador de peticiones.",
            ReadError.StorageUnavailable to "No se puede leer el contador de peticiones.",
            ReadError.Network to "No se ha podido conectar con Kia.",
            ReadError.ServerUnavailable(502) to "El servidor de Kia no responde (HTTP 502). Prueba más tarde.",
            ReadError.Unsupported to "Este coche no admite la lectura forzada.",
            ReadError.InvalidVehicle to "Identificador de vehículo no válido.",
            ReadError.Cancelled to "Operación cancelada.",
            ReadError.Auth(AuthError.NeedsPassword) to AuthError.NeedsPassword.userMessage,
            ReadError.Api(ApiError.Http(418)) to "Respuesta HTTP inesperada (418).",
        )
        for ((error, message) in expected) assertEquals(error.toString(), message, error.userMessage)
        assertEquals("Success(<redactado>)", ReadResult.Success(FakeReadApi.hevStatus()).toString())
    }

    // --- Ayudantes ----------------------------------------------------------------------------------------

    private suspend fun loggedIn() {
        assertTrue(account.saveSigningProfile(TestProfiles.json()))
        assertTrue(session.login("usuario-de-prueba", "contraseña-de-prueba", rememberPassword = false) is AuthResult.Success)
        authApi.calls.clear()
    }

    private fun resetForcedQuota() {
        limits.state = limits.state.copy(forcedCount = 0, lastForcedAtEpochMillis = null)
    }

    private fun server(kind: ServerErrorKind, resCode: String): ApiError = ApiError.server(kind, "F", resCode, 200)

    private fun failure(httpStatus: Int, error: ApiError): CallOutcome<Nothing> =
        CallOutcome.Answered<Nothing>(httpStatus, ApiResult.Failure(error))

    private fun <T> successOf(result: ReadResult<T>): T {
        assertTrue(result.toString(), result is ReadResult.Success)
        return (result as ReadResult.Success).value
    }

    private companion object {
        const val TIMEOUT = 5_000L
        const val NEW_DEVICE_ID = "00000000-0000-0000-0000-000000000011"
    }
}
