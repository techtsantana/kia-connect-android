package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriodStats
import kotlin.math.floor

/**
 * Una parte del consumo. [percent] null: no se calcula; [fraction] null: sin barra. `toString` sin valores (S11 de #7).
 */
class SharePart(val label: String, val value: String, val percent: String?, val fraction: Float?) {
    override fun toString(): String = "SharePart(label=$label)"
}

/** El reparto del consumo del periodo, ya en texto. `toString`: solo el número de partes. */
class ConsumptionShare(
    val parts: List<SharePart>,
    val message: String?,
    val regenerated: String?,
    val mismatch: String?,
) {
    /** Alguna parte sale a 0: la pantalla avisa de que un 0 puede querer decir que no se mide. */
    val hasZeroPart: Boolean get() = parts.any { it.value == ConsumptionFormat.ZERO_VALUE }

    override fun toString(): String = "ConsumptionShare(parts=${parts.size})"
}

/**
 * «En qué se va la energía» (#37). Kotlin puro. Sale solo de la entrada total de Kia (`drivingPeriod` 0), nunca de sumar
 * entradas ni días, y solo da porcentajes si las cuatro partes llegan y no pasan del total. Las cifras no llevan unidad
 * verificada. Que las partes sumen el total solo se conoce de coches eléctricos.
 */
object ConsumptionFormat {

    /** Cuánto se pueden apartar las partes, o los días, del total de Kia. */
    const val TOLERANCE = 0.02

    internal val ZERO_VALUE = amount(0.0)

    fun share(history: DrivingHistory): ConsumptionShare {
        val entry = history.periods.filter { it.drivingPeriod == TripsFormat.PERIOD_TOTAL }.singleOrNull()
        val total = valid(entry?.totalConsumed)
        if (entry == null || total == null) return result(entry, null, "Kia no da el consumo de energía de este periodo.")
        val mismatch = mismatch(history, total)
        if (total == 0.0) {
            return result(entry, mismatch, "Kia da un consumo de energía de 0 en este periodo: no hay nada que repartir.")
        }
        val named = listOf(
            "Motor" to valid(entry.engineConsumption),
            "Clima" to valid(entry.climateConsumption),
            "Electrónica" to valid(entry.electronicsConsumption),
            "Cuidado de la batería" to valid(entry.batteryCareConsumption),
        )
        val known = named.mapNotNull { (label, value) -> value?.let { label to it } }
        val sum = known.sumOf { it.second }
        val problem = when {
            known.size < named.size -> "Kia no da todas las partes: no se calcula el reparto."
            sum == 0.0 -> "Kia da el total, pero todas las partes a 0: no se calcula el reparto."
            !sum.isFinite() -> "Las cifras de Kia no se pueden sumar: no se calcula el reparto."
            sum / total > 1 + TOLERANCE -> "Las partes suman más que el total que da Kia: no se calcula el reparto."
            else -> null
        }
        if (problem != null) {
            val plain = named.map { (label, value) -> SharePart(label, amount(value), null, null) }
            return result(entry, mismatch, problem, plain)
        }
        val parts = if (sum / total < 1 - TOLERANCE) {
            divide(known + ("Sin repartir por Kia" to total - sum), total)
        } else {
            divide(known, sum)
        }
        return result(entry, mismatch, null, parts)
    }

    /**
     * Por qué no hay consumo medio de combustible en «Estadísticas», según cómo esté la lectura de «Estado»; null si ya está
     * leído. Tras un fallo no promete nada: abrir «Estado» enseña el motivo, pero no repite la lectura.
     */
    fun fuelPending(status: Load<StatusView>): String? = when (status) {
        Load.Idle -> "El consumo medio de combustible sale aquí después de leer «Estado» (1 petición)."
        Load.Loading -> "Leyendo «Estado». Si el coche da el consumo medio, saldrá aquí."
        Load.NoData -> "Kia no da el estado de este coche: no hay consumo medio que enseñar."
        is Load.Failed -> "No se ha podido leer «Estado»: no hay consumo medio que enseñar. Abre «Estado» para ver el motivo."
        is Load.Loaded -> null
    }

    private fun result(
        entry: DrivingPeriodStats?,
        mismatch: String?,
        message: String?,
        parts: List<SharePart> = emptyList(),
    ): ConsumptionShare {
        val regenerated = valid(entry?.regenerated)?.takeIf { it > 0.0 }?.let {
            "Energía regenerada: ${amount(it)}. Va aparte: ni se suma ni se resta del reparto."
        }
        return ConsumptionShare(parts, message, regenerated, mismatch)
    }

    /**
     * Porcentajes enteros que suman 100: la parte entera de cada uno y los puntos que faltan, de uno en uno, a los de
     * mayor resto (en empate, por orden de lista). [base] es la suma de [values], finita y mayor que 0.
     */
    private fun divide(values: List<Pair<String, Double>>, base: Double): List<SharePart> {
        val exact = values.map { it.second / base * 100 }
        val points = exact.map { floor(it).toInt() }.toIntArray()
        val missing = (100 - points.sum()).coerceAtLeast(0)
        // sortedByDescending es estable: conserva el orden de lista en los empates.
        exact.indices.filter { values[it].second > 0.0 }
            .sortedByDescending { exact[it] - points[it] }
            .take(missing)
            .forEach { points[it] += 1 }
        return values.mapIndexed { index, (label, value) ->
            val percent = when {
                value <= 0.0 -> "Kia da 0"
                points[index] == 0 -> "menos del 1 %"
                else -> "${points[index]} %"
            }
            val fraction = if (value > 0.0) (value / base).toFloat().coerceIn(0f, 1f) else null
            SharePart(label, amount(value), percent, fraction)
        }
    }

    /** Los días (o meses) del detalle no cuadran con el total de Kia: se dice, y manda el total. */
    private fun mismatch(history: DrivingHistory, total: Double): String? {
        if (total <= 0.0 || history.daily.isEmpty()) return null
        val values = history.daily.map { valid(it.totalConsumed) ?: return null }
        val sum = values.sum()
        // Con el mismo criterio que las partes: justo en el 2 % cuadra.
        if (!sum.isFinite() || sum / total in 1 - TOLERANCE..1 + TOLERANCE) return null
        return "Los días o meses de abajo suman ${number(sum)} y Kia da un total de ${number(total)}. Aquí se usa el total de Kia."
    }

    private fun valid(value: Double?): Double? = value?.takeIf { it.isFinite() && it >= 0.0 }

    private fun amount(value: Double?): String = value?.let { "${number(it)} $UNVERIFIED" } ?: StatusFormat.NO_READING
}
