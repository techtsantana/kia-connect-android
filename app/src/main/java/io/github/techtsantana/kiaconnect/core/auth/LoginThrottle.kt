package io.github.techtsantana.kiaconnect.core.auth

import io.github.techtsantana.kiaconnect.core.budget.LimitsStore

/**
 * Límite de intentos de login (§C.6): tras [maxFailures] `InvalidCredentials` seguidos, [lockMillis] sin
 * peticiones. Persistido en `request_limits` (#7): sobrevive a un reinicio de la app. La atomicidad la da
 * [LimitsStore.update]. Un fallo de E/S no bloquea (el presupuesto ya cierra toda petición en ese caso).
 */
class LoginThrottle(
    private val store: LimitsStore,
    private val clock: () -> Long,
    val maxFailures: Int = 3,
    val lockMillis: Long = 15 * 60_000L,
) {
    /** null si no está bloqueado, si el estado es `corrupt` o si falla la E/S. Al vencer, pone fallos y fin a cero. */
    suspend fun blockedUntil(): Long? {
        val now = clock()
        val until = store.update { state ->
            val lockedUntil: Long = state.loginLockedUntilEpochMillis ?: NOT_BLOCKED
            when {
                state.corrupt || lockedUntil == NOT_BLOCKED -> state to NOT_BLOCKED
                now >= lockedUntil -> state.copy(loginFailures = 0, loginLockedUntilEpochMillis = null) to NOT_BLOCKED
                else -> state to lockedUntil
            }
        }
        return until?.takeIf { it != NOT_BLOCKED }
    }

    /** fallos + 1; al llegar a [maxFailures], fin del bloqueo = ahora + [lockMillis]. E/S fallida: se ignora. */
    suspend fun recordInvalidCredentials() {
        val now = clock()
        store.update { state ->
            if (state.corrupt) {
                state to Unit
            } else {
                val failures = state.loginFailures + 1
                val lockedUntil = if (failures >= maxFailures) now + lockMillis else state.loginLockedUntilEpochMillis
                state.copy(loginFailures = failures, loginLockedUntilEpochMillis = lockedUntil) to Unit
            }
        }
    }

    /** fallos = 0 y sin bloqueo. */
    suspend fun reset() {
        store.update { state ->
            if (state.corrupt) state to Unit else state.copy(loginFailures = 0, loginLockedUntilEpochMillis = null) to Unit
        }
    }

    private companion object {
        const val NOT_BLOCKED = Long.MIN_VALUE
    }
}
