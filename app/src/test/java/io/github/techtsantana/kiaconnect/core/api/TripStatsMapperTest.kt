package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** CA19 del plan de #7: viajes y estadísticas con las fixtures sintéticas y con tipos raros. */
class TripStatsMapperTest {

    private val month = YearMonth.of(2020, 1)
    private val day = LocalDate.of(2020, 1, 5)

    @Test
    fun month() {
        val trips = successOf(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month.json"), month, 200))

        assertEquals(month, trips.month)
        assertEquals(TripSummary(120.0, 10.0, 85.0, 42.5, 120.0), trips.summary)
        assertEquals(listOf(DayTripCount("20200105", 2), DayTripCount("20200112", 1)), trips.days)
        assertTrue(trips.raw.containsKey("tripDayList"))
        assertTrue(trips.toString().contains("raw=<omitido>"))
    }

    @Test
    fun monthEmpty() {
        val trips = successOf(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month_empty.json"), month))

        assertNull(trips.summary)
        assertEquals(emptyList<DayTripCount>(), trips.days)
        // resMsg sin ninguno de los campos: también éxito vacío (no MISSING_PAYLOAD).
        val bare = successOf(KiaResponseParser.parseMonthTrips("""{"retCode":"S","resMsg":{}}""", month))
        assertNull(bare.summary)
    }

    @Test
    fun day() {
        val trips = successOf(KiaResponseParser.parseDayTrips(Fixtures.read("tripinfo_day.json"), day))

        assertEquals(day, trips.day)
        assertEquals(TripSummary(60.0, 5.0, 40.0, 40.0, 100.0), trips.summary)
        assertEquals(
            listOf(
                Trip("083000", TripSummary(30.0, 2.0, 20.0, 40.0, 90.0)),
                Trip("181500", TripSummary(30.0, 3.0, 20.0, 40.0, 100.0)),
            ),
            trips.trips,
        )
        val empty = successOf(KiaResponseParser.parseDayTrips("""{"retCode":"S","resMsg":{"dayTripList":[]}}""", day))
        assertNull(empty.summary)
        assertEquals(emptyList<Trip>(), empty.trips)
        assertNull(successOf(KiaResponseParser.parseDayTrips("""{"retCode":"S","resMsg":{}}""", day)).summary)
    }

    @Test
    fun drivingHistory() {
        val allTime = successOf(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_alltime.json"), DrivingPeriod.ALL_TIME),
        )
        assertEquals(DrivingPeriod.ALL_TIME, allTime.period)
        assertEquals(listOf(DrivingPeriodStats(1, 123456.0, 20000.0, 1000.0, 100000.0, 10000.0, 5000.0, 456.0)), allTime.periods)
        assertEquals(emptyList<DailyDrivingStats>(), allTime.daily)

        val last30 = successOf(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_30d.json"), DrivingPeriod.LAST_30_DAYS),
        )
        // calculativeodo en minúsculas también vale (como upstream).
        assertEquals(listOf(DrivingPeriodStats(0, 4500.0, 700.0, 300.0)), last30.periods)
        assertEquals(2, last30.daily.size)
        assertEquals(
            DailyDrivingStats(LocalDate.of(2020, 1, 1), 1500.0, 1200.0, 150.0, 100.0, 50.0, 250.0, 100.0),
            last30.daily[0],
        )
        assertEquals(LocalDate.of(2020, 1, 2), last30.daily[1].date)
        assertEquals(0, DrivingPeriod.LAST_30_DAYS.periodTarget)
        assertEquals(1, DrivingPeriod.ALL_TIME.periodTarget)
    }

    /** CA19 de #37: «desde siempre» llega por meses (`yyyyMM`); lo que no es un mes de 2000 a 2099, null. */
    @Test
    fun monthlyDetail() {
        val allTime = successOf(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_alltime_months.json"), DrivingPeriod.ALL_TIME),
        )
        assertEquals(listOf(YearMonth.of(2020, 1), YearMonth.of(2020, 2)), allTime.daily.map { it.month })
        assertTrue(allTime.daily.all { it.date == null })
        assertEquals(DrivingPeriodStats(0, 45.0, 5.0, 12.0, 36.0, 6.0, 3.0, 0.0), allTime.periods.first())

        val cases = listOf(""""202001"""" to YearMonth.of(2020, 1), "202112" to YearMonth.of(2021, 12)) +
            listOf(""""209912"""" to YearMonth.of(2099, 12), """"202013"""" to null, """"202000"""" to null) +
            listOf(""""250205"""" to null, """"199912"""" to null, """"20201340"""" to null, """"2020-1"""" to null) +
            listOf(""""٢٠٢٠٠١"""" to null, """"-20201"""" to null, "null" to null, "{}" to null)
        for ((value, expected) in cases) {
            val body = """{"retCode":"S","resMsg":{"drivingInfoDetail":[{"drivingDate":$value}]}}"""
            val entry = successOf(KiaResponseParser.parseDrivingHistory(body, DrivingPeriod.ALL_TIME)).daily.single()
            assertEquals(value, expected, entry.month)
            assertNull(value, entry.date)
        }
        val byDay = successOf(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_30d_periods.json"), DrivingPeriod.LAST_30_DAYS),
        )
        assertTrue(byDay.daily.all { it.month == null && it.date != null })
    }

    /** S11: ningún toString imprime horas, distancias, velocidades ni consumos; los contenedores, solo tamaños. */
    @Test
    fun toStringHidesDrivingData() {
        val monthTrips = successOf(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month.json"), month))
        val dayTrips = successOf(KiaResponseParser.parseDayTrips(Fixtures.read("tripinfo_day.json"), day))
        val history = successOf(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_30d.json"), DrivingPeriod.LAST_30_DAYS),
        )

        assertEquals("MonthTrips(month=2020-01, days=2, raw=<omitido>)", monthTrips.toString())
        assertEquals("DayTrips(day=2020-01-05, trips=2, raw=<omitido>)", dayTrips.toString())
        assertEquals("DrivingHistory(period=LAST_30_DAYS, periods=1, daily=2, raw=<omitido>)", history.toString())
        val parts: List<Any> = listOfNotNull(monthTrips.summary, dayTrips.summary) + monthTrips.days + dayTrips.trips +
            history.periods + history.daily
        assertEquals(9, parts.size)
        for (part in parts) {
            val text = part.toString()
            assertEquals("${part::class.simpleName}(<redactado>)", text)
        }
        // Ningún número ni hora de las fixtures en los textos.
        val texts = listOf(monthTrips, dayTrips, history).joinToString(" ") { it.toString() } +
            parts.joinToString(" ") { it.toString() }
        for (value in listOf("120.0", "42.5", "083000", "181500", "4500.0", "1500.0", "20200105")) {
            assertTrue(value, !texts.contains(value))
        }
    }

    @Test
    fun weirdTypesNeverThrow() {
        val weirdLeaves: List<JsonElement> = listOf(
            JsonArray(listOf(JsonPrimitive(1))),
            JsonObject(mapOf("x" to JsonPrimitive(true))),
            JsonPrimitive("abc"),
            JsonNull,
            Json.parseToJsonElement("1e999"),
            JsonPrimitive("99999999999999"),
            JsonPrimitive("20201399250000"),
            JsonPrimitive(-1),
        )
        val fixtures = listOf(
            "tripinfo_month.json", "tripinfo_day.json", "drvhistory_alltime.json", "drvhistory_30d.json",
            "location_park.json", "location_park_gpsdetail.json",
        )
        for (name in fixtures) {
            val resMsg = JsonPaths.path(Json.parseToJsonElement(Fixtures.read(name)), "resMsg") as JsonObject
            for (leaf in weirdLeaves) {
                assertAllParsers(wrap(replaceLeaves(resMsg, leaf)))
            }
            // Cada valor de primer nivel cambiado por un objeto, y cada array por un número.
            assertAllParsers(wrap(JsonObject(resMsg.mapValues { JsonObject(mapOf("v" to it.value)) })))
            assertAllParsers(wrap(JsonObject(resMsg.mapValues { (_, v) -> if (v is JsonArray) JsonPrimitive(1) else v })))
        }
        // Fechas imposibles → null.
        val bad = """{"retCode":"S","resMsg":{"coord":{"lat":0,"lon":0},"time":"20201399250000",""" +
            """"drivingInfoDetail":[{"drivingDate":"20201340"},{"drivingDate":"2020-01-01"}]}}"""
        assertNull(successOf(KiaResponseParser.parseParkLocation(bad)).time)
        val history = successOf(KiaResponseParser.parseDrivingHistory(bad, DrivingPeriod.LAST_30_DAYS))
        assertEquals(listOf<LocalDate?>(null, null), history.daily.map { it.date })
    }

    private fun assertAllParsers(body: String) {
        for (result in listOf(
            KiaResponseParser.parseMonthTrips(body, month),
            KiaResponseParser.parseDayTrips(body, day),
            KiaResponseParser.parseDrivingHistory(body, DrivingPeriod.ALL_TIME),
            KiaResponseParser.parseParkLocation(body),
            KiaResponseParser.parseAck(body),
        )) {
            // Los mapeos son tolerantes: siempre éxito; nunca UNEXPECTED_SHAPE ni excepción.
            assertTrue("resultado inesperado: ${result::class.simpleName}", result is ApiResult.Success)
        }
    }

    private fun wrap(resMsg: JsonElement): String = """{"retCode":"S","resCode":"0000","resMsg":$resMsg}"""

    private fun replaceLeaves(element: JsonElement, leaf: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(element.mapValues { (_, value) -> replaceLeaves(value, leaf) })
        is JsonArray -> JsonArray(element.map { replaceLeaves(it, leaf) })
        is JsonPrimitive -> leaf
    }

    private fun <T> successOf(result: ApiResult<T>): T {
        assertTrue("se esperaba Success", result is ApiResult.Success)
        return (result as ApiResult.Success).value
    }
}
