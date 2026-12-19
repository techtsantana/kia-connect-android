package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** CA7 de #9: TripsFormat con las fixtures sintéticas de viajes y estadísticas. */
class TripsFormatTest {

    private val month = YearMonth.of(2020, 1)

    @Test
    fun parsesDayFormats() {
        assertEquals(LocalDate.of(2020, 1, 5), TripsFormat.dayOf("20200105", month))
        assertEquals(LocalDate.of(2020, 1, 5), TripsFormat.dayOf("5", month))
        assertEquals(LocalDate.of(2020, 1, 5), TripsFormat.dayOf("05", month))
        assertEquals(LocalDate.of(2020, 1, 31), TripsFormat.dayOf(" 31 ", month))
        for (odd in listOf("32", "0", "20200205", "20200132", "2020-01-05", "abc", "", "123", "-5", "٥")) {
            assertNull(odd, TripsFormat.dayOf(odd, month))
        }
        assertNull(TripsFormat.dayOf(null, month))
        assertNull(TripsFormat.dayOf("30", YearMonth.of(2021, 2)))
    }

    @Test
    fun marksUnverifiedUnits() {
        val monthTrips = success(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month.json"), month))
        val dayTrips = success(KiaResponseParser.parseDayTrips(Fixtures.read("tripinfo_day.json"), LocalDate.of(2020, 1, 5)))
        val history = success(
            KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_30d.json"), DrivingPeriod.LAST_30_DAYS),
        )

        val summary = TripsFormat.summary(monthTrips.summary)
        assertEquals(5, summary.size)
        assertTrue(summary.all { it.value.endsWith(UNVERIFIED) })
        assertEquals("120 min $UNVERIFIED", summary.first().value)
        assertTrue(TripsFormat.summary(null).isEmpty())

        val trip = TripsFormat.trip(dayTrips.trips.first())
        assertEquals("Viaje", trip.title)
        assertEquals("08:30", trip.rows.first().value)
        assertTrue(trip.rows.drop(1).all { it.value.endsWith(UNVERIFIED) })

        val blocks = TripsFormat.history(history)
        assertEquals(1 + 2, blocks.size)
        assertEquals("01/01/2020", blocks[1].rows.first().value)
        val measured = blocks.flatMap { block -> block.rows.drop(1) }
        assertTrue(measured.all { it.value.endsWith(UNVERIFIED) })
        assertTrue(blocks.none { it.title.contains("2020") })
    }

    private fun <T> success(result: ApiResult<T>): T = (result as ApiResult.Success).value
}
