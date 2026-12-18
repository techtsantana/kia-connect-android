package io.github.techtsantana.kiaconnect.data.net

import androidx.datastore.preferences.core.byteArrayPreferencesKey
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.LoginThrottle
import io.github.techtsantana.kiaconnect.core.auth.RequestGate
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.auth.TestProfiles
import io.github.techtsantana.kiaconnect.core.budget.BudgetCalendar
import io.github.techtsantana.kiaconnect.core.budget.InMemoryLimitsStore
import io.github.techtsantana.kiaconnect.core.budget.RequestBudget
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

/**
 * CA21 de #6 y CA16c de #7: de extremo a extremo con KiaAuthApi y SessionManager reales, tres MockWebServer y el almacén
 * cifrado en memoria.
 */
class LoginFlowTest {

    private var now = 1_700_000_000_000L
    private val servers = KiaMockServers()
    private val dataStore = InMemoryPreferencesDataStore()
    private val account = AccountSecrets(DataStoreSecureStore(dataStore, AesGcmCipher(SoftwareKeyProvider())))
    private val api = KiaAuthApi(KiaHttpClientFactory.create(), servers.endpoints, RequestGate.UNLIMITED, clock = { now })
    private val limits = InMemoryLimitsStore()
    private val session = SessionManager(account, api, { now }, LoginThrottle(limits, { now }))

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

    @Test
    fun registerRateLimitStopsLogin() = runBlocking<Unit> {
        val budget = RequestBudget(limits, { now })
        val budgeted = SessionManager(
            account,
            KiaAuthApi(KiaHttpClientFactory.create(), servers.endpoints, budget, clock = { now }),
            { now },
            LoginThrottle(limits, { now }),
        )
        assertTrue(budgeted.importSigningProfile(TestProfiles.json()) is AuthResult.Success)
        servers.on("ccapi", KiaMockServers.REGISTER) { KiaMockServers.json(200, Fixtures.read("error_rate_limit_bk02.json")) }

        val login = budgeted.login("usuario-de-prueba", "contraseña-de-prueba", rememberPassword = true)

        assertEquals(AuthResult.Failure(AuthError.RateLimited), login)
        assertEquals(listOf("ccapi POST ${KiaMockServers.REGISTER}"), servers.requests.map { it.toString() })
        assertEquals(BudgetCalendar.serverUnlockAt(now), budget.status()!!.serverBlockedUntilEpochMillis)
        assertEquals(1, limits.state.used)
        assertFalse(SecureEntry.DEVICE_ID in account.storedEntries()!!)

        // Y la siguiente petición ni siquiera sale.
        assertEquals(AuthResult.Failure(AuthError.BudgetExhausted), budgeted.login("usuario-de-prueba", "x", false))
        assertEquals(1, servers.total())
    }

    private fun contains(haystack: ByteArray, needle: ByteArray): Boolean =
        (0..haystack.size - needle.size).any { start -> needle.indices.all { haystack[start + it] == needle[it] } }
}
