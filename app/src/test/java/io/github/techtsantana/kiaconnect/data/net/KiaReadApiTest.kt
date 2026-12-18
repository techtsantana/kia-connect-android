package io.github.techtsantana.kiaconnect.data.net

import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.MalformedReason
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.auth.AccessGrant
import io.github.techtsantana.kiaconnect.core.auth.CcapiStamp
import io.github.techtsantana.kiaconnect.core.auth.RequestGate
import io.github.techtsantana.kiaconnect.core.auth.TestProfiles
import io.github.techtsantana.kiaconnect.core.budget.ForceDecision
import io.github.techtsantana.kiaconnect.core.budget.ForceRefreshGuard
import io.github.techtsantana.kiaconnect.core.budget.InMemoryLimitsStore
import io.github.techtsantana.kiaconnect.core.read.CallOutcome
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockWebServer
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/** CA28-CA30 del plan de #7: KiaReadApi contra MockWebServer, con un reloj fijo y el perfil sintético. */
class KiaReadApiTest {

    private val servers = KiaMockServers()
    private val profile = TestProfiles.synthetic
    private val acquired = AtomicInteger()
    private val reported = AtomicInteger()
    private var allowed = Int.MAX_VALUE
    private var blocked = false
    private val blockChecks = AtomicInteger()
    private val gate = object : RequestGate {
        override suspend fun tryAcquire(): Boolean = acquired.incrementAndGet() <= allowed

        override suspend fun isBlocked(): Boolean {
            blockChecks.incrementAndGet()
            return blocked
        }

        override suspend fun reportRateLimited() {
            reported.incrementAndGet()
        }
    }

    /** Peticiones tal como las construye KiaReadApi, antes de que OkHttp añada Host, Connection o Accept-Encoding. */
    private val built: MutableList<Request> = Collections.synchronizedList(mutableListOf())
    private val client = KiaHttpClientFactory.create().newBuilder()
        .addInterceptor { chain -> chain.request().also { built += it }.let(chain::proceed) }
        .build()
    private val api = KiaReadApi(client, servers.endpoints, gate, clock = { NOW })

    private val vehicles: List<Vehicle> =
        (KiaResponseParser.parseVehicles(Fixtures.read("vehicles.json")) as ApiResult.Success).value
    private val ccs2Vehicle = vehicles[0]
    private val legacyVehicle = vehicles[1].copy(vehicleId = KiaMockServers.VEHICLE_ID)
    private val grant = AccessGrant("Bearer token-de-prueba-ccs", DEVICE_ID, profile)

    @After
    fun tearDown() {
        servers.close()
    }

    // --- CA28 ---------------------------------------------------------------------------------------------

    @Test
    fun requestShapes() = runBlocking<Unit> {
        val base = "/api/v1/spa/vehicles"
        val id = KiaMockServers.VEHICLE_ID

        assertEquals(2, successOf(api.vehicles(grant)).size)
        assertTrue(successOf(api.cachedStatus(grant, ccs2Vehicle)).battery12v.percent == 90)
        assertNull(successOf(api.parkLocation(grant, ccs2Vehicle)).latitude)
        assertEquals(YearMonth.of(2020, 1), successOf(api.monthTrips(grant, ccs2Vehicle, YearMonth.of(2020, 1))).month)
        assertEquals(2, successOf(api.dayTrips(grant, ccs2Vehicle, LocalDate.of(2020, 1, 5))).trips.size)
        assertEquals(1, successOf(api.drivingHistory(grant, ccs2Vehicle, DrivingPeriod.ALL_TIME)).periods.size)
        assertEquals(Unit, successOf(api.wakeForStatus(grant, ccs2Vehicle, null)))
        assertTrue(api.cachedStatus(grant, legacyVehicle) is CallOutcome.Answered)

        val expected = listOf(
            Triple("GET", base, "0"),
            Triple("GET", "$base/$id/ccs2/carstatus/latest", "1"),
            Triple("GET", "$base/$id/location/park", "0"),
            Triple("POST", "$base/$id/tripinfo", "1"),
            Triple("POST", "$base/$id/tripinfo", "1"),
            Triple("POST", "$base/$id/drvhistory", "1"),
            Triple("GET", "$base/$id/ccs2/carstatus", "1"),
            Triple("GET", "$base/$id/ccs2/carstatus/latest", "0"),
        )
        val received = servers.requests.toList()
        assertEquals(expected.size, received.size)
        for ((index, request) in received.withIndex()) {
            val (method, path, ccs2) = expected[index]
            val headers = request.request.headers
            assertEquals("n.º $index", method, request.request.method)
            assertEquals("n.º $index", path, request.path)
            assertEquals("n.º $index", ccs2, headers["Ccuccs2protocolsupport"])
            assertEquals("Bearer token-de-prueba-ccs", headers["Authorization"])
            assertEquals(profile.ccspServiceId, headers["ccsp-service-id"])
            assertEquals(profile.ccspApplicationId, headers["ccsp-application-id"])
            assertEquals(CcapiStamp.compute(profile, NOW / 1000), headers["Stamp"])
            assertEquals(DEVICE_ID, headers["ccsp-device-id"])
            assertEquals(profile.ccapiUserAgent, headers["User-Agent"])
            assertEquals("n.º $index", if (method == "POST") "application/json" else null, headers["Content-Type"])
        }
        assertEquals("""{"tripPeriodType":0,"setTripMonth":"202001"}""", received[3].body)
        assertEquals("""{"tripPeriodType":1,"setTripDay":"20200105"}""", received[4].body)
        assertEquals("""{"periodTarget":1}""", received[5].body)

        // Lo que construye KiaReadApi: exactamente estas cabeceras, sin Host, Connection ni Accept-Encoding.
        val names = setOf(
            "authorization", "ccsp-service-id", "ccsp-application-id", "stamp", "ccsp-device-id",
            "ccuccs2protocolsupport", "user-agent",
        )
        for (request in built) {
            assertEquals(names, request.headers.names().map { it.lowercase() }.toSet())
        }

        api.drivingHistory(grant, ccs2Vehicle, DrivingPeriod.LAST_30_DAYS)
        assertEquals("""{"periodTarget":0}""", servers.requests.last().body)
        assertEquals(servers.total(), acquired.get())
        assertEquals(0, reported.get())
    }

    @Test
    fun permitSkipsTheGateOnce() = runBlocking<Unit> {
        val allowed = ForceRefreshGuard(InMemoryLimitsStore(), { NOW }).tryStart() as ForceDecision.Allowed

        assertTrue(api.wakeForStatus(grant, ccs2Vehicle, allowed.wake) is CallOutcome.Answered)
        assertTrue(api.cachedStatus(grant, ccs2Vehicle, allowed.latest) is CallOutcome.Answered)
        assertEquals(0, acquired.get())

        // Un permiso ya usado no vale: se consulta el gate.
        assertTrue(api.cachedStatus(grant, ccs2Vehicle, allowed.latest) is CallOutcome.Answered)
        assertEquals(1, acquired.get())
        assertEquals(3, servers.ccapi.requestCount)
        assertEquals(2, blockChecks.get())
    }

    /** S8: con un bloqueo fijado después de la reserva, el permiso no basta: no se envía ni se cuenta. */
    @Test
    fun permitRespectsBlock() = runBlocking<Unit> {
        val allowed = ForceRefreshGuard(InMemoryLimitsStore(), { NOW }).tryStart() as ForceDecision.Allowed
        assertTrue(api.wakeForStatus(grant, ccs2Vehicle, allowed.wake) is CallOutcome.Answered)

        blocked = true

        assertEquals(CallOutcome.NotSent, api.cachedStatus(grant, ccs2Vehicle, allowed.latest))
        assertEquals(1, servers.ccapi.requestCount)
        assertEquals(0, acquired.get())
        assertEquals(2, blockChecks.get())
    }

    // --- CA29 ---------------------------------------------------------------------------------------------

    @Test
    fun gateDenied() = runBlocking<Unit> {
        allowed = 0

        assertEquals(CallOutcome.NotSent, api.vehicles(grant))
        assertEquals(CallOutcome.NotSent, api.cachedStatus(grant, ccs2Vehicle))
        assertEquals(CallOutcome.NotSent, api.wakeForStatus(grant, ccs2Vehicle, null))

        assertEquals(0, servers.total())
    }

    @Test
    fun networkFailure() = runBlocking<Unit> {
        val closed = MockWebServer()
        closed.start()
        val url = closed.url("/")
        closed.close()
        val offline = KiaReadApi(KiaHttpClientFactory.create(), KiaEuEndpoints(url, url, url), gate, clock = { NOW })

        assertEquals(CallOutcome.NetworkFailure, offline.vehicles(grant))
        assertEquals(CallOutcome.NetworkFailure, offline.drivingHistory(grant, ccs2Vehicle, DrivingPeriod.ALL_TIME))
    }

    @Test
    fun invalidInputsAreNotSent() = runBlocking<Unit> {
        val rejected = CallOutcome.Answered(0, ApiResult.Failure(ApiError.Malformed(MalformedReason.UNEXPECTED_SHAPE, null)))
        val badVehicles = listOf("con/barra", "..", "", "con espacio", "a".repeat(65)).map { ccs2Vehicle.copy(vehicleId = it) }
        for (vehicle in badVehicles) {
            assertEquals(rejected, api.cachedStatus(grant, vehicle))
            assertEquals(rejected, api.wakeForStatus(grant, vehicle, null))
        }
        assertEquals(rejected, api.vehicles(AccessGrant("token-de-prueba-ccs", "corto", profile)))
        assertEquals(rejected, api.vehicles(AccessGrant("token con espacio", DEVICE_ID, profile)))
        assertEquals(rejected, api.vehicles(AccessGrant("Bearer ", DEVICE_ID, profile)))

        assertEquals(0, acquired.get())
        assertEquals(0, servers.total())
    }

    // --- CA30 ---------------------------------------------------------------------------------------------

    @Test
    fun http429Reported() = runBlocking<Unit> {
        servers.on("ccapi", KiaMockServers.VEHICLES) { KiaMockServers.json(429, "{}") }

        val outcome = api.vehicles(grant)

        assertTrue(outcome is CallOutcome.Answered && outcome.httpStatus == 429)
        assertEquals(1, reported.get())

        servers.on("ccapi", KiaMockServers.vehiclePath("location/park")) {
            KiaMockServers.json(200, Fixtures.read("error_rate_limit_bk02.json"))
        }
        val limited = api.parkLocation(grant, ccs2Vehicle) as CallOutcome.Answered
        assertTrue(limited.result is ApiResult.Failure)
        // Con HTTP 200 y BK02 lo anota VehicleReader, no KiaReadApi.
        assertEquals(1, reported.get())
    }

    private fun <T> successOf(outcome: CallOutcome<T>): T {
        assertTrue(outcome.toString(), outcome is CallOutcome.Answered && outcome.result is ApiResult.Success)
        return ((outcome as CallOutcome.Answered).result as ApiResult.Success).value
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val DEVICE_ID = "00000000-0000-0000-0000-000000000010"
    }
}
