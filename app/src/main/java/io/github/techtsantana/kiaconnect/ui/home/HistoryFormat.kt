package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import io.github.techtsantana.kiaconnect.core.readings.HistoryView
import io.github.techtsantana.kiaconnect.core.readings.SavedReading
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** El último dato guardado (#38). [age] y [at], su antigüedad y su fecha. `toString` sin valores ni fechas. */
class SavedCard(val title: String, val age: String, val at: String, val rows: List<InfoRow>) {
    override fun toString(): String = "SavedCard(rows=${rows.size})"
}

/** Periodo de las gráficas: 31 días o 12 meses naturales, el último incluido. */
enum class HistoryWindow { DAYS, MONTHS }

/**
 * Textos y gráficas de «Evolución» (#38). Kotlin puro. Todo sale de lo guardado, así que siempre se dice que lo es y de
 * hace cuánto. Hay una barra por día (o por mes) natural, haya o no lectura: sin ella, null, nunca 0. Sin medias ni
 * tendencias: con lecturas en fechas irregulares engañarían.
 */
object HistoryFormat {

    const val NOT_CURRENT = "No es una lectura de ahora: es lo último que guardó este móvil."

    /** null si no hay ninguna lectura vigente. */
    fun last(view: HistoryView.Available, nowMillis: Long, zone: ZoneId): SavedCard? {
        val at = view.lastAt ?: return null
        val reading = view.readings.lastOrNull() ?: return null
        val age = if (DashboardFormat.isAhead(at, nowMillis)) {
            "Guardado ${DashboardFormat.SAVED_AHEAD}"
        } else {
            "Dato de ${DashboardFormat.savedAge(at, nowMillis)}"
        }
        return SavedCard(
            title = "Último dato guardado",
            age = age,
            at = dateTime(at.toEpochMilli(), zone),
            rows = listOf(
                InfoRow(FUEL, StatusFormat.percent(reading.fuelPercent)),
                InfoRow(RANGE, StatusFormat.distance(reading.range, reading.rangeUnit)),
                InfoRow("Odómetro", StatusFormat.distance(reading.odometerKm, DistanceUnit.KM)),
                InfoRow(BATTERY, StatusFormat.percent(reading.battery12vPercent)),
            ),
        )
    }

    /** «1 día guardado», «N días guardados»: el número, sin fechas ni valores. */
    fun savedDays(count: Int): String = if (count == 1) "1 día guardado" else "$count días guardados"

    /** Aviso de lo que se va a borrar por antiguo; null si no hay nada. */
    fun expiring(count: Int): String? = when {
        count <= 0 -> null
        count == 1 -> "1 lectura de hace más de un año se borrará al abrir la app otro día. $CHECK_DATE"
        else -> "$count lecturas de hace más de un año se borrarán al abrir la app otro día. $CHECK_DATE"
    }

    /** Las gráficas que tengan algún dato en el periodo, que acaba hoy o en la última lectura, si es posterior. */
    fun charts(readings: List<SavedReading>, window: HistoryWindow, today: LocalDate): List<BarChartData> {
        val period = Period(readings, window, today)
        return listOfNotNull(
            percentChart(period, FUEL) { it.fuelPercent },
            rangeChart(period),
            kilometersChart(period),
            percentChart(period, BATTERY) { it.battery12vPercent },
        )
    }

    /** Por qué falta la gráfica de kilómetros cuando hay cuentakilómetros pero no basta; null en otro caso. */
    fun kilometersNote(readings: List<SavedReading>, window: HistoryWindow, today: LocalDate): String? {
        val odometer = Odometer(Period(readings, window, today).readings)
        if (odometer.valid.size != 1) return null
        return listOfNotNull("$KILOMETERS: hace falta más de una lectura.", odometer.dropsText()).joinToString(" ")
    }

    private class Slot(val label: String, val readings: List<SavedReading>)

    private class Period(all: List<SavedReading>, val window: HistoryWindow, today: LocalDate) {
        val slots: List<Slot>
        val readings: List<SavedReading>

        init {
            val last = all.lastOrNull()?.day
            val end = if (last != null && last.isAfter(today)) last else today
            slots = when (window) {
                HistoryWindow.DAYS -> {
                    val byDay = all.groupBy { it.day }
                    (DAYS - 1 downTo 0L).map { end.minusDays(it) }.map { Slot(it.format(SHORT_DAY), byDay[it].orEmpty()) }
                }
                HistoryWindow.MONTHS -> {
                    val byMonth = all.groupBy { YearMonth.from(it.day) }
                    val month = YearMonth.from(end)
                    (MONTHS - 1 downTo 0L).map { month.minusMonths(it) }.map { Slot(it.format(SHORT_MONTH), byMonth[it].orEmpty()) }
                }
            }
            readings = slots.flatMap { it.readings }
        }

        val text: String = if (window == HistoryWindow.DAYS) "últimos $DAYS días" else "últimos $MONTHS meses"

        /** Una barra por hueco: en un mes, la última lectura que tenga el dato. */
        fun bars(value: (SavedReading) -> Double?): List<Bar> =
            slots.map { slot -> Bar(slot.label, slot.readings.mapNotNull(value).lastOrNull()) }

        /** «20 días con lectura y 11 sin ella». */
        fun coverage(bars: List<Bar>): String {
            val read = bars.count { it.value != null }
            val unit = when {
                window == HistoryWindow.DAYS -> if (read == 1) "día" else "días"
                else -> if (read == 1) "mes" else "meses"
            }
            return "$read $unit con lectura y ${bars.size - read} sin ella"
        }
    }

    private fun percentChart(period: Period, title: String, value: (SavedReading) -> Int?): BarChartData? =
        levelChart(period, title, "%", extra = "", { it.toInt().toString() + " %" }, { PERCENT_MAX }) { value(it)?.toDouble() }

    private fun rangeChart(period: Period): BarChartData? {
        val withRange = period.readings.filter { it.range != null }
        val unit = withRange.lastOrNull()?.rangeUnit ?: return null
        val suffix = if (unit == DistanceUnit.MILES) "mi" else "km"
        val mixed = if (withRange.any { it.rangeUnit != unit }) " Hay lecturas en km y en millas: se han pasado a $suffix." else ""
        return levelChart(period, RANGE, suffix, mixed, { "${number(it)} $suffix" }, ChartFormat::niceMax) { rangeIn(it, unit) }
    }

    private fun levelChart(
        period: Period,
        title: String,
        unit: String,
        extra: String,
        show: (Double) -> String,
        axisMax: (Double) -> Double,
        value: (SavedReading) -> Double?,
    ): BarChartData? {
        val bars = period.bars(value)
        val values = bars.mapNotNull { it.value }
        val last = period.readings.lastOrNull { value(it) != null } ?: return null
        val lastValue = value(last) ?: return null
        val max = values.maxOrNull() ?: return null
        val min = values.minOrNull() ?: return null
        val summary = "$title, ${period.text}: última lectura ${show(lastValue)} el día ${TripsFormat.dayLabel(last.day)}; " +
            "entre ${show(min)} y ${show(max)}; ${period.coverage(bars)}.$extra"
        return BarChartData(title, unit, bars, axisMax(max), summary)
    }

    /** Kilómetros recorridos desde la primera lectura del periodo, que vale 0. */
    private fun kilometersChart(period: Period): BarChartData? {
        val odometer = Odometer(period.readings)
        val first = odometer.valid.firstOrNull() ?: return null
        val last = odometer.valid.last()
        if (odometer.valid.size < 2) return null
        val bars = period.bars { odometer.since(it, first) }
        val total = odometer.since(last, first) ?: return null
        val summary = "$KILOMETERS, ${period.text}: ${number(total)} km entre el día ${TripsFormat.dayLabel(first.day)} y el día " +
            "${TripsFormat.dayLabel(last.day)}." + odometer.dropsText()?.let { " $it" }.orEmpty()
        return BarChartData(KILOMETERS, "km desde la primera lectura del periodo", bars, ChartFormat.niceMax(total), summary)
    }

    /** Separa las lecturas en las que el cuentakilómetros baja respecto a la última buena: no se cuentan, y se dice. */
    private class Odometer(readings: List<SavedReading>) {
        val valid = mutableListOf<SavedReading>()
        private var drops = 0

        init {
            for (reading in readings) {
                val km = reading.odometerKm ?: continue
                val previous = valid.lastOrNull()?.odometerKm
                if (previous != null && km < previous) drops++ else valid += reading
            }
        }

        fun since(reading: SavedReading, first: SavedReading): Double? {
            if (reading !in valid) return null
            val km = reading.odometerKm ?: return null
            return first.odometerKm?.let { km - it }
        }

        fun dropsText(): String? = when (drops) {
            0 -> null
            1 -> "El cuentakilómetros baja en 1 lectura: no se cuenta."
            else -> "El cuentakilómetros baja en $drops lecturas: no se cuentan."
        }
    }

    private fun rangeIn(reading: SavedReading, unit: DistanceUnit): Double? {
        val range = reading.range ?: return null
        return when {
            reading.rangeUnit == unit -> range
            unit == DistanceUnit.KM -> range * LevelBands.KM_PER_MILE
            else -> range / LevelBands.KM_PER_MILE
        }
    }

    private const val DAYS = 31L
    private const val MONTHS = 12L
    private const val PERCENT_MAX = 100.0
    private const val FUEL = "Combustible"
    private const val RANGE = "Autonomía"
    private const val KILOMETERS = "Kilómetros"
    private const val BATTERY = "Batería de 12 V"
    private const val CHECK_DATE = "Si la fecha del móvil está mal, corrígela."
    private val SHORT_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", SPANISH)
    private val SHORT_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/yy", SPANISH)
}
