package io.github.techtsantana.kiaconnect.core.budget

import io.github.techtsantana.kiaconnect.core.auth.RequestGate
import java.time.LocalDate

/** Lo que muestra Ajustes (#8/#9). */
data class BudgetStatus(
    val day: LocalDate,
    val used: Int,
    val dailyLimit: Int,
    val serverBlockedUntilEpochMillis: Long?,
    val forcedToday: Int,
    /** null = permitida ya (por cupo e intervalo; la batería aparte). */
    val nextForcedAllowedAtEpochMillis: Long?,
) {
    val remaining: Int get() = if (serverBlockedUntilEpochMillis != null) 0 else maxOf(0, dailyLimit - used)
}

/**
 * Presupuesto diario de peticiones a Kia (#7, §C.6): cuenta **cada** petición HTTP antes de enviarla, en una sola
 * transacción del [LimitsStore]. Una instancia por proceso hace de [RequestGate] para `KiaAuthApi` y `KiaReadApi`.
 *
 * Reglas de [tryAcquire], en este orden: estado `corrupt` → se escribe el estado cerrado hasta mañana y `false`;
 * cambio de día ([LimitsRules.rollover]); bloqueo de Kia vigente → `false`; `used ≥ dailyLimit` → `false`; si no,
 * `used + 1` y `true`. Un fallo de E/S → `false` (cerrado ante el fallo).
 */
class RequestBudget(private val store: LimitsStore, private val clock: () -> Long) : RequestGate {

    override suspend fun tryAcquire(): Boolean {
        val now = clock()
        return store.update { state ->
            if (state.corrupt) {
                LimitsRules.closed(now) to false
            } else {
                val current = LimitsRules.rollover(state, now)
                when {
                    current.serverBlockedUntilEpochMillis != null -> current to false
                    current.used >= current.dailyLimit -> current to false
                    else -> current.copy(used = current.used + 1) to true
                }
            }
        } ?: false
    }

    /** serverBlockedUntil = max(actual, BudgetCalendar.serverUnlockAt(now)). E/S fallida: se ignora (el gate ya cierra). */
    override suspend fun reportRateLimited() {
        val now = clock()
        val unlock = BudgetCalendar.serverUnlockAt(now)
        store.update { state ->
            if (state.corrupt) {
                LimitsRules.closed(now) to Unit
            } else {
                val current = LimitsRules.rollover(state, now)
                val blockedUntil = maxOf(current.serverBlockedUntilEpochMillis ?: unlock, unlock)
                current.copy(serverBlockedUntilEpochMillis = blockedUntil) to Unit
            }
        }
    }

    /** Bloqueo de Kia vigente, sin escribir ni sumar. Fallo de E/S o estado corrupt → true (cerrado ante el fallo). */
    override suspend fun isBlocked(): Boolean {
        val stored = store.read() ?: return true
        if (stored.corrupt) return true
        return LimitsRules.rollover(stored, clock()).serverBlockedUntilEpochMillis != null
    }

    /** Lectura sin escribir, con el cambio de día aplicado en memoria. null si falla la E/S o el estado es corrupt. */
    suspend fun status(): BudgetStatus? {
        val now = clock()
        val stored = store.read() ?: return null
        if (stored.corrupt) return null
        val state = LimitsRules.rollover(stored, now)
        val last = state.lastForcedAtEpochMillis
        val nextForced = when {
            state.forcedCount >= ForceRefreshGuard.MAX_PER_DAY -> BudgetCalendar.startOfNextDay(now)
            last != null && last > now -> now + ForceRefreshGuard.MIN_INTERVAL_MILLIS
            last != null && now < last + ForceRefreshGuard.MIN_INTERVAL_MILLIS -> last + ForceRefreshGuard.MIN_INTERVAL_MILLIS
            else -> null
        }
        return BudgetStatus(
            day = state.budgetDay ?: BudgetCalendar.dayOf(now),
            used = state.used,
            dailyLimit = state.dailyLimit,
            serverBlockedUntilEpochMillis = state.serverBlockedUntilEpochMillis,
            forcedToday = state.forcedCount,
            nextForcedAllowedAtEpochMillis = nextForced,
        )
    }

    /** true si [limit] ∈ MIN..MAX y se guardó. No toca `used` ni el bloqueo. */
    suspend fun setDailyLimit(limit: Int): Boolean {
        if (limit !in MIN_DAILY_LIMIT..MAX_DAILY_LIMIT) return false
        return store.update { state ->
            if (state.corrupt) state to false else state.copy(dailyLimit = limit) to true
        } ?: false
    }

    companion object {
        const val DEFAULT_DAILY_LIMIT = 100
        const val MIN_DAILY_LIMIT = 50
        const val MAX_DAILY_LIMIT = 150
    }
}
