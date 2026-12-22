package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DayTripCount
import io.github.techtsantana.kiaconnect.core.api.DayTrips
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
import java.time.LocalDateTime
import java.time.YearMonth

/** CA1-CA10 y CA22 de #37: medias, viaje más largo y comparación, con fixtures sintéticas y valores inventados. */
class TripsSummaryFormatTest {

    private val empty = JsonObject(emptyMap())
    private val january = YearMonth.of(2020, 1)
    private val december = YearMonth.of(2026, 12)
    private val november = YearMonth.of(2026, 11)

    /** Ya acabado enero de 2020. */
    private val later = at(2020, 3, 1)

    /** CA1. */
    @Test
    fun averagesOfMonth() {
        val block = required(TripsSummaryFormat.averages(fixtureMonth(), later))

        assertEquals("Medias del mes", block.title)
        assertEquals("3", value(block, "Viajes"))
        assertEquals("2", value(block, "Días con viajes"))
        assertEquals("28,3 km", value(block, "Distancia por viaje"))
        assertEquals("42,5 km", value(block, "Distancia por día con viajes"))
        assertEquals("equivale al 8 % del tiempo de conducción", value(block, "Ralentí"))
        assertTrue(required(block.note).contains("sin verificar"))

        val partial = required(TripsSummaryFormat.averages(fixtureMonth(), at(2020, 1, 31)))
        assertEquals("Medias de lo que va de mes", partial.title)
        assertNull(TripsSummaryFormat.averages(MonthTrips(january, null, emptyList(), empty), later))
    }

    /** CA2. */
    @Test
    fun averagesNeverUseZeros() {
        for (odd in listOf(0.0, null, -5.0) + listOf(Double.NaN, Double.POSITIVE_INFINITY)) {
            val noDistance = averages(summary(drive = 120.0, idle = 10.0, distance = odd))
            assertEquals("$odd", TripsSummaryFormat.NOT_COMPUTABLE, value(noDistance, "Distancia por viaje"))
            assertEquals("$odd", TripsSummaryFormat.NOT_COMPUTABLE, value(noDistance, "Distancia por día con viajes"))
            assertEquals("$odd", "equivale al 8 % del tiempo de conducción", value(noDistance, "Ralentí"))
            assertEquals("$odd", "3", value(noDistance, "Viajes"))

            val noDrive = averages(summary(drive = odd, idle = 10.0, distance = 85.0))
            assertEquals("$odd", TripsSummaryFormat.NOT_COMPUTABLE, value(noDrive, "Ralentí"))
            assertEquals("$odd", "28,3 km", value(noDrive, "Distancia por viaje"))
            val noIdle = averages(summary(drive = 120.0, idle = odd, distance = 85.0))
            assertEquals("$odd", TripsSummaryFormat.NOT_COMPUTABLE, value(noIdle, "Ralentí"))
        }
        val noTrips = averages(summary(120.0, 10.0, 85.0), DayTripCount("5", 0))
        assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, value(noTrips, "Distancia por viaje"))
        assertEquals("0", value(noTrips, "Días con viajes"))

        // Más ralentí que conducción no es una proporción que se pueda dar; muy poco, «menos del 1 %».
        assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, value(averages(summary(10.0, 11.0, 1.0)), "Ralentí"))
        assertEquals("equivale a menos del 1 % del tiempo de conducción", value(averages(summary(1000.0, 1.0, 1.0)), "Ralentí"))

        val huge = averages(summary(Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE))
        assertEquals("equivale al 100 % del tiempo de conducción", value(huge, "Ralentí"))
        assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, value(averages(summary(Double.MIN_VALUE, Double.MAX_VALUE, 1.0)), "Ralentí"))
    }

    /** CA3. */
    @Test
    fun partialDaysAreNotAveraged() {
        val totals = summary(120.0, 10.0, 85.0)
        val noNumber = averages(totals, DayTripCount("5", 2), DayTripCount("12", null))
        assertEquals(StatusFormat.NO_READING, value(noNumber, "Viajes"))
        assertEquals(StatusFormat.NO_READING, value(noNumber, "Días con viajes"))
        assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, value(noNumber, "Distancia por viaje"))
        assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, value(noNumber, "Distancia por día con viajes"))

        val noDay = averages(totals, DayTripCount("5", 2), DayTripCount("abc", 1))
        assertEquals("3", value(noDay, "Viajes"))
        assertEquals("28,3 km", value(noDay, "Distancia por viaje"))
        assertEquals(StatusFormat.NO_READING, value(noDay, "Días con viajes"))
        assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, value(noDay, "Distancia por día con viajes"))

        val negative = averages(totals, DayTripCount("5", -1))
        assertEquals(StatusFormat.NO_READING, value(negative, "Viajes"))

        // Totales del mes sin lista de días: no se sabe cuántos días hay, no son 0.
        val noList = required(TripsSummaryFormat.averages(MonthTrips(january, totals, emptyList(), empty), later))
        assertEquals(StatusFormat.NO_READING, value(noList, "Viajes"))
        assertEquals(StatusFormat.NO_READING, value(noList, "Días con viajes"))
    }

    /** CA4. */
    @Test
    fun longestTripSaysItsScope() {
        val month = monthOf(january, summary(120.0, 10.0, 85.0), DayTripCount("5", 2), DayTripCount("12", 1))
        val fifth = day(5, trip("083000", 20.0), trip("181500", 20.0))
        val twelfth = day(12, trip("0930", 45.0))
        fun longest(vararg days: DayTrips, readAt: Long = later) =
            required(TripsSummaryFormat.longestTrip(month, days.toList(), readAt))

        val one = longest(fifth)
        assertEquals("20 km $UNVERIFIED", value(one, "Distancia"))
        // En empate, el primero recibido.
        assertEquals("05/01/2020 a las 08:30", value(one, "Cuándo"))
        assertEquals("Solo de los días que has abierto: 1 de 2. Cada día que abras cuesta 1 petición.", one.note)

        val all = longest(twelfth, fifth)
        assertEquals("45 km $UNVERIFIED", value(all, "Distancia"))
        assertEquals("12/01/2020 a las 09:30", value(all, "Cuándo"))
        assertEquals("De todos los viajes del mes.", all.note)
        val inProgress = longest(fifth, twelfth, readAt = at(2020, 1, 20))
        assertEquals("De todos los viajes de lo que va de mes, según lo leído.", inProgress.note)

        // No cuadra el número de viajes, falta una distancia, o hay un día con viajes que el mes no cuenta.
        val missing = longest(day(5, trip("0830", 20.0)), twelfth)
        val differs = "En 1 día abierto, los viajes leídos no cuadran con los del mes: puede faltar alguno."
        assertEquals("Solo de los días que has abierto: 1 de 2. $differs", missing.note)
        val unknownDistance = longest(day(5, trip("0830", 20.0), trip("0900", null)), twelfth)
        assertEquals("Solo de los días que has abierto: 2 de 2. Falta la distancia de algún viaje.", unknownDistance.note)
        val extra = longest(fifth, twelfth, day(20, trip("1000", 1.0)))
        assertEquals("Solo de los días que has abierto: 2 de 2. $differs", extra.note)

        val none = longest()
        assertTrue(none.rows.isEmpty())
        assertTrue(required(none.note).startsWith("Kia no lo da en el resumen del mes."))
        // Un día de otro mes no cuenta.
        val otherMonth = DayTrips(LocalDate.of(2019, 12, 5), null, listOf(trip("0830", 99.0)), empty)
        assertTrue(longest(otherMonth).rows.isEmpty())

        val unread = longest(day(5, trip("0830", null), trip("0900", 0.0)))
        assertEquals(StatusFormat.NO_READING, value(unread, "Distancia"))
        assertTrue(required(unread.note).contains("1 de 2"))
        for (time in listOf(null, "abc", "9975", "")) {
            assertEquals("12/01/2020", value(longest(day(12, trip(time, 45.0))), "Cuándo"))
        }

        val unknownDays = MonthTrips(january, null, listOf(DayTripCount("abc", 1)), empty)
        val block = required(TripsSummaryFormat.longestTrip(unknownDays, listOf(fifth), later))
        assertTrue(required(block.note).startsWith("Solo de los días que has abierto: 1. "))
        assertNull(TripsSummaryFormat.longestTrip(MonthTrips(january, null, emptyList(), empty), listOf(fifth), later))
    }

    /** S1 de la pasada impl: un día abierto que se queda viejo al actualizar el mes no cuenta, y se dice. */
    @Test
    fun staleOpenedDayIsNotCounted() {
        val fifth = day(5, trip("0830", 20.0))
        val twelfth = day(12, trip("0930", 45.0))
        val differs = "los viajes leídos no cuadran con los del mes: puede faltar alguno."
        fun note(opened: List<DayTrips>, vararg days: DayTripCount) = TripsSummaryFormat.longestTrip(
            monthOf(january, summary(120.0, 10.0, 85.0), *days), opened, at(2020, 1, 12),
        )?.note

        val both = listOf(fifth, twelfth)
        assertEquals(
            "De todos los viajes de lo que va de mes, según lo leído.",
            note(both, DayTripCount("5", 1), DayTripCount("12", 1)),
        )
        // Tras conducir otra vez el día 12 y actualizar el mes, el día abierto sigue con un viaje.
        assertEquals(
            "Solo de los días que has abierto: 1 de 2. En 1 día abierto, $differs",
            note(both, DayTripCount("5", 1), DayTripCount("12", 2)),
        )
        // Un día abierto que el mes da sin viajes no tapa a otro sin abrir.
        assertEquals(
            "Solo de los días que has abierto: 1 de 2. En 1 día abierto, $differs Cada día que abras cuesta 1 petición.",
            note(both, DayTripCount("5", 1), DayTripCount("12", 0), DayTripCount("20", 1)),
        )
        assertEquals(
            "Solo de los días que has abierto: 0 de 2. En 2 días abiertos, $differs",
            note(both, DayTripCount("5", 3), DayTripCount("12", 2)),
        )
    }

    /** CA5: con el mes a medias manda la media por día; los totales dirían un 29 % menos. */
    @Test
    fun partialMonthComparesPerDay() {
        val current = monthOf(december, summary(1200.0, 100.0, 850.0, 42.5), DayTripCount("5", 30))
        val previous = monthOf(november, summary(1200.0, 100.0, 1200.0, 42.5), DayTripCount("5", 30))
        val comparison = required(TripsSummaryFormat.compare(current, at(2026, 12, 22), previous, at(2026, 12, 22)))

        assertEquals("Comparación con noviembre de 2026", comparison.title)
        assertEquals("Diciembre de 2026", comparison.currentLabel)
        assertEquals("Noviembre de 2026", comparison.previousLabel)
        val distance = row(comparison, "Distancia")
        assertEquals("850 km (38,6 km por día)", distance.current)
        assertEquals("${number(1200.0)} km (40 km por día)", distance.previous)
        assertEquals("3 % menos por día", distance.change)
        assertEquals("30 (1,4 por día)", row(comparison, "Viajes").current)
        assertEquals("36 % más por día", row(comparison, "Viajes").change)
        assertEquals("${number(1200.0)} min (54,5 min por día)", row(comparison, "Tiempo de conducción").current)
        assertEquals("42,5 km/h", row(comparison, "Velocidad media").current)
        assertEquals("casi igual", row(comparison, "Velocidad media").change)
        assertTrue(comparison.note, comparison.note.startsWith("Diciembre de 2026 va por el día 22 de 31, "))
        assertTrue(comparison.note, comparison.note.endsWith("Las unidades (km, min y km/h) están sin verificar."))

        // También entre meses completos: el mismo total en un mes más largo es menos por día.
        val october = monthOf(YearMonth.of(2026, 10), summary(1200.0, 100.0, 1200.0), DayTripCount("5", 30))
        val complete = required(TripsSummaryFormat.compare(previous, at(2026, 12, 22), october, at(2026, 12, 22)))
        assertEquals("3 % más por día", row(complete, "Distancia").change)
        assertTrue(complete.note, complete.note.startsWith("No todos los meses duran lo mismo"))
    }

    /** CA6. */
    @Test
    fun comparisonCrossesYear() {
        val current = monthOf(YearMonth.of(2027, 1), summary(60.0, 5.0, 100.0), DayTripCount("5", 3))
        val previous = monthOf(YearMonth.of(2027, 1).minusMonths(1), summary(60.0, 5.0, 100.0), DayTripCount("5", 3))
        val comparison = required(TripsSummaryFormat.compare(current, at(2027, 2, 3), previous, at(2027, 2, 3)))
        assertEquals("Comparación con diciembre de 2026", comparison.title)
        assertEquals("Enero de 2027", comparison.currentLabel)
        assertEquals("Diciembre de 2026", comparison.previousLabel)
        assertEquals("casi igual por día", row(comparison, "Distancia").change)
    }

    /** CA7. */
    @Test
    fun fewDaysGiveNoChange() {
        val current = monthOf(december, summary(120.0, 10.0, 85.0, 40.0), DayTripCount("2", 3))
        val previous = monthOf(november, summary(120.0, 10.0, 85.0, 50.0), DayTripCount("2", 3))
        val six = required(TripsSummaryFormat.compare(current, at(2026, 12, 6), previous, at(2026, 12, 6)))
        assertTrue(six.rows.all { it.change == TripsSummaryFormat.TOO_FEW_DAYS })
        assertEquals("85 km (14,2 km por día)", row(six, "Distancia").current)

        val seven = required(TripsSummaryFormat.compare(current, at(2026, 12, 7), previous, at(2026, 12, 7)))
        assertEquals("329 % más por día", row(seven, "Distancia").change)
        assertEquals("20 % menos", row(seven, "Velocidad media").change)
        assertTrue(seven.rows.none { it.change == TripsSummaryFormat.TOO_FEW_DAYS })
    }

    /** CA8. Los dos meses completos y de 31 días: la media por día no mueve el porcentaje. */
    @Test
    fun changeEdges() {
        fun change(current: Double?, previous: Double?): String {
            val now = monthOf(YearMonth.of(2026, 8), summary(null, null, current, current), DayTripCount("5", 3))
            val before = monthOf(YearMonth.of(2026, 7), summary(null, null, previous, previous), DayTripCount("5", 3))
            val rows = required(TripsSummaryFormat.compare(now, at(2026, 12, 1), before, at(2026, 12, 1)))
            val perDay = row(rows, "Distancia").change
            val direct = row(rows, "Velocidad media").change
            val expected = if (direct == TripsSummaryFormat.NOT_COMPUTABLE) direct else "$direct por día"
            assertEquals("$current / $previous", expected, perDay)
            return perDay
        }
        for (odd in listOf(0.0, null, -1.0) + listOf(Double.NaN, Double.POSITIVE_INFINITY)) {
            assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, change(odd, 100.0))
            assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, change(100.0, odd))
        }
        assertEquals("casi igual por día", change(1004.0, 1000.0))
        assertEquals("casi igual por día", change(996.0, 1000.0))
        assertEquals("1 % más por día", change(1010.0, 1000.0))
        assertEquals("890 % más por día", change(990.0, 100.0))
        assertEquals("más de 10 veces más por día", change(1100.0, 100.0))
        assertEquals("casi 100 % menos por día", change(1.0, 100_000.0))
        assertEquals("casi 100 % menos por día", change(1.0, Double.MAX_VALUE))
        assertEquals("más de 10 veces más por día", change(1e300, 1.0))
        assertEquals("casi igual por día", change(Double.MAX_VALUE, Double.MAX_VALUE))

        // Ni el mayor frente al menor positivo ni al revés lanzan: el cociente no es finito o la media por día es 0.
        val huge = monthOf(YearMonth.of(2026, 8), summary(null, null, Double.MAX_VALUE), DayTripCount("5", Int.MAX_VALUE))
        val tiny = monthOf(YearMonth.of(2026, 7), summary(null, null, Double.MIN_VALUE), DayTripCount("5", 1))
        val up = required(TripsSummaryFormat.compare(huge, at(2026, 12, 1), tiny, at(2026, 12, 1)))
        val down = required(TripsSummaryFormat.compare(tiny, at(2026, 12, 1), huge, at(2026, 12, 1)))
        assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, row(up, "Distancia").change)
        assertEquals(TripsSummaryFormat.NOT_COMPUTABLE, row(down, "Distancia").change)
        assertEquals("más de 10 veces más por día", row(up, "Viajes").change)
    }

    /** CA9. */
    @Test
    fun previousWithoutTrips() {
        val current = monthOf(december, summary(120.0, 10.0, 85.0), DayTripCount("2", 3))
        val previous = MonthTrips(november, null, emptyList(), empty)
        assertNull(TripsSummaryFormat.compare(current, at(2026, 12, 22), previous, at(2026, 12, 22)))
        assertEquals("No constan viajes en noviembre de 2026: no hay con qué comparar.", TripsSummaryFormat.noPrevious(november))
    }

    /** CA10. */
    @Test
    fun coveredDaysUseReadTime() {
        assertEquals(22, TripsSummaryFormat.coveredDays(december, at(2026, 12, 22)))
        assertEquals(31, TripsSummaryFormat.coveredDays(december, at(2026, 12, 31)))
        assertEquals(31, TripsSummaryFormat.coveredDays(december, at(2027, 1, 1)))
        assertEquals(30, TripsSummaryFormat.coveredDays(november, at(2026, 12, 1)))
        assertEquals(0, TripsSummaryFormat.coveredDays(december, at(2026, 11, 30)))

        // Noviembre leído el día 10 y mirado como mes anterior ya en diciembre: 10 días, no 30.
        val current = monthOf(december, summary(null, null, 100.0), DayTripCount("2", 3))
        val previous = monthOf(november, summary(null, null, 100.0), DayTripCount("2", 3))
        val comparison = required(TripsSummaryFormat.compare(current, at(2026, 12, 10), previous, at(2026, 11, 10)))
        assertEquals("100 km (10 km por día)", row(comparison, "Distancia").previous)
        assertTrue(comparison.note, comparison.note.contains("Noviembre de 2026 va por el día 10 de 30"))
    }

    /** CA22: ni valores ni fechas. */
    @Test
    fun toStringsHideValues() {
        val month = monthOf(december, summary(120.0, 10.0, 85.0), DayTripCount("2", 3))
        val previous = monthOf(november, summary(120.0, 10.0, 85.0), DayTripCount("2", 3))
        val comparison = required(TripsSummaryFormat.compare(month, at(2026, 12, 22), previous, at(2026, 12, 22)))
        assertEquals("MonthComparison(rows=5)", comparison.toString())
        assertEquals("ComparisonRow(label=Distancia)", row(comparison, "Distancia").toString())
        val longest = required(TripsSummaryFormat.longestTrip(fixtureMonth(), listOf(day(5, trip("0830", 20.0))), later))
        val texts = "$comparison ${comparison.rows} $longest ${longest.rows}"
        for (leak in listOf("85", "2026") + listOf("2020", "enero") + listOf("08:30", "20 km")) assertFalse(leak, texts.contains(leak))
    }

    private fun at(year: Int, month: Int, day: Int): Long =
        LocalDateTime.of(year, month, day, 12, 0).atZone(TripsSummaryFormat.ZONE).toInstant().toEpochMilli()

    private fun fixtureMonth(): MonthTrips =
        (KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month.json"), january) as ApiResult.Success).value

    private fun summary(drive: Double?, idle: Double?, distance: Double?, speed: Double? = null) =
        TripSummary(drive, idle, distance, speed, null)

    private fun monthOf(month: YearMonth, summary: TripSummary, vararg days: DayTripCount) =
        MonthTrips(month, summary, days.toList(), empty)

    /** Las medias de enero con 3 viajes en 2 días, o con [days]. */
    private fun averages(summary: TripSummary, vararg days: DayTripCount): InfoBlock {
        val entries = days.toList().ifEmpty { listOf(DayTripCount("5", 2), DayTripCount("12", 1)) }
        return required(TripsSummaryFormat.averages(MonthTrips(january, summary, entries, empty), later))
    }

    private fun day(day: Int, vararg trips: Trip) = DayTrips(january.atDay(day), null, trips.toList(), empty)

    private fun trip(time: String?, distance: Double?) = Trip(time, summary(null, null, distance))

    private fun value(block: InfoBlock, label: String): String = block.rows.single { it.label == label }.value

    private fun row(comparison: MonthComparison, label: String): ComparisonRow = comparison.rows.single { it.label == label }

    private fun <T : Any> required(value: T?): T = checkNotNull(value) { "Se esperaba un valor" }
}
