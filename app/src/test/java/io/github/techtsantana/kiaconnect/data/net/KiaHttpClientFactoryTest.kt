package io.github.techtsantana.kiaconnect.data.net

import okhttp3.CookieJar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA11. */
class KiaHttpClientFactoryTest {

    private val client = KiaHttpClientFactory.create()

    @Test
    fun noInterceptorsNoRetriesNoRedirects() {
        assertTrue(client.interceptors.isEmpty())
        assertTrue(client.networkInterceptors.isEmpty())
        assertFalse(client.retryOnConnectionFailure)
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
    }

    @Test
    fun timeouts() {
        assertEquals(5_000, client.connectTimeoutMillis)
        assertEquals(30_000, client.readTimeoutMillis)
        assertEquals(30_000, client.writeTimeoutMillis)
        assertEquals(40_000, client.callTimeoutMillis)
    }

    @Test
    fun noCacheNoCookies() {
        assertNull(client.cache)
        assertSame(CookieJar.NO_COOKIES, client.cookieJar)
    }

    @Test
    fun productionIsHttps() {
        val production = KiaEuEndpoints.PRODUCTION
        val bases = listOf(production.idpBase, production.cciBase, production.ccapiBase)

        for (base in bases) {
            assertEquals("https", base.scheme)
            assertTrue(base.isHttps)
            assertTrue(base.host.isNotEmpty())
            assertEquals("/", base.encodedPath)
        }
        assertEquals(3, bases.map { it.host }.toSet().size)
    }
}
