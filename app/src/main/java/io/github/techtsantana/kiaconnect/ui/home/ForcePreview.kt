package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.budget.Battery12VPolicy
import io.github.techtsantana.kiaconnect.core.budget.BatterySnapshot
import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import io.github.techtsantana.kiaconnect.core.budget.ForceDenial
import io.github.techtsantana.kiaconnect.core.budget.ForceRefreshGuard
import java.time.Instant

/**
 * Comprobación previa y pura del diálogo «Forzar lectura» (#9, pendiente de #7). Solo decide si se activa el botón:
 * quien decide de verdad es `VehicleReader`, y si deniega el diálogo muestra su mensaje.
 *
 * [supported] y [unsupported] son complementarios: el coche tiene CCS2 o no. [denial] null = se puede intentar.
 */
data class ForcePreview(
    val supported: Boolean,
    val batteryPercent: Int?,
    val batteryUpdatedAt: Instant?,
    val forcedToday: Int?,
    val nextAllowedAtMillis: Long?,
    val remaining: Int?,
    val denial: ForceDenial?,
    val unsupported: Boolean,
) {
    /** Solo el motivo: sin porcentaje ni horas (S7). */
    override fun toString(): String = "ForcePreview(denial=$denial, unsupported=$unsupported)"

    /** true si el botón «Forzar» se puede activar. */
    val canForce: Boolean get() = !unsupported && denial == null

    companion object {
        private const val REQUESTS_PER_FORCE = 2

        /**
         * Mismo orden que VehicleReader: no CCS2 → unsupported; `Battery12VPolicy.evaluate(BatterySnapshot.of(status),
         * now)`; sin BudgetStatus → STORAGE; bloqueo o `remaining` < 2 → BUDGET; `forcedToday` ≥ 2 → DAILY_LIMIT;
         * `nextAllowedAt` > now → TOO_SOON.
         */
        fun of(vehicle: Vehicle, status: VehicleStatus, budget: BudgetStatus?, nowMillis: Long): ForcePreview {
            val support = vehicle.ccs2ProtocolSupport
            val unsupported = support == null || support == 0
            val next = budget?.nextForcedAllowedAtEpochMillis
            val denial = when {
                unsupported -> null
                else -> Battery12VPolicy.evaluate(BatterySnapshot.of(status), nowMillis)
                    ?: when {
                        budget == null -> ForceDenial.STORAGE
                        budget.serverBlockedUntilEpochMillis != null || budget.remaining < REQUESTS_PER_FORCE ->
                            ForceDenial.BUDGET
                        budget.forcedToday >= ForceRefreshGuard.MAX_PER_DAY -> ForceDenial.DAILY_LIMIT
                        next != null && next > nowMillis -> ForceDenial.TOO_SOON
                        else -> null
                    }
            }
            return ForcePreview(
                supported = !unsupported,
                batteryPercent = status.battery12v.percent,
                batteryUpdatedAt = status.updatedAt,
                forcedToday = budget?.forcedToday,
                nextAllowedAtMillis = next,
                remaining = budget?.remaining,
                denial = denial,
                unsupported = unsupported,
            )
        }
    }
}
