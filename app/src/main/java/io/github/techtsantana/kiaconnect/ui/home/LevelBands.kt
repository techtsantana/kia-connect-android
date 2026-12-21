package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import io.github.techtsantana.kiaconnect.core.budget.Battery12VPolicy
import io.github.techtsantana.kiaconnect.ui.theme.LevelBand

/**
 * Escalones de combustible, autonomía y 12 V (#29), con su texto. Kotlin puro, sin `android.*`. Todos los límites son
 * «por debajo de», estrictos. Los umbrales son hipótesis razonadas, no datos del coche (H29-1 a H29-3 del plan):
 * - combustible: la luz de reserva de la mayoría de turismos se enciende con un 10-15 % del depósito; 25 y 50 % son
 *   cuartos de depósito. El aviso del propio coche (`lowWarning`) manda siempre (lo aplica `DashboardFormat`).
 * - autonomía: 50 km dan margen para llegar a una gasolinera fuera de ciudad; 100 y 200 km son escalones de uso diario.
 * - 12 V: 70 % es el umbral con el que la app ya no despierta el coche ([Battery12VPolicy.MIN_PERCENT], ADR-0005); por
 *   debajo del 50 % una batería de plomo suele tener problemas para arrancar. Kia no documenta cómo calcula el
 *   porcentaje: por eso es «orientativo», y el escalón nunca cambia el nivel de la 12 V (QT21-3) ni decide si se puede
 *   forzar una lectura.
 * Solo lee el estado del coche (UiRulesTest.overviewShowsOnlyStatus).
 */
object LevelBands {
    const val FUEL_CRITICAL_BELOW = 15
    const val FUEL_LOW_BELOW = 25
    const val FUEL_MEDIUM_BELOW = 50
    const val RANGE_CRITICAL_BELOW_KM = 50.0
    const val RANGE_LOW_BELOW_KM = 100.0
    const val RANGE_MEDIUM_BELOW_KM = 200.0
    const val BATTERY_CRITICAL_BELOW = 50
    const val BATTERY_LOW_BELOW = Battery12VPolicy.MIN_PERCENT
    const val BATTERY_MEDIUM_BELOW = 80
    const val KM_PER_MILE = 1.609344

    /** null → null; el porcentaje se acota a 0..100 antes. */
    fun fuel(percent: Int?): LevelBand? =
        percent?.coerceIn(0, 100)?.let { band(it.toDouble(), FUEL_CRITICAL_BELOW.toDouble(), FUEL_LOW_BELOW.toDouble(), FUEL_MEDIUM_BELOW.toDouble()) }

    /** null, NaN, infinito, negativo o sin unidad → null. Las millas se pasan a km. */
    fun range(distance: Double?, unit: DistanceUnit?): LevelBand? {
        if (distance == null || unit == null || !distance.isFinite() || distance < 0.0) return null
        val km = if (unit == DistanceUnit.MILES) distance * KM_PER_MILE else distance
        return band(km, RANGE_CRITICAL_BELOW_KM, RANGE_LOW_BELOW_KM, RANGE_MEDIUM_BELOW_KM)
    }

    /** null → null; el porcentaje se acota a 0..100 antes. */
    fun battery12v(percent: Int?): LevelBand? = percent?.coerceIn(0, 100)?.let {
        band(it.toDouble(), BATTERY_CRITICAL_BELOW.toDouble(), BATTERY_LOW_BELOW.toDouble(), BATTERY_MEDIUM_BELOW.toDouble())
    }

    /** El peor de los dos (el de menor ordinal); null si los dos son null. */
    fun worst(a: LevelBand?, b: LevelBand?): LevelBand? = when {
        a == null -> b
        b == null -> a
        else -> if (a.ordinal <= b.ordinal) a else b
    }

    fun fuelText(band: LevelBand): String = when (band) {
        LevelBand.HIGH -> "Depósito alto"
        LevelBand.MEDIUM -> "Depósito medio"
        LevelBand.LOW -> "Depósito bajo"
        LevelBand.CRITICAL -> "Reserva"
    }

    fun rangeText(band: LevelBand): String = when (band) {
        LevelBand.HIGH -> "Autonomía amplia"
        LevelBand.MEDIUM -> "Autonomía media"
        LevelBand.LOW -> "Autonomía baja"
        LevelBand.CRITICAL -> "Autonomía muy baja"
    }

    fun batteryText(band: LevelBand): String = when (band) {
        LevelBand.HIGH -> "Carga alta (orientativo)"
        LevelBand.MEDIUM -> "Carga media (orientativo)"
        LevelBand.LOW -> "Carga baja (orientativo)"
        LevelBand.CRITICAL -> "Carga muy baja (orientativo)"
    }

    private fun band(value: Double, criticalBelow: Double, lowBelow: Double, mediumBelow: Double): LevelBand = when {
        value < criticalBelow -> LevelBand.CRITICAL
        value < lowBelow -> LevelBand.LOW
        value < mediumBelow -> LevelBand.MEDIUM
        else -> LevelBand.HIGH
    }
}
