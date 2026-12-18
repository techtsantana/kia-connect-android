package io.github.techtsantana.kiaconnect.data.net

import androidx.datastore.preferences.core.byteArrayPreferencesKey
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.RequestGate
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.auth.TestProfiles
import io.github.techtsantana.kiaconnect.core.secure.AccountSecrets
import io.github.techtsantana.kiaconnect.core.secure.AesGcmCipher
import io.github.techtsantana.kiaconnect.core.secure.SecureEntry
import io.github.techtsantana.kiaconnect.core.secure.SoftwareKeyProvider
import io.github.techtsantana.kiaconnect.data.secure.DataStoreSecureStore
import io.github.techtsantana.kiaconnect.data.secure.InMemoryPreferencesDataStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA21: de extremo a extremo con KiaAuthApi y SessionManager reales, tres MockWebServer y el almacén cifrado en memoria. */
class LoginFlowTest {

    private var now = 1_700_000_000_000L
    private val servers = KiaMockServers()
    private val dataStore = InMemoryPreferencesDataStore()
    private val account = AccountSecrets(DataStoreSecureStore(dataStore, AesGcmCipher(SoftwareKeyProvider())))
    private val api = KiaAuthApi(KiaHttpClientFactory.create(), servers.endpoints, RequestGate.UNLIMITED, clock = { now })
    private val session = SessionManager(account, api, { now })

    @After
    fun tearDown() {
        servers.close()
    }

    @Test
    fun fullLoginThenRefresh() = runBlocking<Unit> {
        assertTrue(session.importSigningProfile(TestProfiles.json()) is AuthResult.Success)

        val login = session.login("usuario-de-prueba", "contraseña-de-prueba", rememberPassword = false)

        assertTrue(login.toString(), login is AuthResult.Success)
        assertEquals(
            listOf(
                "ccapi POST ${KiaMockServers.REGISTER}",
                "idp GET ${KiaMockServers.AUTHORIZE}",
                "idp GET ${KiaMockServers.HOP}",
                "idp GET ${KiaMockServers.CERTS}",
                "idp POST ${KiaMockServers.SIGNIN}",
                "cci POST ${KiaMockServers.TOKEN}",
                "cci POST ${KiaMockServers.TOKEN_EXCHANGE}",
            ),
            servers.requests.map { it.toString() },
        )
        assertEquals("00000000-0000-0000-0000-000000000010", account.deviceId())

        val blob = dataStore.current[byteArrayPreferencesKey(SecureEntry.SESSION_TOKENS.storageKey)]
        assertNotNull(blob)
        val syntheticTokens = listOf(
            "token-de-prueba-access",
            "token-de-prueba-refresh",
            "token-de-prueba-exchangeable",
            "token-de-prueba-non-ccs",
            "token-de-prueba-id",
            "token-de-prueba-ccs-1",
            "token-de-prueba",
        )
        for (token in syntheticTokens) {
            assertFalse(token, contains(blob!!, token.toByteArray(Charsets.UTF_8)))
        }

        val first = session.accessGrant()
        assertEquals("token-de-prueba-ccs-1", (first as AuthResult.Success).value.ccsAccessToken)
        assertEquals(7, servers.total())

        now += 2 * 60 * 60 * 1000L
        val renewed = session.accessGrant()

        assertTrue(renewed.toString(), renewed is AuthResult.Success)
        assertEquals("token-de-prueba-ccs-2", (renewed as AuthResult.Success).value.ccsAccessToken)
        assertEquals(
            listOf("cci POST ${KiaMockServers.TOKEN_REFRESH}", "cci POST ${KiaMockServers.TOKEN_EXCHANGE}"),
            servers.requests.drop(7).map { it.toString() },
        )
        val refresh = servers.last("cci", KiaMockServers.TOKEN_REFRESH)
        assertTrue(refresh.body.contains("token-de-prueba-access"))
        val exchange = servers.last("cci", KiaMockServers.TOKEN_EXCHANGE)
        assertEquals("Bearer token-de-prueba-access-2", exchange.request.headers["authorization"])
    }

    private fun contains(haystack: ByteArray, needle: ByteArray): Boolean =
        (0..haystack.size - needle.size).any { start -> needle.indices.all { haystack[start + it] == needle[it] } }
}
