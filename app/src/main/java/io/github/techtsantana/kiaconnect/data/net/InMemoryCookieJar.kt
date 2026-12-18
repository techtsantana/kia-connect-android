package io.github.techtsantana.kiaconnect.data.net

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * Cookies en memoria para un único intento de login (pasos IDP); `Cookie.matches(url)`. Nunca se persiste ni
 * se imprime: `toString()` no enseña nada.
 */
internal class InMemoryCookieJar(private val clock: () -> Long = System::currentTimeMillis) : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (cookie in cookies) {
            this.cookies.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
            this.cookies += cookie
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = clock()
        cookies.removeAll { it.expiresAt <= now }
        return cookies.filter { it.matches(url) }
    }

    override fun toString(): String = "InMemoryCookieJar(<redactado>)"
}
