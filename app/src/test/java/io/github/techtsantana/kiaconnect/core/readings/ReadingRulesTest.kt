package io.github.techtsantana.kiaconnect.core.readings

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.read.FakeReadApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** CA1-CA5 y CA25 de #38: qué se guarda, una lectura por día y caducidad. Todos los valores son inventados. */
class ReadingRulesTest {

    private val at = Instant.parse("2020-01-10T10:00:00Z")
    private val now = at.plusSeconds(3_600).toEpochMilli()
    private val today: LocalDate = LocalDate.of(2020, 1, 10)

    /** CA1. */
    @Test
    fun usesCarTime() {
        val new = ReadingRules.of(status(at.plusMillis(750)), now, ZoneOffset.UTC)!!
        assertEquals(at, new.at)
        assertEquals(today, new.reading.day)
        assertEquals(10, new.reading.fuelPercent)

        assertNull(ReadingRules.of(status(null), now, ZoneOffset.UTC))
        assertNotNull(ReadingRules.of(status(ReadingRules.MIN_AT), now, ZoneOffset.UTC))
        assertNull(ReadingRules.of(status(ReadingRules.MIN_AT.minusMillis(1)), now, ZoneOffset.UTC))
        val limit = Instant.ofEpochMilli(now).plusMillis(ReadingRules.MAX_FUTURE_MILLIS)
        assertNotNull(ReadingRules.of(status(limit), now, ZoneOffset.UTC))
        assertNull(ReadingRules.of(status(limit.plusMillis(1)), now, ZoneOffset.UTC))
    }

    /** El día es el del dato en la zona del móvil. */
    @Test
    fun dayIsInPhoneZone() {
        val late = Instant.parse("2020-01-10T23:30:00Z")
        assertEquals(LocalDate.of(2020, 1, 11), ReadingRules.of(status(late), late.toEpochMilli(), ZoneId.of("Europe/Madrid"))!!.reading.day)
    }

    /** CA2. */
    @Test
    fun sentinelsBecomeNull() {
        fun read(fuel: Int? = null, range: Double? = null, unit: DistanceUnit? = null, odometer: Double? = null, battery: Int? = null) =
            ReadingRules.of(status(at, fuel, range, unit, odometer, battery), now, ZoneOffset.UTC)?.reading

        for (percent in listOf(255, 101, -1)) {
            val reading = read(fuel = percent, odometer = 1_000.0, battery = percent)!!
            assertNull(reading.fuelPercent)
            assertNull(reading.battery12vPercent)
        }
        for (km in listOf(0.0, -5.0, 0.04) + listOf(ReadingRules.MAX_ODOMETER_KM + 1, Double.NaN)) {
            assertNull(km.toString(), read(fuel = 10, odometer = km)!!.odometerKm)
        }
        assertEquals(ReadingRules.MAX_ODOMETER_KM, read(odometer = ReadingRules.MAX_ODOMETER_KM)!!.odometerKm!!, 0.0)

        val noUnit = read(fuel = 10, range = 100.0)!!
        assertNull(noUnit.range)
        assertNull(noUnit.rangeUnit)
        for (range in listOf(4095.0, -1.0, Double.POSITIVE_INFINITY)) {
            val reading = read(fuel = 10, range = range, unit = DistanceUnit.KM)!!
            assertNull(reading.range)
            assertNull(reading.rangeUnit)
        }
        val miles = read(range = 100.26, unit = DistanceUnit.MILES)!!
        assertEquals(100.3, miles.range!!, 0.0)
        assertEquals(DistanceUnit.MILES, miles.rangeUnit)

        assertNull(read())
        assertNull(read(fuel = 255, range = 100.0, odometer = 0.0, battery = 255))
    }

    /** CA2: ningún valor extremo lanza, tampoco en las demás funciones. */
    @Test
    fun neverThrows() {
        val instants = listOf(Instant.MIN, Instant.MAX) + listOf(Instant.EPOCH, at)
        val doubles = listOf(Double.NaN, Double.POSITIVE_INFINITY) + listOf(Double.NEGATIVE_INFINITY, Double.MAX_VALUE) + -0.0
        val clocks = listOf(Long.MIN_VALUE, Long.MAX_VALUE) + listOf(0L, now)
        for (instant in instants) for (value in doubles) for (clock in clocks) {
            val new = ReadingRules.of(status(instant, Int.MAX_VALUE, value, DistanceUnit.KM, value, Int.MIN_VALUE), clock, ZoneOffset.MAX)
            if (new != null) ReadingRules.add(history(), new)
        }
        val dates = listOf(LocalDate.MIN, LocalDate.MAX) + today
        for (day in dates) for (seen in listOf<LocalDate?>(null) + dates) for (date in dates) {
            val history = ReadingHistory(SavingMode.ON, listOf(row(day)), at, seen)
            ReadingRules.expire(history, date)
            ReadingRules.view(history, date)
        }
    }

    /** CA3. */
    @Test
    fun oneReadingPerDay() {
        val first = ReadingRules.add(history(), new(at, fuel = 10, battery = 80))
        assertEquals(1, first.readings.size)
        assertEquals(at, first.lastAt)

        // La última sustituye entera a la anterior: el dato que no trae no se hereda.
        val later = ReadingRules.add(first, new(at.plusSeconds(60), fuel = 20, battery = null))
        assertEquals(listOf(20), later.readings.map { it.fuelPercent })
        assertNull(later.readings.single().battery12vPercent)
        assertEquals(at.plusSeconds(60), later.lastAt)

        assertSame(later, ReadingRules.add(later, new(at.plusSeconds(60), fuel = 20, battery = null)))
        assertSame(later, ReadingRules.add(later, new(at, fuel = 90)))
        val corrected = ReadingRules.add(later, new(at.plusSeconds(60), fuel = 30))
        assertEquals(listOf(30), corrected.readings.map { it.fuelPercent })

        val nextDay = ReadingRules.add(corrected, new(at.plusSeconds(DAY), fuel = 40))
        assertEquals(listOf(30, 40), nextDay.readings.map { it.fuelPercent })
        assertEquals(at.plusSeconds(DAY), nextDay.lastAt)
        assertEquals(SavingMode.ON, nextDay.mode)
    }

    /** CA3: al viajar al oeste, una lectura más nueva no crea un día anterior. */
    @Test
    fun dayNeverGoesBack() {
        val late = Instant.parse("2020-01-10T23:30:00Z")
        val east = ReadingRules.of(status(late, fuel = 10), late.toEpochMilli(), ZoneId.of("Europe/Madrid"))!!
        val west = ReadingRules.of(status(late.plusSeconds(600), fuel = 20), late.plusSeconds(600).toEpochMilli(), ZoneOffset.ofHours(-5))!!
        assertTrue(west.reading.day.isBefore(east.reading.day))

        val history = ReadingRules.add(ReadingRules.add(history(), east), west)
        assertEquals(listOf(LocalDate.of(2020, 1, 11)), history.readings.map { it.day })
        assertEquals(20, history.readings.single().fuelPercent)

        // Misma hora y mismos datos vistos desde otra zona: nada que escribir.
        val again = ReadingRules.of(status(late.plusSeconds(600), fuel = 20), late.plusSeconds(600).toEpochMilli(), ZoneOffset.ofHours(9))!!
        assertSame(history, ReadingRules.add(history, again))
    }

    @Test
    fun rowsAreCapped() {
        val rows = (0 until ReadingRules.MAX_ROWS).map { row(today.plusDays(it.toLong())) }
        val full = ReadingHistory(SavingMode.ON, rows, at, null)
        val more = ReadingRules.add(full, NewReading(at.plusSeconds(1), row(today.plusDays(1_000))))
        assertEquals(ReadingRules.MAX_ROWS, more.readings.size)
        assertEquals(today.plusDays(1), more.readings.first().day)
    }

    /** CA4. */
    @Test
    fun expiresFromToday() {
        val rows = listOf(row(today), row(today.plusDays(1)))
        val history = ReadingHistory(SavingMode.ON, rows, at, null)

        val day365 = today.plusDays(365)
        assertSame(history, ReadingRules.expire(history, day365))
        assertEquals(2, ReadingRules.view(history, day365).readings.size)

        // A los 366 días deja de verse, sigue en disco ese día y se borra otro día posterior.
        val day366 = today.plusDays(366)
        val seen = ReadingRules.expire(history, day366)
        assertEquals(day366, seen.expirySeen)
        assertEquals(2, seen.readings.size)
        val view = ReadingRules.view(seen, day366)
        assertEquals(1, view.readings.size)
        assertEquals(1, view.expiring)
        assertEquals(at, view.lastAt)
        assertSame(seen, ReadingRules.expire(seen, day366))

        val next = ReadingRules.expire(seen, day366.plusDays(1))
        assertEquals(listOf(today.plusDays(1)), next.readings.map { it.day })
        // La segunda lectura ha caducado hoy: queda apuntada para otro día.
        assertEquals(day366.plusDays(1), next.expirySeen)
        val hidden = ReadingRules.view(next, day366.plusDays(1))
        assertTrue(hidden.readings.isEmpty())
        assertNull(hidden.lastAt)

        val empty = ReadingRules.expire(next, day366.plusDays(2))
        assertTrue(empty.readings.isEmpty())
        assertNull(empty.lastAt)
        assertNull(empty.expirySeen)
        assertEquals(SavingMode.ON, empty.mode)
    }

    /** CA5. */
    @Test
    fun wrongClock() {
        val history = ReadingHistory(SavingMode.ON, listOf(row(today)), at, null)
        val future = today.plusYears(2)

        // Adelantado y corregido el mismo día: vuelve a verse, y nada se ha borrado.
        val seen = ReadingRules.expire(history, future)
        assertEquals(1, ReadingRules.view(seen, future).expiring)
        val back = ReadingRules.expire(seen, today)
        assertEquals(1, back.readings.size)
        assertNull(back.expirySeen)
        assertEquals(1, ReadingRules.view(back, today).readings.size)

        // Atrasado: nada caduca.
        assertSame(history, ReadingRules.expire(history, today.minusYears(2)))

        // Adelantado en dos días distintos: se borra (riesgo aceptado).
        assertTrue(ReadingRules.expire(seen, future.plusDays(1)).readings.isEmpty())
    }

    /** CA25. */
    @Test
    fun toStringsHideValues() {
        val new = new(at, fuel = 10)
        val history = ReadingRules.add(history(), new)
        assertEquals("SavedReading(<redactado>)", new.reading.toString())
        assertEquals("NewReading(<redactado>)", new.toString())
        assertEquals("ReadingHistory(mode=ON, readings=1)", history.toString())
        assertEquals("Available(mode=ON, readings=1)", ReadingRules.view(history, today).toString())
        assertFalse(HistoryView.Unreadable.toString().any { it.isDigit() })
    }

    private fun history() = ReadingHistory(SavingMode.ON, emptyList(), null, null)

    private fun row(day: LocalDate) = SavedReading(day, 10, null, null, null, null)

    private fun new(at: Instant, fuel: Int?, battery: Int? = 80): NewReading =
        ReadingRules.of(status(at, fuel = fuel, battery = battery), at.toEpochMilli(), ZoneOffset.UTC)!!

    private fun status(
        at: Instant?,
        fuel: Int? = 10,
        range: Double? = null,
        unit: DistanceUnit? = null,
        odometer: Double? = null,
        battery: Int? = null,
    ): VehicleStatus {
        val base = FakeReadApi.hevStatus()
        return base.copy(
            updatedAt = at,
            odometerKm = odometer,
            fuel = base.fuel.copy(levelPercent = fuel),
            range = base.range.copy(total = range, unit = unit),
            battery12v = base.battery12v.copy(percent = battery),
        )
    }

    private companion object {
        const val DAY = 86_400L
    }
}
