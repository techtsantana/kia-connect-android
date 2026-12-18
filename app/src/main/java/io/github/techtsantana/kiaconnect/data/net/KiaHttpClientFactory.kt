package io.github.techtsantana.kiaconnect.data.net

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** El cliente HTTP de la app. Una sola instancia por proceso (la crea AppContainer). */
object KiaHttpClientFactory {
    private const val CONNECT_SECONDS = 5L
    private const val READ_WRITE_SECONDS = 30L
    private const val CALL_SECONDS = 40L

    /** Sin interceptores; retryOnConnectionFailure(false); followRedirects(false); followSslRedirects(false);
     *  connect 5 s, read/write 30 s, call 40 s; sin cache (cache == null) y cookieJar == CookieJar.NO_COOKIES (S8a). */
    fun create(): OkHttpClient = OkHttpClient.Builder()
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_WRITE_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(READ_WRITE_SECONDS, TimeUnit.SECONDS)
        .callTimeout(CALL_SECONDS, TimeUnit.SECONDS)
        .build()
}
