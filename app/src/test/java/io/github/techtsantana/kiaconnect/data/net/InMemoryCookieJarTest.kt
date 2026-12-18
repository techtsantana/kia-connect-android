package io.github.techtsantana.kiaconnect.data.net

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryCookieJarTest {

    // Cookie.parse calcula Max-Age con la hora real: el reloj del jar parte de ella.
    private var now = System.currentTimeMillis()
    private val jar = InMemoryCookieJar { now }
    private val url = "https://test.invalid/auth/login".toHttpUrl()

    @Test
    fun savesAndLoadsMatchingCookies() {
        jar.saveFromResponse(url, listOf(cookie("TESTsesion=valor-1; Path=/"), cookie("TESTotra=valor-2; Path=/auth")))

        assertEquals(setOf("TESTsesion", "TESTotra"), jar.loadForRequest(url).map { it.name }.toSet())
        assertEquals(listOf("TESTsesion"), jar.loadForRequest("https://test.invalid/otra".toHttpUrl()).map { it.name })
        assertTrue(jar.loadForRequest("https://otro.invalid/auth/login".toHttpUrl()).isEmpty())
    }

    @Test
    fun sameCookieIsReplaced() {
        jar.saveFromResponse(url, listOf(cookie("TESTsesion=valor-1; Path=/")))
        jar.saveFromResponse(url, listOf(cookie("TESTsesion=valor-2; Path=/")))

        assertEquals(listOf("valor-2"), jar.loadForRequest(url).map { it.value })
    }

    @Test
    fun expiredCookiesAreDropped() {
        jar.saveFromResponse(url, listOf(cookie("TESTsesion=valor-1; Path=/; Max-Age=60")))
        assertEquals(1, jar.loadForRequest(url).size)

        now += 61_000L

        assertTrue(jar.loadForRequest(url).isEmpty())
    }

    @Test
    fun toStringIsRedacted() {
        jar.saveFromResponse(url, listOf(cookie("TESTsesion=MARCADOR; Path=/")))

        assertFalse(jar.toString().contains("MARCADOR"))
        assertFalse(jar.toString().contains("TESTsesion"))
    }

    private fun cookie(header: String): Cookie = Cookie.parse(url, header) ?: throw AssertionError("cookie de prueba inválida")
}
