package io.github.techtsantana.kiaconnect.core.budget

import java.time.LocalDate

/** Reglas comunes a [RequestBudget], [ForceRefreshGuard] y `status()` (S5 de la pasada 🛡plan de #7). Puras, sin E/S. */
internal object LimitsRules {

    /**
     * Cambio de día del contador y de las forzadas, y fin de un bloqueo vencido:
     * - día nuevo (o nunca contado) → contador a 0 y día = hoy;
     * - reloj atrasado (hoy anterior al guardado) → día = hoy y el contador **se conserva**;
     * - `serverBlockedUntil` ya pasado → se borra.
     */
    fun rollover(state: LimitsState, nowMillis: Long): LimitsState {
        val today = BudgetCalendar.dayOf(nowMillis)
        val (budgetDay, used) = roll(state.budgetDay, state.used, today)
        val (forcedDay, forcedCount) = roll(state.forcedDay, state.forcedCount, today)
        val blockedUntil = state.serverBlockedUntilEpochMillis?.takeIf { nowMillis < it }
        return state.copy(
            budgetDay = budgetDay,
            used = used,
            forcedDay = forcedDay,
            forcedCount = forcedCount,
            serverBlockedUntilEpochMillis = blockedUntil,
        )
    }

    /** Estado cerrado hasta mañana: lo que se escribe ante un fichero `corrupt` (cerrado, con salida). */
    fun closed(nowMillis: Long): LimitsState {
        val today = BudgetCalendar.dayOf(nowMillis)
        return LimitsState(
            budgetDay = today,
            used = RequestBudget.DEFAULT_DAILY_LIMIT,
            dailyLimit = RequestBudget.DEFAULT_DAILY_LIMIT,
            serverBlockedUntilEpochMillis = BudgetCalendar.serverUnlockAt(nowMillis),
            forcedDay = today,
            forcedCount = ForceRefreshGuard.MAX_PER_DAY,
            lastForcedAtEpochMillis = nowMillis,
            loginFailures = 0,
            loginLockedUntilEpochMillis = null,
            corrupt = false,
        )
    }

    private fun roll(day: LocalDate?, count: Int, today: LocalDate): Pair<LocalDate, Int> = when {
        day == null || today.isAfter(day) -> today to 0
        today.isBefore(day) -> today to count
        else -> day to count
    }
}
