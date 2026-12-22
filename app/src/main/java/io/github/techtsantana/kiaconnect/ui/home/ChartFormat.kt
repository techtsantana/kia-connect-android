package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DailyDrivingStats
import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import java.time.format.DateTimeFormatter
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Una barra: etiqueta del eje X y valor (null = sin lectura). `toString` sin etiqueta ni valor (S6 de #21): la etiqueta
 * de una distancia por viaje es la hora del viaje, y los valores son hábitos de conducción (S11 de #7).
 */
data class Bar(val label: String, val value: Double?) {
    override fun toString(): String = "Bar(<redactado>)"
}

/** Datos de una gráfica de barras. [axisMax] > 0. `toString`: título y número de barras (sin [summary], que lleva totales). */
data class BarChartData(
    val title: String,
    val unit: String,
    val bars: List<Bar>,
    val axisMax: Double,
    val summary: String,
) {
    override fun toString(): String = "BarChartData(title=$title, bars=${bars.size})"
}

/**
 * Datos de las gráficas de Viajes y Estadísticas (#21). Kotlin puro: solo lee lo que ya se ha pedido en la visita, sin
 * peticiones propias. Las unidades no están verificadas contra Kia (H2 de #7) y se marcan como en [TripsFormat]. Un valor
 * negativo, NaN o infinito cuenta como sin lectura; si ninguna barra tiene un valor mayor que 0, no hay gráfica (null).
 */
object ChartFormat {

    const val MAX_BARS = 31

    /**
     * Viajes por día del mes. Una barra por día de 1 a `lengthOfMonth()`. El valor es la suma de `tripCount` de las
     * entradas cuyo [TripsFormat.dayOf] cae en ese día. Un día sin entrada vale 0. Un día solo con entradas sin número
     * válido vale null. Sin ninguna entrada reconocible → null.
     */
    fun tripsPerDay(trips: MonthTrips): BarChartData? {
        val month = trips.month
        val sums = HashMap<Int, Double>()
        val seen = HashSet<Int>()
        for (entry in trips.days) {
            val day = TripsFormat.dayOf(entry.day, month) ?: continue
            seen += day.dayOfMonth
            val count = entry.tripCount?.toDouble()?.let(::valid) ?: continue
            sums[day.dayOfMonth] = (sums[day.dayOfMonth] ?: 0.0) + count
        }
        if (seen.isEmpty()) return null
        val bars = (1..month.lengthOfMonth()).map { day ->
            val value = sums[day] ?: if (day in seen) null else 0.0
            Bar(day.toString(), value)
        }
        val heading = "$TRIPS_PER_DAY de ${month.format(MONTH_FORMAT)}"
        return chart(TRIPS_PER_DAY, TRIPS_UNIT, bars) { total, withValue, max ->
            val days = if (withValue == 1) "1 día" else "$withValue días"
            "$heading: ${number(total)} en $days; máximo ${number(max.value ?: 0.0)} el día ${max.label}."
        }
    }

    /** Distancia por viaje del día, en el orden recibido; etiqueta = hora «HH:mm». Sin viajes → null. */
    fun distancePerTrip(day: DayTrips): BarChartData? {
        if (day.trips.isEmpty()) return null
        val bars = day.trips.map { Bar(TripsFormat.time(it.time), valid(it.summary.distance)) }
        val heading = "$DISTANCE_PER_TRIP del ${TripsFormat.dayLabel(day.day)}"
        return chart(DISTANCE_PER_TRIP, DISTANCE_UNIT, bars) { total, withValue, max ->
            val trips = if (withValue == 1) "1 viaje" else "$withValue viajes"
            // Un viaje sin hora reconocible no se nombra por la hora («a las sin lectura»).
            val at = if (max.label == StatusFormat.NO_READING) "" else " a las ${max.label}"
            "$heading: ${number(total)} $DISTANCE_UNIT en $trips; máximo ${number(max.value ?: 0.0)}$at."
        }
    }

    /** Consumo total por día (`daily` con fecha), por fecha ascendente y como mucho los [MAX_BARS] más recientes. */
    fun consumptionPerDay(history: DrivingHistory): BarChartData? =
        perDay(history, CONSUMPTION_PER_DAY, UNVERIFIED, "con consumo") { it.totalConsumed }

    /** Distancia por día, con las mismas reglas que [consumptionPerDay]. */
    fun distancePerDay(history: DrivingHistory): BarChartData? =
        perDay(history, DISTANCE_PER_DAY, DISTANCE_UNIT, "con distancia") { it.distance }

    /**
     * Consumo por mes (#37): las entradas de «desde siempre», que llegan por meses, en orden ascendente y como mucho las
     * [MAX_BARS] más recientes. Si se recorta, el resumen lo dice: su total ya no es el de siempre.
     */
    fun consumptionPerMonth(history: DrivingHistory): BarChartData? =
        perMonth(history, CONSUMPTION_PER_MONTH, UNVERIFIED, "con consumo") { it.totalConsumed }

    /** Distancia por mes, con las mismas reglas que [consumptionPerMonth]. */
    fun distancePerMonth(history: DrivingHistory): BarChartData? =
        perMonth(history, DISTANCE_PER_MONTH, DISTANCE_UNIT, "con distancia") { it.distance }

    /** El menor de {1, 2, 5} × 10^k que es ≥ [max]; con max ≤ 0, NaN o infinito → 1.0. */
    fun niceMax(max: Double): Double {
        if (!max.isFinite() || max <= 0.0) return 1.0
        val base = 10.0.pow(floor(log10(max)))
        for (step in NICE_STEPS) {
            val candidate = step * base
            if (candidate >= max * (1 - EPSILON)) return candidate
        }
        return 10 * base
    }

    private fun perDay(
        history: DrivingHistory,
        title: String,
        unit: String,
        // Cuenta los días con valor > 0: un día a 0 tiene dato, pero no consumo ni distancia.
        counted: String,
        value: (DailyDrivingStats) -> Double?,
    ): BarChartData? {
        val days = history.daily.filter { it.date != null }.sortedBy { it.date }.takeLast(MAX_BARS)
        if (days.isEmpty()) return null
        val bars = days.map { stats -> Bar(stats.date?.format(SHORT_DAY) ?: "", valid(value(stats))) }
        val heading = "$title (${periodText(history.period)})"
        return chart(title, unit, bars) { total, withValue, max ->
            val count = if (withValue == 1) "1 día" else "$withValue días"
            "$heading: ${number(total)} $unit en $count $counted; máximo ${number(max.value ?: 0.0)} el ${max.label}."
        }
    }

    private fun perMonth(
        history: DrivingHistory,
        title: String,
        unit: String,
        counted: String,
        value: (DailyDrivingStats) -> Double?,
    ): BarChartData? {
        val all = history.daily.filter { it.month != null }.sortedBy { it.month }
        if (all.isEmpty()) return null
        val bars = all.takeLast(MAX_BARS).map { stats -> Bar(stats.month?.format(SHORT_MONTH) ?: "", valid(value(stats))) }
        val scope = if (all.size > MAX_BARS) "últimos $MAX_BARS meses con datos" else periodText(history.period)
        return chart(title, unit, bars) { total, withValue, max ->
            val count = if (withValue == 1) "1 mes" else "$withValue meses"
            "$title ($scope): ${number(total)} $unit en $count $counted; máximo ${number(max.value ?: 0.0)} en ${max.label}."
        }
    }

    /**
     * Monta la gráfica, o null si ninguna barra pasa de 0. [summary] recibe el total, cuántas barras tienen
     * dato y la barra máxima (la primera si hay empate).
     */
    private fun chart(
        title: String,
        unit: String,
        bars: List<Bar>,
        summary: (total: Double, withValue: Int, max: Bar) -> String,
    ): BarChartData? {
        val measured = bars.filter { it.value != null }
        val max = measured.maxByOrNull { it.value ?: 0.0 } ?: return null
        val maxValue = max.value ?: return null
        if (maxValue <= 0.0) return null
        val total = measured.sumOf { it.value ?: 0.0 }
        val withValue = measured.count { (it.value ?: 0.0) > 0.0 }
        return BarChartData(title, unit, bars, niceMax(maxValue), summary(total, withValue, max))
    }

    private fun valid(value: Double?): Double? = value?.takeIf { it.isFinite() && it >= 0.0 }

    private fun periodText(period: DrivingPeriod): String = when (period) {
        DrivingPeriod.LAST_30_DAYS -> "últimos 30 días"
        DrivingPeriod.ALL_TIME -> "desde siempre"
    }

    private const val TRIPS_PER_DAY = "Viajes por día"
    private const val DISTANCE_PER_TRIP = "Distancia por viaje"
    private const val CONSUMPTION_PER_DAY = "Consumo por día"
    private const val DISTANCE_PER_DAY = "Distancia por día"
    private const val CONSUMPTION_PER_MONTH = "Consumo por mes"
    private const val DISTANCE_PER_MONTH = "Distancia por mes"
    private const val TRIPS_UNIT = "viajes"
    private const val DISTANCE_UNIT = "km $UNVERIFIED"
    private const val EPSILON = 1e-9
    private val NICE_STEPS = doubleArrayOf(1.0, 2.0, 5.0)
    private val MONTH_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", SPANISH)
    private val SHORT_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", SPANISH)
    private val SHORT_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/yy", SPANISH)
}
