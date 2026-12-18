package io.github.techtsantana.kiaconnect

import android.content.Context
import io.github.techtsantana.kiaconnect.core.auth.AuthApi
import io.github.techtsantana.kiaconnect.core.auth.LoginThrottle
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.budget.ForceRefreshGuard
import io.github.techtsantana.kiaconnect.core.budget.LimitsStore
import io.github.techtsantana.kiaconnect.core.budget.RequestBudget
import io.github.techtsantana.kiaconnect.core.read.VehicleReader
import io.github.techtsantana.kiaconnect.core.secure.AccountSecrets
import io.github.techtsantana.kiaconnect.core.secure.SecureStore
import io.github.techtsantana.kiaconnect.data.budget.LimitsStoreFactory
import io.github.techtsantana.kiaconnect.data.net.KiaAuthApi
import io.github.techtsantana.kiaconnect.data.net.KiaEuEndpoints
import io.github.techtsantana.kiaconnect.data.net.KiaHttpClientFactory
import io.github.techtsantana.kiaconnect.data.net.KiaReadApi
import io.github.techtsantana.kiaconnect.data.secure.SecureStoreFactory
import okhttp3.OkHttpClient

/**
 * Las piezas de la app, una vez por proceso. ÚNICO sitio de `src/main` que llama a `SecureStoreFactory.create`
 * (SingleSecureStoreTest) y a `LimitsStoreFactory.create` (WiringRulesTest). Una sola instancia de [RequestBudget]
 * hace de `RequestGate` para el login y para las lecturas (#7): toda petición a Kia cuenta.
 */
class AppContainer(context: Context) {
    private val clock: () -> Long = System::currentTimeMillis
    private val secureStore: SecureStore = SecureStoreFactory.create(context)
    private val account = AccountSecrets(secureStore)
    private val limitsStore: LimitsStore = LimitsStoreFactory.create(context)
    private val httpClient: OkHttpClient = KiaHttpClientFactory.create()

    /** Para Ajustes (#8/#9): `status()` y `setDailyLimit()`. */
    val budget = RequestBudget(limitsStore, clock)

    private val authApi: AuthApi = KiaAuthApi(httpClient, KiaEuEndpoints.PRODUCTION, budget, clock)

    /** Toda escritura de la cuenta pasa por el Mutex de SessionManager (S7 de #6). */
    val session = SessionManager(account, authApi, clock, LoginThrottle(limitsStore, clock))

    val reader = VehicleReader(
        session,
        KiaReadApi(httpClient, KiaEuEndpoints.PRODUCTION, budget, clock),
        budget,
        ForceRefreshGuard(limitsStore, clock),
        clock,
    )

    /** «Cerrar sesión» de la UI (#8): primero el lector (olvida lo que hay en memoria), después la sesión. */
    suspend fun logout(): Boolean {
        reader.cancelAllAndForget()
        return session.logout()
    }
}
