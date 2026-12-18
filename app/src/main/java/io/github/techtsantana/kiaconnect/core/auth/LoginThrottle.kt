package io.github.techtsantana.kiaconnect.core.auth

/**
 * Límite de intentos de login (§C.6): tras [maxFailures] `InvalidCredentials` seguidos, [lockMillis] sin
 * peticiones. Vive en memoria; la persistencia llega con el presupuesto de #7.
 */
class LoginThrottle(
    private val clock: () -> Long,
    val maxFailures: Int = 3,
    val lockMillis: Long = 15 * 60_000L,
) {
    private var failures = 0
    private var lockedUntil: Long? = null

    /** null si no está bloqueado. Al vencer el bloqueo, el contador vuelve a cero. */
    @Synchronized
    fun blockedUntil(): Long? {
        val until = lockedUntil ?: return null
        if (clock() >= until) {
            lockedUntil = null
            failures = 0
            return null
        }
        return until
    }

    @Synchronized
    fun recordInvalidCredentials() {
        failures++
        if (failures >= maxFailures) lockedUntil = clock() + lockMillis
    }

    @Synchronized
    fun reset() {
        failures = 0
        lockedUntil = null
    }
}
