package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DailyDrivingStats
import io.github.techtsantana.kiaconnect.core.api.DayTripCount
import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.Trip
import io.github.techtsantana.kiaconnect.core.api.TripSummary
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** CA16, CA17, CA18 y CA20 de #21: datos de las gráficas, con las fixtures sintéticas y valores inventados. */
class ChartFormatTest {

    private val month = YearMonth.of(2020, 1)
    private val empty = JsonObject(emptyMap())

    /** CA16. */
    @Test
    fun tripsPerDayFillsMonth() {
        val trips = success(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month.json"), month))
        val chart = required(ChartFormat.tripsPerDay(trips))

        assertEquals(31, chart.bars.size)
        assertEquals((1..31).map { it.toString() }, chart.bars.map { it.label })
        assertEquals(2.0, chart.bars[4].value)
        assertEquals(1.0, chart.bars[11].value)
        val others = chart.bars.filterIndexed { index, _ -> index != 4 && index != 11 }
        assertTrue(others.all { it.value == 0.0 })
        assertEquals(2.0, chart.axisMax, 0.0)
        assertEquals("viajes", chart.unit)

        val february = monthTrips(YearMonth.of(2021, 2), DayTripCount("3", 1))
        assertEquals(28, required(ChartFormat.tripsPerDay(february)).bars.size)
    }

    /** CA16: varias entradas del mismo día se suman; un día solo con entradas sin número queda sin lectura. */
    @Test
    fun tripsPerDayDuplicatesSum() {
        val trips = monthTrips(
            month,
            DayTripCount("5", 2),
            DayTripCount("20200105", 1),
            DayTripCount("05", null),
            DayTripCount("7", null),
            DayTripCount("20200207", 9),
            DayTripCount("abc", 9),
        )
        val chart = required(ChartFormat.tripsPerDay(trips))

        assertEquals(3.0, chart.bars[4].value)
        assertNull(chart.bars[6].value)
        assertEquals(0.0, chart.bars[0].value)
        assertEquals(5.0, chart.axisMax, 0.0)
    }

    /** CA17. */
    @Test
    fun tripsPerDayEmptyIsNull() {
        val trips = success(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month_empty.json"), month))
        assertNull(ChartFormat.tripsPerDay(trips))
        assertNull(ChartFormat.tripsPerDay(monthTrips(month, DayTripCount("abc", 3), DayTripCount(null, 2))))
    }

    @Test
    fun distancePerTripUsesTime() {
        val day = success(KiaResponseParser.parseDayTrips(Fixtures.read("tripinfo_day.json"), LocalDate.of(2020, 1, 5)))
        val chart = required(ChartFormat.distancePerTrip(day))

        assertEquals(listOf("08:30", "18:15"), chart.bars.map { it.label })
        assertEquals(listOf(20.0, 20.0), chart.bars.map { it.value })
        assertEquals("km $UNVERIFIED", chart.unit)
        assertEquals(20.0, chart.axisMax, 0.0)

        assertNull(ChartFormat.distancePerTrip(DayTrips(LocalDate.of(2020, 1, 5), null, emptyList(), empty)))
    }

    /** CA18. */
    @Test
    fun consumptionPerDaySortedAndCapped() {
        val start = LocalDate.of(2020, 1, 1)
        val days = (0 until 40).map { daily(start.plusDays(it.toLong()), total = it + 1.0, distance = 1.0) }
        val shuffled = days.reversed().filterIndexed { i, _ -> i % 2 == 0 } + days.reversed().filterIndexed { i, _ -> i % 2 == 1 }
        val history = DrivingHistory(DrivingPeriod.ALL_TIME, emptyList(), shuffled + daily(null, 99.0, 99.0), empty)

        val chart = required(ChartFormat.consumptionPerDay(history))
        assertEquals(ChartFormat.MAX_BARS, chart.bars.size)
        assertEquals("10/01", chart.bars.first().label)
        assertEquals("09/02", chart.bars.last().label)
        assertEquals((10..40).map { it.toDouble() }, chart.bars.map { it.value })
        assertEquals(50.0, chart.axisMax, 0.0)
        assertEquals(UNVERIFIED, chart.unit)

        val fixture = success(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_30d.json"), DrivingPeriod.LAST_30_DAYS),
        )
        val distance = required(ChartFormat.distancePerDay(fixture))
        assertEquals(listOf("01/01", "02/01"), distance.bars.map { it.label })
        assertEquals(listOf(100.0, 200.0), distance.bars.map { it.value })
        assertEquals("km $UNVERIFIED", distance.unit)
    }

    /** CA17: negativos, NaN e infinitos cuentan como sin lectura. */
    @Test
    fun invalidValuesAreNull() {
        val distances = listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 5.0)
        val day = DayTrips(LocalDate.of(2020, 1, 5), null, distances.map { trip("0830", it) }, empty)
        val chart = required(ChartFormat.distancePerTrip(day))
        assertEquals(listOf(null, null, null, null, 5.0), chart.bars.map { it.value })

        val trips = required(ChartFormat.tripsPerDay(monthTrips(month, DayTripCount("2", -1), DayTripCount("3", 1))))
        assertNull(trips.bars[1].value)

        val history = DrivingHistory(
            DrivingPeriod.LAST_30_DAYS,
            emptyList(),
            listOf(daily(LocalDate.of(2020, 1, 1), Double.NaN, -3.0), daily(LocalDate.of(2020, 1, 2), 2.0, Double.NaN)),
            empty,
        )
        assertEquals(listOf(null, 2.0), required(ChartFormat.consumptionPerDay(history)).bars.map { it.value })
        assertNull(ChartFormat.distancePerDay(history))
    }

    /** CA17: todo a cero (o sin lectura) no pinta una gráfica vacía que parezca un dato. */
    @Test
    fun allZeroIsNull() {
        assertNull(ChartFormat.tripsPerDay(monthTrips(month, DayTripCount("2", 0), DayTripCount("3", null))))
        val day = DayTrips(LocalDate.of(2020, 1, 5), null, listOf(trip("0830", 0.0), trip("0900", null)), empty)
        assertNull(ChartFormat.distancePerTrip(day))
        val history = DrivingHistory(
            DrivingPeriod.LAST_30_DAYS,
            emptyList(),
            listOf(daily(LocalDate.of(2020, 1, 1), 0.0, null), daily(LocalDate.of(2020, 1, 2), null, 0.0)),
            empty,
        )
        assertNull(ChartFormat.consumptionPerDay(history))
        assertNull(ChartFormat.distancePerDay(history))
        assertNull(ChartFormat.consumptionPerDay(DrivingHistory(DrivingPeriod.ALL_TIME, emptyList(), emptyList(), empty)))
    }

    @Test
    fun niceMaxSteps() {
        val cases = listOf(0.0 to 1.0, 0.7 to 1.0, 3.0 to 5.0, 12.0 to 20.0) +
            listOf(4500.0 to 5000.0, 1000.0 to 1000.0, 0.3 to 0.5, 2.0 to 2.0)
        for ((max, expected) in cases) assertEquals("niceMax($max)", expected, ChartFormat.niceMax(max), 1e-9)
        for (odd in listOf(Double.NaN, -4.0, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertEquals("niceMax($odd)", 1.0, ChartFormat.niceMax(odd), 0.0)
        }
    }

    /** CA20: cada gráfica trae un resumen en texto, el mismo para la pantalla y para TalkBack. */
    @Test
    fun summaryText() {
        val trips = success(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month.json"), month))
        assertEquals(
            "Viajes por día de enero de 2020: 3 en 2 días; máximo 2 el día 5.",
            required(ChartFormat.tripsPerDay(trips)).summary,
        )

        val day = success(KiaResponseParser.parseDayTrips(Fixtures.read("tripinfo_day.json"), LocalDate.of(2020, 1, 5)))
        assertEquals(
            "Distancia por viaje del 05/01/2020: 40 km $UNVERIFIED en 2 viajes; máximo 20 a las 08:30.",
            required(ChartFormat.distancePerTrip(day)).summary,
        )

        val history = success(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_30d.json"), DrivingPeriod.LAST_30_DAYS),
        )
        assertEquals(
            "Consumo por día (últimos 30 días): ${number(4500.0)} $UNVERIFIED en 2 días con consumo; " +
                "máximo ${number(3000.0)} el 02/01.",
            required(ChartFormat.consumptionPerDay(history)).summary,
        )
        val single = monthTrips(month, DayTripCount("12", 4))
        assertEquals(
            "Viajes por día de enero de 2020: 4 en 1 día; máximo 4 el día 12.",
            required(ChartFormat.tripsPerDay(single)).summary,
        )
    }

    /** CA20 de #37: «desde siempre» se dibuja por meses; con más de 31, el resumen dice que está recortado. */
    @Test
    fun perMonthCharts() {
        val history = success(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_alltime_months.json"), DrivingPeriod.ALL_TIME),
        )
        val consumption = required(ChartFormat.consumptionPerMonth(history))
        assertEquals("Consumo por mes", consumption.title)
        assertEquals(listOf("01/20", "02/20"), consumption.bars.map { it.label })
        assertEquals(
            "Consumo por mes (desde siempre): 45 $UNVERIFIED en 2 meses con consumo; máximo 30 en 01/20.",
            consumption.summary,
        )
        assertEquals(
            "Distancia por mes (desde siempre): 12 km $UNVERIFIED en 2 meses con distancia; máximo 8 en 01/20.",
            required(ChartFormat.distancePerMonth(history)).summary,
        )
        assertNull(ChartFormat.consumptionPerDay(history))
        assertNull(ChartFormat.distancePerDay(history))

        val start = YearMonth.of(2018, 1)
        fun months(count: Int) = DrivingHistory(
            DrivingPeriod.ALL_TIME,
            emptyList(),
            (0 until count).map { daily(null, it + 1.0, 1.0).copy(month = start.plusMonths(it.toLong())) }.reversed(),
            empty,
        )
        val cut = required(ChartFormat.consumptionPerMonth(months(32)))
        assertEquals(ChartFormat.MAX_BARS, cut.bars.size)
        assertEquals("02/18", cut.bars.first().label)
        assertEquals("08/20", cut.bars.last().label)
        assertTrue(cut.summary, cut.summary.startsWith("Consumo por mes (últimos 31 meses con datos): ${number(527.0)} "))
        assertTrue(required(ChartFormat.consumptionPerMonth(months(31))).summary.contains("(desde siempre)"))

        val byDay = success(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_30d.json"), DrivingPeriod.LAST_30_DAYS),
        )
        assertNull(ChartFormat.consumptionPerMonth(byDay))
        assertNull(ChartFormat.distancePerMonth(byDay))
    }

    /** Menor 3 del reviewer (PR B): un día a 0 tiene dato, pero no cuenta como día con consumo o con distancia. */
    @Test
    fun zeroDaysAreNotCountedAsConsumption() {
        val history = DrivingHistory(
            DrivingPeriod.LAST_30_DAYS,
            emptyList(),
            listOf(daily(LocalDate.of(2020, 1, 1), 0.0, 0.0), daily(LocalDate.of(2020, 1, 2), 5.0, 7.0)),
            empty,
        )
        assertEquals(
            "Consumo por día (últimos 30 días): 5 $UNVERIFIED en 1 día con consumo; máximo 5 el 02/01.",
            required(ChartFormat.consumptionPerDay(history)).summary,
        )
        assertEquals(
            "Distancia por día (últimos 30 días): 7 km $UNVERIFIED en 1 día con distancia; máximo 7 el 02/01.",
            required(ChartFormat.distancePerDay(history)).summary,
        )
    }

    /** Menor 4 del reviewer (PR B): sin hora reconocible, el resumen no nombra la hora. */
    @Test
    fun tripWithoutTimeOmitsTimeInSummary() {
        val untimed = Trip(null, TripSummary(null, null, 20.0, null, null))
        val day = DayTrips(LocalDate.of(2020, 1, 5), null, listOf(untimed, trip("0830", 5.0)), empty)
        val summary = required(ChartFormat.distancePerTrip(day)).summary
        assertEquals("Distancia por viaje del 05/01/2020: 25 km $UNVERIFIED en 2 viajes; máximo 20.", summary)
        assertFalse(summary.contains("a las"))
        assertFalse(summary.contains(StatusFormat.NO_READING))
    }

    /** S6 de #21 y S11 de #7: ni la hora del viaje ni los valores en los `toString`. */
    @Test
    fun toStringsHideValues() {
        assertEquals("Bar(<redactado>)", Bar("08:30", 20.0).toString())
        assertEquals("Bar(<redactado>)", Bar("12", null).toString())

        val day = success(KiaResponseParser.parseDayTrips(Fixtures.read("tripinfo_day.json"), LocalDate.of(2020, 1, 5)))
        val chart = required(ChartFormat.distancePerTrip(day))
        assertEquals("BarChartData(title=Distancia por viaje, bars=2)", chart.toString())
        for (leak in listOf("08:30", "18:15", "20", "40", "05/01", chart.summary)) {
            assertFalse("BarChartData.toString contiene $leak", chart.toString().contains(leak))
        }
    }

    private fun monthTrips(month: YearMonth, vararg days: DayTripCount) = MonthTrips(month, null, days.toList(), empty)

    private fun trip(time: String, distance: Double?) = Trip(time, TripSummary(null, null, distance, null, null))

    private fun daily(date: LocalDate?, total: Double?, distance: Double?) =
        DailyDrivingStats(date, total, null, null, null, null, null, distance)

    private fun <T> success(result: ApiResult<T>): T = (result as ApiResult.Success).value

    private fun <T : Any> required(value: T?): T = checkNotNull(value) { "Se esperaba una gráfica" }
}
