package io.github.techtsantana.kiaconnect.data.net

import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.LoginThrottle
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.auth.TestProfiles
import io.github.techtsantana.kiaconnect.core.budget.BudgetCalendar
import io.github.techtsantana.kiaconnect.core.budget.ForceRefreshGuard
import io.github.techtsantana.kiaconnect.core.budget.RequestBudget
import io.github.techtsantana.kiaconnect.core.read.ReadError
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.core.read.VehicleReader
import io.github.techtsantana.kiaconnect.core.secure.AccountSecrets
import io.github.techtsantana.kiaconnect.core.secure.AesGcmCipher
import io.github.techtsantana.kiaconnect.core.secure.SoftwareKeyProvider
import io.github.techtsantana.kiaconnect.data.budget.DataStoreLimitsStore
import io.github.techtsantana.kiaconnect.data.secure.DataStoreSecureStore
import io.github.techtsantana.kiaconnect.data.secure.InMemoryPreferencesDataStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * CA33 de #7: de extremo a extremo con KiaMockServers y las piezas reales (SessionManager, KiaAuthApi, KiaReadApi,
 * VehicleReader, RequestBudget sobre DataStoreLimitsStore en memoria). Cada petición que reciben los servidores cuenta.
 */
class ReadFlowTest {

    /** Por la mañana en Madrid: la renovación de dos horas después cae en el mismo día del presupuesto. */
    private var now = Instant.parse("2023-11-14T08:00:00Z").toEpochMilli()
    private val servers = KiaMockServers()
    private val account = AccountSecrets(DataStoreSecureStore(InMemoryPreferencesDataStore(), AesGcmCipher(SoftwareKeyProvider())))
    private val limits = DataStoreLimitsStore(InMemoryPreferencesDataStore())
    private val budget = RequestBudget(limits, { now })
    private val client = KiaHttpClientFactory.create()
    private val session = SessionManager(
        account,
        KiaAuthApi(client, servers.endpoints, budget, clock = { now }),
        { now },
        LoginThrottle(limits, { now }),
    )
    private val reader = VehicleReader(
        session,
        KiaReadApi(client, servers.endpoints, budget, clock = { now }),
        budget,
        ForceRefreshGuard(limits, { now }),
        { now },
        wakeDelayMillis = 0,
    )

    @After
    fun tearDown() {
        servers.close()
    }

    @Test
    fun everyRequestIsCounted() = runBlocking<Unit> {
        login()
        val afterLogin = servers.total()
        assertEquals(afterLogin, used())

        val vehicles = successOf(reader.vehicles())
        successOf(reader.cachedStatus(vehicles.first()))

        assertEquals(afterLogin + 2, servers.total())
        assertEquals(servers.total(), used())
    }

    @Test
    fun exhaustedSendsNothing() = runBlocking<Unit> {
        login()
        val vehicle = successOf(reader.vehicles()).first()
        val total = servers.total()
        // Tope = lo gastado (setDailyLimit no baja de 50, así que se llena el contador).
        limits.update { state -> state.copy(used = state.dailyLimit) to Unit }

        val result = reader.cachedStatus(vehicle)

        assertTrue(result.toString(), result is ReadResult.Failure && result.error is ReadError.BudgetExhausted)
        assertEquals(total, servers.total())
        assertEquals(ReadResult.Failure(ReadError.BudgetExhausted(100, 100, null)), reader.parkLocation(vehicle))
        assertEquals(total, servers.total())
    }

    @Test
    fun renewalCounts() = runBlocking<Unit> {
        login()
        val vehicle: Vehicle = successOf(reader.vehicles()).first()
        val before = servers.total()

        now += 2 * 60 * 60 * 1000L
        successOf(reader.cachedStatus(vehicle))

        // refresh + token-exchange + carstatus/latest, y las tres cuentan.
        assertEquals(
            listOf(
                "cci POST ${KiaMockServers.TOKEN_REFRESH}",
                "cci POST ${KiaMockServers.TOKEN_EXCHANGE}",
                "ccapi GET ${KiaMockServers.vehiclePath("ccs2/carstatus/latest")}",
            ),
            servers.requests.drop(before).map { it.toString() },
        )
        assertEquals(servers.total(), used())
        assertEquals("Bearer token-de-prueba-ccs-2", servers.requests.last().request.headers["Authorization"])
    }

    /**
     * S8: la lectura forzada reserva sus 2 peticiones; mientras se espera tras el despertar, otra operación recibe un
     * código de límite. El `/latest` prepagado no llega al servidor y la lectura da RateLimited.
     */
    @Test
    fun blockDuringWakeWaitStopsLatest() = runBlocking<Unit> {
        now = Instant.parse("2020-01-01T13:00:00Z").toEpochMilli()
        val woken = CompletableDeferred<Unit>()
        servers.on("ccapi", KiaMockServers.vehiclePath("ccs2/carstatus")) {
            woken.complete(Unit)
            KiaMockServers.json(200, Fixtures.read("ccs2_wake_ack.json"))
        }
        val slowReader = VehicleReader(
            session,
            KiaReadApi(client, servers.endpoints, budget, clock = { now }),
            budget,
            ForceRefreshGuard(limits, { now }),
            { now },
            wakeDelayMillis = 1_000,
        )
        login()
        val vehicle = successOf(slowReader.vehicles()).first()
        successOf(slowReader.cachedStatus(vehicle))
        val before = servers.total()

        val forced = async(Dispatchers.Default) { slowReader.forceRefresh(vehicle) }
        withTimeout(5_000) { woken.await() }
        budget.reportRateLimited()

        assertEquals(
            ReadResult.Failure(ReadError.RateLimited(BudgetCalendar.serverUnlockAt(now))),
            withTimeout(5_000) { forced.await() },
        )
        assertEquals(
            listOf("ccapi GET ${KiaMockServers.vehiclePath("ccs2/carstatus")}"),
            servers.requests.drop(before).map { it.toString() },
        )
        assertEquals(before + 2, used())
    }

    private suspend fun login() {
        assertTrue(session.importSigningProfile(TestProfiles.json()) is AuthResult.Success)
        val login = session.login("usuario-de-prueba", "contraseña-de-prueba", rememberPassword = false)
        assertTrue(login.toString(), login is AuthResult.Success)
    }

    private suspend fun used(): Int = budget.status()!!.used

    private fun <T> successOf(result: ReadResult<T>): T {
        assertTrue(result.toString(), result is ReadResult.Success)
        return (result as ReadResult.Success).value
    }
}
