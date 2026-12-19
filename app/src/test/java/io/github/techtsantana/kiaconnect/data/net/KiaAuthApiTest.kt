package io.github.techtsantana.kiaconnect.data.net

import io.github.techtsantana.kiaconnect.core.auth.AuthCode
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.AuthStep
import io.github.techtsantana.kiaconnect.core.auth.CcapiStamp
import io.github.techtsantana.kiaconnect.core.auth.CciFingerprint
import io.github.techtsantana.kiaconnect.core.auth.CciTokens
import io.github.techtsantana.kiaconnect.core.auth.RequestGate
import io.github.techtsantana.kiaconnect.core.auth.RsaTestKeys
import io.github.techtsantana.kiaconnect.core.auth.TestProfiles
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** CA12-CA16: KiaAuthApi contra tres MockWebServer, con un reloj fijo y el perfil sintético. */
class KiaAuthApiTest {

    private val servers = KiaMockServers()
    private val profile = TestProfiles.synthetic
    private val acquired = AtomicInteger()
    private var allowed = Int.MAX_VALUE
    private val reported = AtomicInteger()
    private val gate = object : RequestGate {
        override suspend fun tryAcquire(): Boolean = acquired.incrementAndGet() <= allowed

        override suspend fun reportRateLimited() {
            reported.incrementAndGet()
        }
    }
    private val api = KiaAuthApi(KiaHttpClientFactory.create(), servers.endpoints, gate, clock = { NOW })

    @After
    fun tearDown() {
        servers.close()
    }

    // --- CA12 ---------------------------------------------------------------------------------------------

    @Test
    fun signInHappyPath() = runBlocking<Unit> {
        val result = api.signIn(profile, USER, PASSWORD)

        assertEquals(KiaMockServers.CODE, successOf(result).value)
        assertEquals(
            listOf("idp GET ${KiaMockServers.AUTHORIZE}", "idp GET ${KiaMockServers.HOP}", "idp GET ${KiaMockServers.CERTS}", "idp POST ${KiaMockServers.SIGNIN}"),
            servers.requests.map { it.toString() },
        )

        val authorize = servers.last("idp", KiaMockServers.AUTHORIZE).request.url
        assertEquals("code", authorize.queryParameter("response_type"))
        assertEquals(profile.oneAppClientId, authorize.queryParameter("client_id"))
        assertEquals(profile.oneAppRedirectUri, authorize.queryParameter("redirect_uri"))
        assertEquals("en", authorize.queryParameter("lang"))
        assertEquals("ccsp", authorize.queryParameter("state"))
        assertEquals("de", authorize.queryParameter("country"))

        val signin = servers.last("idp", KiaMockServers.SIGNIN)
        val form = formOf(signin.body)
        assertEquals(
            setOf("client_id", "encryptedPassword", "password", "redirect_uri", "scope", "nonce", "state", "username",
                "connector_session_key", "kid", "_csrf"),
            form.keys,
        )
        assertEquals(11, signin.body.split("&").size)
        assertEquals(profile.oneAppClientId, form["client_id"])
        assertEquals("true", form["encryptedPassword"])
        assertEquals(profile.oneAppRedirectUri, form["redirect_uri"])
        assertEquals("ccsp", form["state"])
        assertEquals(USER, form["username"])
        assertEquals("TEST-kid-1", form["kid"])
        assertEquals("", form["_csrf"])
        assertEquals(PASSWORD, RsaTestKeys.decrypt(servers.rsa, form.getValue("password")))

        assertTrue(signin.request.headers["Cookie"].orEmpty().contains("TESTsesion=valor-de-prueba"))
        for (received in servers.requests) {
            assertEquals(received.toString(), profile.idpUserAgent, received.request.headers["User-Agent"])
        }
        assertEquals(0, servers.cci.requestCount + servers.ccapi.requestCount)
    }

    // --- CA13 ---------------------------------------------------------------------------------------------

    @Test
    fun abusingBodyIsBlocked() = runBlocking<Unit> {
        servers.on("idp", KiaMockServers.AUTHORIZE) {
            MockResponse.Builder().code(200).body("<html>Abusing Request detected</html>").build()
        }

        assertEquals(AuthResult.Failure(AuthError.Blocked), api.signIn(profile, USER, PASSWORD))
        assertEquals(1, servers.total())
    }

    @Test
    fun errorRedirectIsBlocked() = runBlocking<Unit> {
        servers.on("idp", KiaMockServers.AUTHORIZE) { redirect("/error?status=400") }
        servers.on("idp", "/error") { MockResponse.Builder().code(200).body("error").build() }

        assertEquals(AuthResult.Failure(AuthError.Blocked), api.signIn(profile, USER, PASSWORD))
        assertEquals(2, servers.total())
    }

    @Test
    fun certsUnavailable() = runBlocking<Unit> {
        servers.on("idp", KiaMockServers.CERTS) { MockResponse.Builder().code(503).build() }

        assertEquals(AuthResult.Failure(AuthError.ServerUnavailable(AuthStep.CERTS, 503)), api.signIn(profile, USER, PASSWORD))
    }

    @Test
    fun certsNotFoundIsUnexpected() = runBlocking<Unit> {
        servers.on("idp", KiaMockServers.CERTS) { MockResponse.Builder().code(404).build() }

        assertEquals(AuthResult.Failure(AuthError.Unexpected(AuthStep.CERTS, 404, null)), api.signIn(profile, USER, PASSWORD))
    }

    @Test
    fun signinWithoutRedirectIsUnexpected() = runBlocking<Unit> {
        servers.on("idp", KiaMockServers.SIGNIN) { MockResponse.Builder().code(200).body("<html>login</html>").build() }

        assertEquals(AuthResult.Failure(AuthError.Unexpected(AuthStep.SIGN_IN, 200, null)), api.signIn(profile, USER, PASSWORD))
    }

    @Test
    fun invalidCredentialsWithLongPassword() = runBlocking<Unit> {
        servers.on("idp", KiaMockServers.SIGNIN) {
            redirect("https://test.invalid/redirect?error=x&error_description=invalid%20credentials")
        }

        assertEquals(
            AuthResult.Failure(AuthError.InvalidCredentials(passwordLongerThan20 = true)),
            api.signIn(profile, USER, "b".repeat(21)),
        )
    }

    @Test
    fun consentIsRequired() = runBlocking<Unit> {
        servers.on("idp", KiaMockServers.SIGNIN) { redirect("https://test.invalid/web/v1/user/authorization?x=1") }

        assertEquals(AuthResult.Failure(AuthError.ConsentRequired), api.signIn(profile, USER, PASSWORD))
    }

    @Test
    fun tooManyRedirectsIsUnexpected() = runBlocking<Unit> {
        val hop = AtomicInteger()
        servers.on("idp", KiaMockServers.AUTHORIZE) { redirect("${KiaMockServers.HOP}?n=${hop.incrementAndGet()}") }
        servers.on("idp", KiaMockServers.HOP) { redirect("${KiaMockServers.HOP}?n=${hop.incrementAndGet()}") }

        assertEquals(AuthResult.Failure(AuthError.Unexpected(AuthStep.AUTHORIZE, 302, null)), api.signIn(profile, USER, PASSWORD))
        assertEquals(11, servers.idp.requestCount)
    }

    @Test
    fun redirectToOtherHostIsNotFollowed() = runBlocking<Unit> {
        MockWebServer().use { other ->
            other.start()
            servers.on("idp", KiaMockServers.AUTHORIZE) { redirect(other.url("/auth/hop").toString()) }

            assertTrue(api.signIn(profile, USER, PASSWORD) is AuthResult.Success)

            assertEquals(0, other.requestCount)
            assertEquals(3, servers.idp.requestCount)
        }
    }

    @Test
    fun redirectToOtherSchemeOrPortIsNotFollowed() = runBlocking<Unit> {
        val base = servers.endpoints.idpBase
        val targets = listOf(
            base.newBuilder().scheme("https").port(base.port).encodedPath(KiaMockServers.HOP).build().toString(),
            base.newBuilder().port(base.port + 1).encodedPath(KiaMockServers.HOP).build().toString(),
        )
        for (target in targets) {
            servers.requests.clear()
            servers.on("idp", KiaMockServers.AUTHORIZE) { redirect(target) }

            assertTrue(api.signIn(profile, USER, PASSWORD) is AuthResult.Success)

            assertFalse(servers.requests.any { it.path == KiaMockServers.HOP })
        }
    }

    @Test
    fun malformedLocationInAuthorizeIsUnexpected() = runBlocking<Unit> {
        servers.on("idp", KiaMockServers.AUTHORIZE) {
            MockResponse.Builder().code(302).addHeaderLenient("Location", "http://[$MARKER").build()
        }

        val result = api.signIn(profile, USER, PASSWORD)

        assertEquals(AuthResult.Failure(AuthError.Unexpected(AuthStep.AUTHORIZE, 302, null)), result)
        assertFalse(result.toString().contains(MARKER))
    }

    @Test
    fun malformedLocationInSigninIsUnexpected() = runBlocking<Unit> {
        servers.on("idp", KiaMockServers.SIGNIN) {
            MockResponse.Builder().code(302).addHeaderLenient("Location", "http://[$MARKER?code=abc").build()
        }

        val result = api.signIn(profile, USER, PASSWORD)

        assertEquals(AuthResult.Failure(AuthError.Unexpected(AuthStep.SIGN_IN, 302, null)), result)
        assertFalse(result.toString().contains(MARKER))
    }

    // --- CA14 ---------------------------------------------------------------------------------------------

    @Test
    fun codeExchangeSigned() = runBlocking<Unit> {
        val result = api.exchangeCode(profile, DEVICE_ID, AuthCode(KiaMockServers.CODE))

        assertEquals("token-de-prueba-access", successOf(result).accessToken)
        val received = servers.last("cci", KiaMockServers.TOKEN)
        assertEquals("POST", received.request.method)
        assertEquals(KiaMockServers.CODE, received.request.url.queryParameter("code"))
        assertEquals(0L, received.request.bodySize)
        assertSignatureHeaders(received, body = "")
    }

    @Test
    fun ccsExchangeHeaders() = runBlocking<Unit> {
        val tokens = cciTokens(exchangeable = "token-de-prueba-exchangeable", access = "Bearer token-de-prueba-access")

        val result = api.exchangeCcs(profile, DEVICE_ID, tokens)

        assertEquals("token-de-prueba-ccs-1", successOf(result).accessToken)
        assertEquals(3600, successOf(result).expiresInSeconds)
        val received = servers.last("cci", KiaMockServers.TOKEN_EXCHANGE)
        assertEquals("CCS", received.request.url.queryParameter("serviceType"))
        assertEquals("Bearer token-de-prueba-access", received.request.headers["authorization"])
        assertEquals("token-de-prueba-non-ccs", received.request.headers["Authentication"])
        assertEquals("token-de-prueba-exchangeable", received.request.headers["exchangeable-token"])
        assertEquals("token-de-prueba-non-ccs", received.request.headers["non-ccs-token"])
        assertSignatureHeaders(received, body = "")

        api.exchangeCcs(profile, DEVICE_ID, cciTokens(exchangeable = ""))
        val second = servers.last("cci", KiaMockServers.TOKEN_EXCHANGE)
        assertEquals(null, second.request.headers["exchangeable-token"])
        assertEquals(null, second.request.headers["non-ccs-token"])
    }

    @Test
    fun refreshSignedOverBodyAndCookieT() = runBlocking<Unit> {
        servers.on("cci", KiaMockServers.TOKEN_REFRESH) {
            KiaMockServers.json(200, """{"accessToken": "token-de-prueba-access-2"}""").newBuilder()
                .addHeader("Set-Cookie", "t=token-de-prueba-cookie-t; Path=/")
                .build()
        }
        val previous = cciTokens(exchangeable = "token-de-prueba-exchangeable", access = "Bearer token-de-prueba-access")

        val refreshed = successOf(api.refreshCci(profile, DEVICE_ID, previous))

        assertEquals("token-de-prueba-access-2", refreshed.accessToken)
        assertEquals(previous.refreshToken, refreshed.refreshToken)
        assertEquals("token-de-prueba-cookie-t", refreshed.exchangeableAccessToken)
        val received = servers.last("cci", KiaMockServers.TOKEN_REFRESH)
        assertEquals("application/json", received.request.headers["Content-Type"])
        val body = Json.parseToJsonElement(received.body) as JsonObject
        assertEquals(REFRESH_FIELDS.split(" ").toSet(), body.keys)
        assertEquals(JsonPrimitive("token-de-prueba-access"), body["accessToken"])
        assertSignatureHeaders(received, body = received.body)
    }

    @Test
    fun refreshIgnoresOtherCookies() = runBlocking<Unit> {
        servers.on("cci", KiaMockServers.TOKEN_REFRESH) {
            KiaMockServers.json(200, """{"accessToken": "token-de-prueba-access-2"}""").newBuilder()
                .addHeader("Set-Cookie", "at=token-de-prueba-otra; Path=/")
                .build()
        }
        val previous = cciTokens(exchangeable = "token-de-prueba-exchangeable")

        val refreshed = successOf(api.refreshCci(profile, DEVICE_ID, previous))

        assertEquals("token-de-prueba-exchangeable", refreshed.exchangeableAccessToken)
    }

    // --- CA15 ---------------------------------------------------------------------------------------------

    @Test
    fun gateRejectionIsProfileOutdated() = runBlocking<Unit> {
        for (code in listOf(9035, 9036, 9037)) {
            respondToCciSteps { KiaMockServers.json(401, """{"code": $code, "message": "TEST"}""") }
            for ((step, result) in callCciSteps()) {
                assertEquals("$step $code", AuthResult.Failure(AuthError.SigningProfileOutdated(code)), result)
            }
        }
    }

    @Test
    fun serverErrorIsUnavailable() = runBlocking<Unit> {
        respondToCciSteps { KiaMockServers.json(502, """{"code": 9001, "message": "TEST"}""") }

        for ((step, result) in callCciSteps()) {
            assertEquals(step.name, AuthResult.Failure(AuthError.ServerUnavailable(step, 502)), result)
        }
    }

    @Test
    fun businessErrorIsUnexpected() = runBlocking<Unit> {
        respondToCciSteps { KiaMockServers.json(400, """{"code": 9013, "message": "TEST"}""") }

        for ((step, result) in callCciSteps()) {
            assertEquals(step.name, AuthResult.Failure(AuthError.Unexpected(step, 400, 9013)), result)
        }
    }

    @Test
    fun registerDeviceStampAndBody() = runBlocking<Unit> {
        val result = api.registerDevice(profile)

        assertEquals("00000000-0000-0000-0000-000000000010", successOf(result))
        val received = servers.last("ccapi", KiaMockServers.REGISTER)
        val headers = received.request.headers
        assertEquals("POST", received.request.method)
        assertEquals(CcapiStamp.compute(profile, NOW / 1000), headers["Stamp"])
        assertEquals(profile.ccspServiceId, headers["ccsp-service-id"])
        assertEquals(profile.ccspApplicationId, headers["ccsp-application-id"])
        assertEquals("application/json;charset=UTF-8", headers["Content-Type"])
        assertEquals(profile.ccapiUserAgent, headers["User-Agent"])
        val body = Json.parseToJsonElement(received.body) as JsonObject
        assertEquals(setOf("pushRegId", "pushType", "uuid"), body.keys)
        assertTrue((body["pushRegId"] as JsonPrimitive).content.matches(Regex("^[0-9a-f]{64}$")))
        assertEquals(JsonPrimitive("TEST"), body["pushType"])
        assertEquals(4, UUID.fromString((body["uuid"] as JsonPrimitive).content).version())
    }

    @Test
    fun registerDeviceServerError() = runBlocking<Unit> {
        servers.on("ccapi", KiaMockServers.REGISTER) { KiaMockServers.json(503, "{}") }

        assertEquals(
            AuthResult.Failure(AuthError.ServerUnavailable(AuthStep.REGISTER_DEVICE, 503)),
            api.registerDevice(profile),
        )
    }

    // --- CA16 ---------------------------------------------------------------------------------------------

    @Test
    fun gateCountsEveryHop() = runBlocking<Unit> {
        val deviceId = successOf(api.registerDevice(profile))
        val code = successOf(api.signIn(profile, USER, PASSWORD))
        val cci = successOf(api.exchangeCode(profile, deviceId, code))
        successOf(api.exchangeCcs(profile, deviceId, cci))

        assertEquals(7, servers.total())
        assertEquals(servers.total(), acquired.get())
        assertEquals(0, reported.get())
    }

    // --- #7: códigos de límite (CA16, CA16b) ---------------------------------------------------------------

    @Test
    fun rateLimitIsReported() = runBlocking<Unit> {
        servers.on("ccapi", KiaMockServers.REGISTER) { KiaMockServers.json(429, "{}") }
        assertEquals(AuthResult.Failure(AuthError.RateLimited), api.registerDevice(profile))
        assertEquals(1, reported.get())

        servers.on("idp", KiaMockServers.CERTS) { MockResponse.Builder().code(429).build() }
        assertEquals(AuthResult.Failure(AuthError.RateLimited), api.signIn(profile, USER, PASSWORD))
        assertEquals(2, reported.get())

        servers.on("cci", KiaMockServers.TOKEN) { KiaMockServers.json(429, "{}") }
        assertEquals(
            AuthResult.Failure(AuthError.RateLimited),
            api.exchangeCode(profile, DEVICE_ID, AuthCode(KiaMockServers.CODE)),
        )
        assertEquals(3, reported.get())

        servers.on("idp", KiaMockServers.AUTHORIZE) {
            MockResponse.Builder().code(200).body("<html>Abusing Request detected</html>").build()
        }
        assertEquals(AuthResult.Failure(AuthError.Blocked), api.signIn(profile, USER, PASSWORD))
        assertEquals(4, reported.get())
    }

    /** #8: un 429 en cualquier paso da RateLimited, se anota y no se envía la petición siguiente. */
    @Test
    fun http429IsRateLimitedInEveryStep() = runBlocking<Unit> {
        val signInSteps = listOf(
            KiaMockServers.AUTHORIZE to 1,
            KiaMockServers.HOP to 2,
            KiaMockServers.CERTS to 3,
            KiaMockServers.SIGNIN to 4,
        )
        for ((path, sentRequests) in signInSteps) {
            assertRateLimited(path, sentRequests, "idp", path) { api -> api.signIn(profile, USER, PASSWORD) }
        }
        assertRateLimited("register", 1, "ccapi", KiaMockServers.REGISTER) { api -> api.registerDevice(profile) }
        assertRateLimited("code", 1, "cci", KiaMockServers.TOKEN) { api ->
            api.exchangeCode(profile, DEVICE_ID, AuthCode(KiaMockServers.CODE))
        }
        assertRateLimited("ccs", 1, "cci", KiaMockServers.TOKEN_EXCHANGE) { api ->
            api.exchangeCcs(profile, DEVICE_ID, cciTokens(exchangeable = ""))
        }
        assertRateLimited("refresh", 1, "cci", KiaMockServers.TOKEN_REFRESH) { api ->
            api.refreshCci(profile, DEVICE_ID, cciTokens(exchangeable = ""))
        }
    }

    @Test
    fun registerRateLimitClosesGate() = runBlocking<Unit> {
        servers.on("ccapi", KiaMockServers.REGISTER) { KiaMockServers.json(200, Fixtures.read("error_rate_limit_bk02.json")) }
        assertEquals(AuthResult.Failure(AuthError.RateLimited), api.registerDevice(profile))
        assertEquals(1, reported.get())

        servers.on("ccapi", KiaMockServers.REGISTER) {
            KiaMockServers.json(200, """{"retCode":"F","resCode":"BK01","msgId":"00000000-0000-0000-0000-000000000099"}""")
        }
        assertEquals(AuthResult.Failure(AuthError.Blocked), api.registerDevice(profile))
        assertEquals(2, reported.get())

        // Otro error del registro sigue siendo Unexpected (y SessionManager usa su plan B).
        servers.on("ccapi", KiaMockServers.REGISTER) { KiaMockServers.json(200, """{"retCode":"F","resCode":"1234"}""") }
        assertEquals(AuthResult.Failure(AuthError.Unexpected(AuthStep.REGISTER_DEVICE, 200, null)), api.registerDevice(profile))
        assertEquals(2, reported.get())
    }

    @Test
    fun gateDenialStopsBeforeSending() = runBlocking<Unit> {
        allowed = 2

        assertEquals(AuthResult.Failure(AuthError.BudgetExhausted), api.signIn(profile, USER, PASSWORD))

        assertEquals(2, servers.total())
    }

    @Test
    fun ioErrorIsNetwork() = runBlocking<Unit> {
        val closed = MockWebServer()
        closed.start()
        val url = closed.url("/")
        closed.close()
        val offline = KiaAuthApi(KiaHttpClientFactory.create(), KiaEuEndpoints(url, url, url), gate, clock = { NOW })

        assertEquals(AuthResult.Failure(AuthError.Network), offline.signIn(profile, USER, PASSWORD))
        assertEquals(AuthResult.Failure(AuthError.Network), offline.exchangeCode(profile, DEVICE_ID, AuthCode("abc")))
        assertEquals(AuthResult.Failure(AuthError.Network), offline.registerDevice(profile))
    }

    // --- Ayudantes ----------------------------------------------------------------------------------------

    /** Servidores nuevos con un 429 en [server] [path]: [call] da RateLimited, una anotación y [sentRequests] peticiones. */
    private suspend fun assertRateLimited(
        label: String,
        sentRequests: Int,
        server: String,
        path: String,
        call: suspend (KiaAuthApi) -> AuthResult<*>,
    ) {
        val fresh = KiaMockServers()
        try {
            val count = AtomicInteger()
            val ownGate = object : RequestGate {
                override suspend fun tryAcquire(): Boolean = true

                override suspend fun reportRateLimited() {
                    count.incrementAndGet()
                }
            }
            fresh.on(server, path) { MockResponse.Builder().code(429).build() }
            val freshApi = KiaAuthApi(KiaHttpClientFactory.create(), fresh.endpoints, ownGate, clock = { NOW })

            assertEquals(label, AuthResult.Failure(AuthError.RateLimited), call(freshApi))
            assertEquals(label, 1, count.get())
            assertEquals(label, sentRequests, fresh.total())
        } finally {
            fresh.close()
        }
    }

    private fun assertSignatureHeaders(received: KiaMockServers.Received, body: String) {
        val headers = received.request.headers
        assertEquals(profile.cciPackageId, headers["client-id"])
        assertEquals(profile.cciClientName, headers["client-name"])
        assertEquals(profile.cciClientVersion, headers["client-version"])
        assertEquals(profile.cciClientOsCode, headers["client-os-code"])
        assertEquals(profile.cciClientOsVersion, headers["client-os-version"])
        assertEquals(DEVICE_ID, headers["client-device-id"])
        assertEquals(profile.cciDeviceModel, headers["client-device-model"])
        assertEquals(profile.cciNotificationProvider, headers["client-notification-provider-type"])
        assertEquals("EN", headers["locale"])
        assertEquals("+01:00", headers["timezone"])
        assertTrue(headers["App-Request-Id"].orEmpty().matches(Regex("^[0-9A-F]{24}_${DEVICE_ID.replace("-", "")}_AOS$")))
        assertEquals("Kia", headers["X-Brand"])
        assertEquals("eu", headers["X-Region"])
        assertEquals(profile.cciUserAgent, headers["User-Agent"])
        assertEquals("*/*", headers["Accept"])
        assertEquals("en", headers["Accept-Language"])
        assertEquals(NOW.toString(), headers["X-Timestamp"])
        assertEquals(CciFingerprint.compute(profile, NOW.toString(), body), headers["X-Fingerprint"])
    }

    private fun respondToCciSteps(response: () -> MockResponse) {
        for (path in listOf(KiaMockServers.TOKEN, KiaMockServers.TOKEN_EXCHANGE, KiaMockServers.TOKEN_REFRESH)) {
            servers.on("cci", path) { response() }
        }
    }

    private suspend fun callCciSteps(): List<Pair<AuthStep, AuthResult<*>>> = listOf(
        AuthStep.CODE_EXCHANGE to api.exchangeCode(profile, DEVICE_ID, AuthCode(KiaMockServers.CODE)),
        AuthStep.CCS_EXCHANGE to api.exchangeCcs(profile, DEVICE_ID, cciTokens(exchangeable = "")),
        AuthStep.REFRESH to api.refreshCci(profile, DEVICE_ID, cciTokens(exchangeable = "")),
    )

    private fun redirect(location: String): MockResponse =
        MockResponse.Builder().code(302).addHeader("Location", location).build()

    private fun formOf(body: String): Map<String, String> = body.split("&").associate { pair ->
        val (name, value) = pair.split("=", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        URLDecoder.decode(name, "UTF-8") to URLDecoder.decode(value, "UTF-8")
    }

    private fun cciTokens(exchangeable: String, access: String = "token-de-prueba-access"): CciTokens = CciTokens(
        accessToken = access,
        refreshToken = "token-de-prueba-refresh",
        exchangeableAccessToken = exchangeable,
        exchangeableRefreshToken = "",
        nonCcsToken = "token-de-prueba-non-ccs",
        nonCcsRefreshToken = "",
        idToken = "",
    )

    private fun <T> successOf(result: AuthResult<T>): T {
        assertTrue(result.toString(), result is AuthResult.Success)
        return (result as AuthResult.Success).value
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val USER = "usuario-de-prueba"
        const val PASSWORD = "contraseña-de-prueba"
        const val DEVICE_ID = "00000000-0000-0000-0000-000000000010"
        const val MARKER = "MARCADOR-SECRETO"
        const val REFRESH_FIELDS =
            "accessToken refreshToken exchangeableAccessToken exchangeableRefreshToken nonCcsToken nonCcsRefreshToken idToken"
    }
}
