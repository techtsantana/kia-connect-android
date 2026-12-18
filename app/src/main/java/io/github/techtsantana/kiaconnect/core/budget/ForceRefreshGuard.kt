package io.github.techtsantana.kiaconnect.core.budget

import io.github.techtsantana.kiaconnect.core.api.Battery12V
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

enum class ForceDenial { DAILY_LIMIT, TOO_SOON, BATTERY_LOW, BATTERY_UNKNOWN, BATTERY_STALE, BUDGET, STORAGE }

/**
 * Una petición ya contada (S5): la reserva [ForceRefreshGuard] en la misma transacción que el cupo de forzadas.
 * [consume] da true UNA sola vez. Solo la construye [ForceRefreshGuard] (WiringRulesTest).
 */
class PrepaidPermit internal constructor() {
    private val used = AtomicBoolean(false)

    fun consume(): Boolean = used.compareAndSet(false, true)

    override fun toString(): String = "PrepaidPermit"
}

sealed interface ForceDecision {
    class Allowed(val wake: PrepaidPermit, val latest: PrepaidPermit) : ForceDecision {
        override fun toString(): String = "Allowed"
    }

    data class Denied(val reason: ForceDenial, val retryAtEpochMillis: Long?) : ForceDecision
}

/** Lo único que `VehicleReader` guarda en memoria de cada vehículo (S3): nivel, dos avisos y la hora del dato. */
data class BatterySnapshot(val battery: Battery12V, val updatedAt: Instant?) {
    companion object {
        fun of(status: VehicleStatus): BatterySnapshot = BatterySnapshot(status.battery12v, status.updatedAt)
    }
}

/** Guarda de la batería de 12 V antes de despertar el coche (Q7-2 y S2 del plan de #7). */
object Battery12VPolicy {
    const val MIN_PERCENT = 70
    const val MAX_AGE_MILLIS = 24 * 60 * 60_000L

    /**
     * null = apta. Por orden: sin instantánea o sin `percent` → BATTERY_UNKNOWN; `percent` < 70, `autoCutPreWarning`
     * o `failWarning` true → BATTERY_LOW; `updatedAt` null o de más de 24 h → BATTERY_STALE. Un `updatedAt` en el
     * futuro cuenta como edad 0.
     */
    fun evaluate(snapshot: BatterySnapshot?, nowMillis: Long): ForceDenial? {
        val battery = snapshot?.battery ?: return ForceDenial.BATTERY_UNKNOWN
        val percent = battery.percent ?: return ForceDenial.BATTERY_UNKNOWN
        if (percent < MIN_PERCENT || battery.autoCutPreWarning == true || battery.failWarning == true) {
            return ForceDenial.BATTERY_LOW
        }
        val updatedAt = snapshot.updatedAt ?: return ForceDenial.BATTERY_STALE
        val age = maxOf(0L, nowMillis - updatedAt.toEpochMilli())
        return if (age > MAX_AGE_MILLIS) ForceDenial.BATTERY_STALE else null
    }
}

/**
 * Cupo de lecturas forzadas (#7): como mucho [MAX_PER_DAY] por día de Madrid y una cada [MIN_INTERVAL_MILLIS]. En
 * la misma transacción comprueba el presupuesto y, si todo cabe, **reserva** las 2 peticiones de la lectura forzada
 * (`used + 2`) y devuelve dos [PrepaidPermit] (S5). Lo reservado no se devuelve aunque luego falle algo.
 */
class ForceRefreshGuard(private val store: LimitsStore, private val clock: () -> Long) {

    suspend fun tryStart(): ForceDecision {
        val now = clock()
        return store.update<ForceDecision> { stored ->
            if (stored.corrupt) return@update stored to ForceDecision.Denied(ForceDenial.STORAGE, null)
            val state = LimitsRules.rollover(stored, now)
            val blockedUntil = state.serverBlockedUntilEpochMillis
            val last = state.lastForcedAtEpochMillis
            when {
                blockedUntil != null -> state to ForceDecision.Denied(ForceDenial.BUDGET, blockedUntil)
                state.used + REQUESTS_PER_FORCE > state.dailyLimit ->
                    state to ForceDecision.Denied(ForceDenial.BUDGET, BudgetCalendar.startOfNextDay(now))
                state.forcedCount >= MAX_PER_DAY ->
                    state to ForceDecision.Denied(ForceDenial.DAILY_LIMIT, BudgetCalendar.startOfNextDay(now))
                last != null && last > now ->
                    // Reloj atrasado: se toma «ahora» como la última forzada.
                    state.copy(lastForcedAtEpochMillis = now) to
                        ForceDecision.Denied(ForceDenial.TOO_SOON, now + MIN_INTERVAL_MILLIS)
                last != null && now < last + MIN_INTERVAL_MILLIS ->
                    state to ForceDecision.Denied(ForceDenial.TOO_SOON, last + MIN_INTERVAL_MILLIS)
                else -> state.copy(
                    used = state.used + REQUESTS_PER_FORCE,
                    forcedCount = state.forcedCount + 1,
                    lastForcedAtEpochMillis = now,
                ) to ForceDecision.Allowed(PrepaidPermit(), PrepaidPermit())
            }
        } ?: ForceDecision.Denied(ForceDenial.STORAGE, null)
    }

    companion object {
        const val MAX_PER_DAY = 2
        const val MIN_INTERVAL_MILLIS = 30 * 60_000L

        /** Despertar + releer `/latest`. */
        private const val REQUESTS_PER_FORCE = 2
    }
}
