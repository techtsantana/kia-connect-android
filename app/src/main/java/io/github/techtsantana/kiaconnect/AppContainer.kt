package io.github.techtsantana.kiaconnect

import android.content.Context
import io.github.techtsantana.kiaconnect.core.auth.AuthApi
import io.github.techtsantana.kiaconnect.core.auth.RequestGate
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.secure.AccountSecrets
import io.github.techtsantana.kiaconnect.core.secure.SecureStore
import io.github.techtsantana.kiaconnect.data.net.KiaAuthApi
import io.github.techtsantana.kiaconnect.data.net.KiaEuEndpoints
import io.github.techtsantana.kiaconnect.data.net.KiaHttpClientFactory
import io.github.techtsantana.kiaconnect.data.secure.SecureStoreFactory
import okhttp3.OkHttpClient

/**
 * Las piezas de la app, una vez por proceso. ÚNICO sitio de `src/main` que llama a `SecureStoreFactory.create`
 * (lo vigila SingleSecureStoreTest). Solo expone [session]: toda escritura de la cuenta pasa por el Mutex de
 * [SessionManager] (S7).
 */
class AppContainer(context: Context) {
    private val secureStore: SecureStore = SecureStoreFactory.create(context)
    private val account = AccountSecrets(secureStore)
    private val httpClient: OkHttpClient = KiaHttpClientFactory.create()
    private val authApi: AuthApi = KiaAuthApi(httpClient, KiaEuEndpoints.PRODUCTION, RequestGate.UNLIMITED)

    /** Lo único público (S7): toda escritura de la cuenta pasa por el Mutex de SessionManager. */
    val session = SessionManager(account, authApi)
}
