package io.github.techtsantana.kiaconnect.core.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * [AuthApi] programable para los tests de [SessionManager]. Cada método comprueba primero la cancelación (como
 * haría una llamada de red real) y anota su nombre en [calls]. Los tokens llevan un contador para distinguir
 * cada canje. Solo existe bajo `src/test`.
 */
internal class FakeAuthApi : AuthApi {

    val calls: MutableList<String> = Collections.synchronizedList(mutableListOf())

    @Volatile var registerResult: AuthResult<String> = AuthResult.Success(SERVER_DEVICE_ID)
    @Volatile var signInResult: AuthResult<AuthCode> = AuthResult.Success(AuthCode("codigo-de-prueba"))
    @Volatile var exchangeCodeResult: AuthResult<CciTokens> = AuthResult.Success(cciTokens("login"))
    @Volatile var refreshResult: AuthResult<CciTokens> = AuthResult.Success(cciTokens("refresh"))

    /** Si no es null, exchangeCcs devuelve esto en vez de un token nuevo. */
    @Volatile var ccsFailure: AuthError? = null

    @Volatile var lastSignInPassword: String? = null
    @Volatile var lastDeviceId: String? = null

    /** Si no es null, refreshCci espera a que se complete (para provocar carreras). */
    @Volatile var refreshGate: CompletableDeferred<Unit>? = null

    /** Con [refreshGate]: la espera no se puede cancelar (para retener a logout en su join). */
    @Volatile var refreshNonCancellable: Boolean = false
    val refreshStarted = CompletableDeferred<Unit>()

    /** Job de la corrutina que está en refreshCci (para ver cuándo la cancela logout). */
    @Volatile var refreshJob: Job? = null

    private val ccsCounter = AtomicInteger()

    fun count(name: String): Int = synchronized(calls) { calls.count { it == name } }

    override suspend fun registerDevice(profile: SigningProfile): AuthResult<String> {
        record("registerDevice")
        return registerResult
    }

    override suspend fun signIn(profile: SigningProfile, username: String, password: String): AuthResult<AuthCode> {
        record("signIn")
        lastSignInPassword = password
        return signInResult
    }

    override suspend fun exchangeCode(profile: SigningProfile, deviceId: String, code: AuthCode): AuthResult<CciTokens> {
        record("exchangeCode")
        lastDeviceId = deviceId
        return exchangeCodeResult
    }

    override suspend fun exchangeCcs(profile: SigningProfile, deviceId: String, tokens: CciTokens): AuthResult<CcsToken> {
        record("exchangeCcs")
        lastDeviceId = deviceId
        ccsFailure?.let { return AuthResult.Failure(it) }
        return AuthResult.Success(CcsToken("token-ccs-${ccsCounter.incrementAndGet()}", 3600))
    }

    override suspend fun refreshCci(profile: SigningProfile, deviceId: String, tokens: CciTokens): AuthResult<CciTokens> {
        record("refreshCci")
        refreshJob = currentCoroutineContext().job
        refreshStarted.complete(Unit)
        val gate = refreshGate
        if (gate != null) {
            if (refreshNonCancellable) withContext(NonCancellable) { gate.await() } else gate.await()
        }
        return refreshResult
    }

    private suspend fun record(name: String) {
        currentCoroutineContext().ensureActive()
        calls += name
    }

    companion object {
        const val SERVER_DEVICE_ID = "00000000-0000-0000-0000-000000000010"

        fun cciTokens(tag: String): CciTokens = CciTokens(
            accessToken = "token-cci-access-$tag",
            refreshToken = "token-cci-refresh-$tag",
            exchangeableAccessToken = "token-cci-exchangeable-$tag",
            exchangeableRefreshToken = "",
            nonCcsToken = "token-cci-non-ccs-$tag",
            nonCcsRefreshToken = "",
            idToken = "",
        )
    }
}
