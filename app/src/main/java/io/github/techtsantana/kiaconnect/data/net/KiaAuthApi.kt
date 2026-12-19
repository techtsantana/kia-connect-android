// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py, cci_auth.py y ApiImplType1.py.
package io.github.techtsantana.kiaconnect.data.net

import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.ServerErrorKind
import io.github.techtsantana.kiaconnect.core.auth.AuthApi
import io.github.techtsantana.kiaconnect.core.auth.AuthCode
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.AuthStep
import io.github.techtsantana.kiaconnect.core.auth.CcapiStamp
import io.github.techtsantana.kiaconnect.core.auth.CciFingerprint
import io.github.techtsantana.kiaconnect.core.auth.CciResponseParser
import io.github.techtsantana.kiaconnect.core.auth.CciTokens
import io.github.techtsantana.kiaconnect.core.auth.CcsToken
import io.github.techtsantana.kiaconnect.core.auth.PasswordCipher
import io.github.techtsantana.kiaconnect.core.auth.RequestGate
import io.github.techtsantana.kiaconnect.core.auth.SignInOutcome
import io.github.techtsantana.kiaconnect.core.auth.SignInRedirect
import io.github.techtsantana.kiaconnect.core.auth.SigningProfile
import io.github.techtsantana.kiaconnect.core.auth.HeaderValues
import io.github.techtsantana.kiaconnect.core.auth.toLowerHex
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId

/**
 * Las siete llamadas de autenticación de la región 1, sin rutas *legacy* (Decisión 3 del plan de #6).
 *
 * Reglas:
 * - `gate.tryAcquire()` antes de cada petición, también de cada salto de redirección; si dice que no, no se envía.
 * - Solo se captura `IOException` (→ Network). Las respuestas se cierran siempre y el cuerpo se lee con
 *   `peekBody(256 KiB)`.
 * - URLs solo con `HttpUrl.Builder`/`newBuilder()` sobre [KiaEuEndpoints]; un `Location` solo con
 *   `HttpUrl.resolve`. Tipos de contenido, constantes. Ningún valor del servidor va a una cabecera sin haber
 *   pasado su patrón (lo hacen los parsers).
 * - Cookies solo en authorize, certs y signin, con un [InMemoryCookieJar] nuevo por llamada a [signIn].
 * - Ningún error lleva texto de la respuesta.
 * - #7: un HTTP 429 en cualquier paso, el bloqueo del WAF y un código de límite o de bloqueo en el registro llaman a
 *   `gate.reportRateLimited()` (el presupuesto queda cerrado hasta mañana). Desde #8 un 429 da siempre
 *   `AuthError.RateLimited` y no se envía el paso siguiente.
 */
class KiaAuthApi(
    private val client: OkHttpClient,
    private val endpoints: KiaEuEndpoints,
    private val gate: RequestGate,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: SecureRandom = SecureRandom(),
) : AuthApi {

    override suspend fun registerDevice(profile: SigningProfile): AuthResult<String> {
        val url = endpoints.ccapiBase.newBuilder().addPathSegments("api/v1/spa/notifications/register").build()
        val body = buildJsonObject {
            put("pushRegId", randomHex(PUSH_REG_ID_BYTES))
            put("pushType", profile.pushType)
            put("uuid", randomUuid())
        }.toString()
        val request = Request.Builder()
            .url(url)
            .header("ccsp-service-id", profile.ccspServiceId)
            .header("ccsp-application-id", profile.ccspApplicationId)
            .header("Stamp", CcapiStamp.compute(profile, clock() / 1000))
            .header("User-Agent", profile.ccapiUserAgent)
            .post(body.toByteArray(Charsets.UTF_8).toRequestBody(JSON_UTF8))
            .build()
        val response = when (val sent = send(client, request)) {
            is Sent.Failed -> return fail(sent.error)
            is Sent.Received -> sent
        }
        if (response.code in SERVER_ERRORS) return fail(AuthError.ServerUnavailable(AuthStep.REGISTER_DEVICE, response.code))
        return when (val parsed = KiaResponseParser.parseDeviceRegistration(response.body, response.code)) {
            is ApiResult.Success -> AuthResult.Success(parsed.value)
            is ApiResult.Failure -> when ((parsed.error as? ApiError.Server)?.kind) {
                ServerErrorKind.RATE_LIMIT -> {
                    gate.reportRateLimited()
                    fail(AuthError.RateLimited)
                }
                ServerErrorKind.ACCOUNT_BLOCKED -> {
                    gate.reportRateLimited()
                    fail(AuthError.Blocked)
                }
                else -> fail(AuthError.Unexpected(AuthStep.REGISTER_DEVICE, response.code, null))
            }
        }
    }

    override suspend fun signIn(profile: SigningProfile, username: String, password: String): AuthResult<AuthCode> {
        val idp = client.newBuilder().cookieJar(InMemoryCookieJar()).build()

        // 1. authorize, con las redirecciones seguidas a mano y solo dentro del mismo origen.
        var url = endpoints.idpBase.newBuilder()
            .addPathSegments("auth/api/v2/user/oauth2/authorize")
            .addQueryParameter("response_type", "code")
            .addQueryParameter("client_id", profile.oneAppClientId)
            .addQueryParameter("redirect_uri", profile.oneAppRedirectUri)
            .addQueryParameter("lang", "en")
            .addQueryParameter("state", "ccsp")
            .addQueryParameter("country", "de")
            .build()
        var hops = 0
        var blockedRedirect = false
        var last: Sent.Received? = null
        while (true) {
            val authorize = when (val sent = send(idp, get(url, profile.idpUserAgent))) {
                is Sent.Failed -> return fail(sent.error)
                is Sent.Received -> sent
            }
            last = authorize
            if (authorize.code in SERVER_ERRORS) {
                return fail(AuthError.ServerUnavailable(AuthStep.AUTHORIZE, authorize.code))
            }
            if (authorize.code !in REDIRECTS) break
            val location = authorize.headers["Location"] ?: break
            val next = authorize.url.resolve(location)
                ?: return fail(AuthError.Unexpected(AuthStep.AUTHORIZE, authorize.code, null))
            if (!sameOrigin(next, endpoints.idpBase)) {
                blockedRedirect = BLOCKED_URL_MARK in next.toString()
                break
            }
            if (hops == MAX_REDIRECTS) return fail(AuthError.Unexpected(AuthStep.AUTHORIZE, authorize.code, null))
            hops++
            url = next
        }
        // El bucle solo sale tras asignar `last`: el compilador lo sabe y no hace falta comprobar null.
        val authorize: Sent.Received = last
        if (blockedRedirect ||
            BLOCKED_BODY_MARK in authorize.body.lowercase() ||
            BLOCKED_URL_MARK in authorize.url.toString()
        ) {
            gate.reportRateLimited()
            return fail(AuthError.Blocked)
        }

        // 2. Clave RSA y contraseña cifrada.
        val certsUrl = endpoints.idpBase.newBuilder().addPathSegments("auth/api/v1/accounts/certs").build()
        val certs = when (val sent = send(idp, get(certsUrl, profile.idpUserAgent))) {
            is Sent.Failed -> return fail(sent.error)
            is Sent.Received -> sent
        }
        if (certs.code in SERVER_ERRORS) return fail(AuthError.ServerUnavailable(AuthStep.CERTS, certs.code))
        if (certs.code != HTTP_OK) return fail(AuthError.Unexpected(AuthStep.CERTS, certs.code, null))
        val jwk = CciResponseParser.parseJwk(certs.body)
            ?: return fail(AuthError.Unexpected(AuthStep.CERTS, certs.code, null))
        val encryptedPassword = PasswordCipher.encrypt(password, jwk.n, jwk.e)
            ?: return fail(AuthError.Unexpected(AuthStep.CERTS, certs.code, null))

        // 3. signin, sin seguir la redirección.
        val signinUrl = endpoints.idpBase.newBuilder().addPathSegments("auth/account/signin").build()
        val form = FormBody.Builder()
            .add("client_id", profile.oneAppClientId)
            .add("encryptedPassword", "true")
            .add("password", encryptedPassword)
            .add("redirect_uri", profile.oneAppRedirectUri)
            .add("scope", "")
            .add("nonce", "")
            .add("state", "ccsp")
            .add("username", username)
            .add("connector_session_key", "")
            .add("kid", jwk.kid)
            .add("_csrf", "")
            .build()
        val signinRequest = Request.Builder().url(signinUrl).header("User-Agent", profile.idpUserAgent).post(form).build()
        val signin = when (val sent = send(idp, signinRequest)) {
            is Sent.Failed -> return fail(sent.error)
            is Sent.Received -> sent
        }
        if (signin.code in SERVER_ERRORS) return fail(AuthError.ServerUnavailable(AuthStep.SIGN_IN, signin.code))
        if (signin.code != HTTP_FOUND) return fail(AuthError.Unexpected(AuthStep.SIGN_IN, signin.code, null))
        val location = signin.headers["Location"]?.let { signin.url.resolve(it) }
        return when (val outcome = SignInRedirect.classify(location)) {
            is SignInOutcome.Code -> AuthResult.Success(outcome.code)
            SignInOutcome.InvalidCredentials, SignInOutcome.BackToLogin ->
                fail(AuthError.InvalidCredentials(passwordLongerThan20 = password.length > PASSWORD_HINT_LENGTH))
            SignInOutcome.ConsentRequired -> fail(AuthError.ConsentRequired)
            SignInOutcome.Rejected, SignInOutcome.Unknown -> fail(AuthError.Unexpected(AuthStep.SIGN_IN, signin.code, null))
        }
    }

    override suspend fun exchangeCode(profile: SigningProfile, deviceId: String, code: AuthCode): AuthResult<CciTokens> {
        if (!validDeviceId(deviceId)) return fail(AuthError.Unexpected(AuthStep.CODE_EXCHANGE, null, null))
        val url = endpoints.cciBase.newBuilder()
            .addPathSegments("auth/v1/token")
            .addQueryParameter("code", code.value)
            .build()
        val request = signed(profile, deviceId, url, body = "").post(EMPTY_BODY).build()
        val response = when (val sent = send(client, request)) {
            is Sent.Failed -> return fail(sent.error)
            is Sent.Received -> sent
        }
        return cciOutcome(AuthStep.CODE_EXCHANGE, response) { CciResponseParser.parseCciTokens(it) }
    }

    override suspend fun exchangeCcs(profile: SigningProfile, deviceId: String, tokens: CciTokens): AuthResult<CcsToken> {
        if (!validDeviceId(deviceId)) return fail(AuthError.Unexpected(AuthStep.CCS_EXCHANGE, null, null))
        val url = endpoints.cciBase.newBuilder()
            .addPathSegments("auth/v1/token-exchange")
            .addQueryParameter("serviceType", "CCS")
            .build()
        val builder = signed(profile, deviceId, url, body = "")
            .header("authorization", "Bearer " + bare(tokens.accessToken))
            .header("Authentication", tokens.nonCcsToken)
        if (tokens.exchangeableAccessToken.isNotEmpty()) {
            builder.header("exchangeable-token", tokens.exchangeableAccessToken)
            builder.header("non-ccs-token", tokens.nonCcsToken)
        }
        val response = when (val sent = send(client, builder.post(EMPTY_BODY).build())) {
            is Sent.Failed -> return fail(sent.error)
            is Sent.Received -> sent
        }
        return cciOutcome(AuthStep.CCS_EXCHANGE, response) { CciResponseParser.parseCcsToken(it) }
    }

    override suspend fun refreshCci(profile: SigningProfile, deviceId: String, tokens: CciTokens): AuthResult<CciTokens> {
        if (!validDeviceId(deviceId)) return fail(AuthError.Unexpected(AuthStep.REFRESH, null, null))
        val url = endpoints.cciBase.newBuilder().addPathSegments("auth/v2/token-refresh").build()
        val body = buildJsonObject {
            put("accessToken", bare(tokens.accessToken))
            put("refreshToken", tokens.refreshToken)
            put("exchangeableAccessToken", tokens.exchangeableAccessToken)
            put("exchangeableRefreshToken", tokens.exchangeableRefreshToken)
            put("nonCcsToken", tokens.nonCcsToken)
            put("nonCcsRefreshToken", tokens.nonCcsRefreshToken)
            put("idToken", tokens.idToken)
        }.toString()
        val request = signed(profile, deviceId, url, body)
            .post(body.toByteArray(Charsets.UTF_8).toRequestBody(JSON))
            .build()
        val response = when (val sent = send(client, request)) {
            is Sent.Failed -> return fail(sent.error)
            is Sent.Received -> sent
        }
        return cciOutcome(AuthStep.REFRESH, response) { responseBody ->
            val refreshed = CciResponseParser.parseRefresh(responseBody, tokens) ?: return@cciOutcome null
            val cookieToken = Cookie.parseAll(response.url, response.headers)
                .lastOrNull { it.name == EXCHANGEABLE_COOKIE && it.value.isNotEmpty() }
                ?.value
            when {
                cookieToken == null -> refreshed
                !isToken(cookieToken) -> null
                else -> CciTokens(
                    accessToken = refreshed.accessToken,
                    refreshToken = refreshed.refreshToken,
                    exchangeableAccessToken = cookieToken,
                    exchangeableRefreshToken = refreshed.exchangeableRefreshToken,
                    nonCcsToken = refreshed.nonCcsToken,
                    nonCcsRefreshToken = refreshed.nonCcsRefreshToken,
                    idToken = refreshed.idToken,
                )
            }
        }
    }

    // --- Piezas comunes -----------------------------------------------------------------------------------

    /** Lo recibido de una petición: código, cabeceras, cuerpo (como mucho 256 KiB) y la URL pedida. */
    private sealed interface Sent {
        class Received(val code: Int, val headers: Headers, val body: String, val url: HttpUrl) : Sent {
            override fun toString(): String = "Received(<redactado>)"
        }

        data class Failed(val error: AuthError) : Sent
    }

    private suspend fun send(httpClient: OkHttpClient, request: Request): Sent {
        if (!gate.tryAcquire()) return Sent.Failed(AuthError.BudgetExhausted)
        val sent = try {
            httpClient.newCall(request).await().use { response ->
                Sent.Received(response.code, response.headers, response.peekBody(MAX_BODY_BYTES).string(), request.url)
            }
        } catch (e: IOException) {
            // La excepción no se guarda: su mensaje puede llevar el host o detalles de la conexión.
            Sent.Failed(AuthError.Network)
        }
        // #8: un 429 corta cualquier paso (también un salto de authorize) con RateLimited, sin plan B en SessionManager.
        if (sent is Sent.Received && sent.code == HTTP_TOO_MANY_REQUESTS) {
            gate.reportRateLimited()
            return Sent.Failed(AuthError.RateLimited)
        }
        return sent
    }

    private fun <T> cciOutcome(step: AuthStep, response: Sent.Received, parse: (String) -> T?): AuthResult<T> {
        if (response.code == HTTP_OK) {
            val value = parse(response.body) ?: return fail(AuthError.Unexpected(step, response.code, null))
            return AuthResult.Success(value)
        }
        if (response.code in SERVER_ERRORS) return fail(AuthError.ServerUnavailable(step, response.code))
        CciResponseParser.gateRejectionCode(response.code, response.body)?.let {
            return fail(AuthError.SigningProfileOutdated(it))
        }
        return fail(AuthError.Unexpected(step, response.code, CciResponseParser.serverCode(response.body)))
    }

    /** Cabeceras de firma de CCI (cci_fingerprint.py:97-124, cci_auth.py:63-82). */
    private fun signed(profile: SigningProfile, deviceId: String, url: HttpUrl, body: String): Request.Builder {
        val now = clock()
        val timestamp = now.toString()
        return Request.Builder()
            .url(url)
            .header("client-id", profile.cciPackageId)
            .header("client-name", profile.cciClientName)
            .header("client-version", profile.cciClientVersion)
            .header("client-os-code", profile.cciClientOsCode)
            .header("client-os-version", profile.cciClientOsVersion)
            .header("client-device-id", deviceId)
            .header("client-device-model", profile.cciDeviceModel)
            .header("client-notification-provider-type", profile.cciNotificationProvider)
            .header("locale", "EN")
            .header("timezone", TIMEZONE.rules.getOffset(Instant.ofEpochMilli(now)).id)
            .header("App-Request-Id", randomHex(APP_REQUEST_ID_BYTES).uppercase() + "_" + deviceId.replace("-", "") + "_AOS")
            .header("X-Brand", "Kia")
            .header("X-Region", "eu")
            .header("User-Agent", profile.cciUserAgent)
            .header("Accept", "*/*")
            .header("Accept-Language", "en")
            .header("X-Timestamp", timestamp)
            .header("X-Fingerprint", CciFingerprint.compute(profile, timestamp, body))
    }

    private fun get(url: HttpUrl, userAgent: String): Request =
        Request.Builder().url(url).header("User-Agent", userAgent).get().build()

    private fun sameOrigin(a: HttpUrl, b: HttpUrl): Boolean = a.scheme == b.scheme && a.host == b.host && a.port == b.port

    private fun bare(token: String): String = token.removePrefix("Bearer ").trim()

    private fun validDeviceId(deviceId: String): Boolean = HeaderValues.DEVICE_ID.matches(deviceId)

    private fun isToken(value: String): Boolean = HeaderValues.TOKEN.matches(value)

    private fun randomHex(bytes: Int): String {
        val buffer = ByteArray(bytes)
        random.nextBytes(buffer)
        return buffer.toLowerHex()
    }

    /** UUID v4 con los bytes de [random]. */
    private fun randomUuid(): String {
        val b = ByteArray(16)
        random.nextBytes(b)
        b[6] = ((b[6].toInt() and 0x0f) or 0x40).toByte()
        b[8] = ((b[8].toInt() and 0x3f) or 0x80).toByte()
        val hex = b.toLowerHex()
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
            "${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    private fun fail(error: AuthError): AuthResult.Failure = AuthResult.Failure(error)

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_FOUND = 302
        const val HTTP_TOO_MANY_REQUESTS = 429
        val SERVER_ERRORS = 500..599
        val REDIRECTS = setOf(301, 302, 303, 307, 308)
        const val MAX_REDIRECTS = 10
        const val MAX_BODY_BYTES = 256L * 1024
        const val PUSH_REG_ID_BYTES = 32
        const val APP_REQUEST_ID_BYTES = 12
        const val PASSWORD_HINT_LENGTH = 20
        const val BLOCKED_BODY_MARK = "abusing"
        const val BLOCKED_URL_MARK = "/error?status=400"
        const val EXCHANGEABLE_COOKIE = "t"

        val TIMEZONE: ZoneId = ZoneId.of("Europe/Berlin")
        val JSON_UTF8 = "application/json;charset=UTF-8".toMediaType()
        val JSON = "application/json".toMediaType()
        val EMPTY_BODY: RequestBody = ByteArray(0).toRequestBody(null)
    }
}
