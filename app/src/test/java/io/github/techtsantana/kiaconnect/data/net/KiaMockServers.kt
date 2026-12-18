package io.github.techtsantana.kiaconnect.data.net

import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.auth.RsaTestKeys
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import java.io.Closeable
import java.security.KeyPair
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tres MockWebServer (idp, cci y ccapi) con un Dispatcher por ruta. Por defecto responden el camino feliz con
 * las fixtures sintéticas; cada test cambia lo que necesite con [on]. Anota cada petición, en orden, en
 * [requests]. Solo existe bajo `src/test`.
 */
internal class KiaMockServers : Closeable {

    /** Una petición recibida: servidor ("idp", "cci" o "ccapi") y la petición. */
    class Received(val server: String, val request: RecordedRequest) {
        val path: String get() = request.url.encodedPath
        val body: String get() = request.body?.utf8() ?: ""
        override fun toString(): String = "$server ${request.method} $path"
    }

    val rsa: KeyPair = RsaTestKeys.generate(2048)
    val idp = MockWebServer()
    val cci = MockWebServer()
    val ccapi = MockWebServer()
    val requests: MutableList<Received> = Collections.synchronizedList(mutableListOf())

    private val handlers = HashMap<String, (RecordedRequest) -> MockResponse>()
    private val ccsCounter = AtomicInteger()

    init {
        val (n, e) = RsaTestKeys.jwkParts(rsa)
        val certs = Fixtures.read("cci_certs_template.json").replace("__N__", n).replace("__E__", e)
        on("ccapi", REGISTER) { json(200, Fixtures.read("notifications_register.json")) }
        on("idp", AUTHORIZE) {
            MockResponse.Builder().code(302)
                .addHeader("Location", HOP)
                .addHeader("Set-Cookie", "TESTsesion=valor-de-prueba; Path=/")
                .build()
        }
        on("idp", HOP) { MockResponse.Builder().code(200).body("<html>formulario de prueba</html>").build() }
        on("idp", CERTS) { json(200, certs) }
        on("idp", SIGNIN) {
            MockResponse.Builder().code(302).addHeader("Location", "https://test.invalid/redirect?code=$CODE&state=ccsp").build()
        }
        on("cci", TOKEN) { json(200, Fixtures.read("cci_token_response.json")) }
        on("cci", TOKEN_EXCHANGE) {
            json(200, """{"accessToken": "token-de-prueba-ccs-${ccsCounter.incrementAndGet()}", "expiresTime": 3600}""")
        }
        on("cci", TOKEN_REFRESH) { json(200, Fixtures.read("cci_refresh_response_partial.json")) }

        listOf("idp" to idp, "cci" to cci, "ccapi" to ccapi).forEach { (name, server) ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests += Received(name, request)
                    val handler = synchronized(handlers) { handlers["$name ${request.url.encodedPath}"] }
                    return handler?.invoke(request) ?: MockResponse.Builder().code(404).build()
                }
            }
            server.start()
        }
    }

    val endpoints: KiaEuEndpoints
        get() = KiaEuEndpoints(idp.url("/"), cci.url("/"), ccapi.url("/"))

    fun on(server: String, path: String, handler: (RecordedRequest) -> MockResponse) {
        synchronized(handlers) { handlers["$server $path"] = handler }
    }

    fun total(): Int = idp.requestCount + cci.requestCount + ccapi.requestCount

    fun last(server: String, path: String): Received =
        synchronized(requests) { requests.last { it.server == server && it.path == path } }

    override fun close() {
        idp.close()
        cci.close()
        ccapi.close()
    }

    companion object {
        const val REGISTER = "/api/v1/spa/notifications/register"
        const val AUTHORIZE = "/auth/api/v2/user/oauth2/authorize"
        const val HOP = "/auth/hop"
        const val CERTS = "/auth/api/v1/accounts/certs"
        const val SIGNIN = "/auth/account/signin"
        const val TOKEN = "/auth/v1/token"
        const val TOKEN_EXCHANGE = "/auth/v1/token-exchange"
        const val TOKEN_REFRESH = "/auth/v2/token-refresh"
        const val CODE = "codigo-de-prueba"

        fun json(code: Int, body: String): MockResponse =
            MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()
    }
}
