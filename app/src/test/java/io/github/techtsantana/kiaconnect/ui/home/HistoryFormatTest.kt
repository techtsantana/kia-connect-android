package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import io.github.techtsantana.kiaconnect.core.readings.HistoryView
import io.github.techtsantana.kiaconnect.core.readings.SavedReading
import io.github.techtsantana.kiaconnect.core.readings.SavingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** CA21-CA23 y CA25 de #38: «Evolución». Todos los valores son inventados. */
class HistoryFormatTest {

    private val january: LocalDate = LocalDate.of(2020, 1, 1)
    private val today: LocalDate = LocalDate.of(2020, 1, 31)
    private val at = Instant.parse("2020-01-20T12:00:00Z")

    /** CA21. */
    @Test
    fun lastIsAlwaysMarkedSaved() {
        val view = view(reading(20, fuel = 10, range = 100.0, unit = DistanceUnit.MILES))
        val card = HistoryFormat.last(view, at.toEpochMilli() + 2 * DAY, ZoneOffset.UTC)!!
        assertEquals("Último dato guardado", card.title)
        assertEquals("Dato de hace 2 días", card.age)
        assertEquals("20/01/2020 12:00", card.at)
        assertEquals(listOf("10 %", "100 mi") + List(2) { "la lectura no trae este dato" }, card.rows.map { it.value })
        assertTrue(HistoryFormat.NOT_CURRENT.startsWith("No es una lectura de ahora"))

        val future = HistoryFormat.last(view, at.toEpochMilli() - DAY, ZoneOffset.UTC)!!
        assertEquals("Guardado con fecha posterior a la del móvil: revisa su hora", future.age)
        assertFalse(HistoryFormat.last(view, at.toEpochMilli(), ZoneOffset.UTC)!!.age.contains("ahora"))

        assertNull(HistoryFormat.last(HistoryView.Available(SavingMode.ON, emptyList(), null, 1), 0L, ZoneOffset.UTC))
    }

    /** CA22. */
    @Test
    fun irregularDatesKeepTheirPlace() {
        val readings = listOf(reading(1, fuel = 10), reading(2, fuel = 0), reading(20, fuel = 30))
        val chart = HistoryFormat.charts(readings, HistoryWindow.DAYS, today).single()

        assertEquals("Combustible", chart.title)
        assertEquals(31, chart.bars.size)
        assertEquals("01/01", chart.bars.first().label)
        assertEquals("31/01", chart.bars.last().label)
        assertEquals(mapOf(0 to 10.0, 1 to 0.0, 19 to 30.0), chart.bars.withIndex().filter { it.value.value != null }.associate { it.index to it.value.value })
        assertEquals(100.0, chart.axisMax, 0.0)
        assertEquals(
            "Combustible, últimos 31 días: última lectura 30 % el día 20/01/2020; entre 0 % y 30 %; 3 días con este dato y 28 sin lectura.",
            chart.summary,
        )
    }

    @Test
    fun monthsUseTheirLastReading() {
        val readings = listOf(
            SavedReading(LocalDate.of(2019, 1, 31), 90, null, null, null, null),
            SavedReading(LocalDate.of(2019, 2, 1), 10, null, null, null, null),
            SavedReading(LocalDate.of(2020, 1, 1), 20, null, null, null, null),
            SavedReading(LocalDate.of(2020, 1, 2), null, null, null, null, 80),
        )
        val (fuel, battery) = HistoryFormat.charts(readings, HistoryWindow.MONTHS, today)
        assertEquals(12, fuel.bars.size)
        assertEquals(listOf("02/19", "01/20"), listOf(fuel.bars.first().label, fuel.bars.last().label))
        // El dato de enero es del día 1: la lectura del día 2 no lo trae.
        assertEquals(listOf(10.0, 20.0), fuel.bars.mapNotNull { it.value })
        assertEquals(
            "Combustible, últimos 12 meses: última lectura 20 % el día 01/01/2020; entre 10 % y 20 %; 2 meses con este dato y 10 sin lectura.",
            fuel.summary,
        )
        assertTrue(battery.summary, battery.summary.endsWith("1 mes con este dato, 1 con lectura pero sin él y 10 sin lectura."))
    }

    /** El periodo acaba en la última lectura si el reloj del móvil va por detrás. */
    @Test
    fun windowReachesLastReading() {
        val chart = HistoryFormat.charts(listOf(reading(20, fuel = 10)), HistoryWindow.DAYS, january).single()
        assertEquals("20/01", chart.bars.last().label)
        assertEquals(10.0, chart.bars.last().value!!, 0.0)
    }

    @Test
    fun kilometersSinceFirstReading() {
        val readings = listOf(reading(1, odometer = 1_000.0), reading(2, fuel = 10), reading(5, odometer = 1_200.5))
        val chart = HistoryFormat.charts(readings, HistoryWindow.DAYS, today).single { it.title == "Kilómetros" }
        assertEquals(listOf(0.0, null, null, null, 200.5), chart.bars.take(5).map { it.value })
        assertEquals(500.0, chart.axisMax, 0.0)
        assertEquals(
            "Kilómetros, últimos 31 días: 200,5 km entre el día 01/01/2020 y el día 05/01/2020. " +
                "Es la última lectura guardada del periodo menos la primera: si una de las dos es errónea, el total también.",
            chart.summary,
        )
        assertNull(HistoryFormat.kilometersNote(readings, HistoryWindow.DAYS, today))
    }

    /** CA23: una lectura mala, por alta o por baja. No se sabe cuál es, así que no hay total ni gráfica de kilómetros. */
    @Test
    fun odometerDrops() {
        val tooHigh = listOf(1_000.0, 9_000.0, 1_100.0, 1_200.0)
        val tooLow = listOf(1_000.0, 100.0, 1_100.0, 1_200.0)
        for (odometers in listOf(tooHigh, tooLow)) for (window in HistoryWindow.entries) {
            val readings = odometers.mapIndexed { index, km ->
                SavedReading(january.plusDays(index.toLong()), 10 + index, 100.0, DistanceUnit.KM, km, 80)
            }
            val titles = HistoryFormat.charts(readings, window, today).map { it.title }
            assertEquals(setOf("Combustible", "Autonomía") + "Batería de 12 V", titles.toSet())
            assertEquals(
                "Los kilómetros guardados de este periodo no cuadran: el cuentakilómetros baja. No se pueden calcular.",
                HistoryFormat.kilometersNote(readings, window, today),
            )
        }

        // Fuera del periodo, la lectura mala no estorba: los 31 días se calculan y los 12 meses no.
        val old = SavedReading(january.minusMonths(2), null, null, null, 9_000.0, null)
        val readings = listOf(old, reading(1, odometer = 1_000.0), reading(2, odometer = 1_100.0))
        assertEquals("Kilómetros", HistoryFormat.charts(readings, HistoryWindow.DAYS, today).single().title)
        assertNull(HistoryFormat.kilometersNote(readings, HistoryWindow.DAYS, today))
        assertTrue(HistoryFormat.charts(readings, HistoryWindow.MONTHS, today).isEmpty())
    }

    @Test
    fun oneOdometerPointIsNotAChart() {
        val one = listOf(reading(1, odometer = 1_000.0))
        assertTrue(HistoryFormat.charts(one, HistoryWindow.DAYS, today).isEmpty())
        assertEquals("Kilómetros: hace falta más de una lectura.", HistoryFormat.kilometersNote(one, HistoryWindow.DAYS, today))
        assertNull(HistoryFormat.kilometersNote(listOf(reading(1, fuel = 10)), HistoryWindow.DAYS, today))
        // Sin moverse: dos lecturas iguales son 0 km, no un hueco.
        val still = HistoryFormat.charts(one + reading(2, odometer = 1_000.0), HistoryWindow.DAYS, today).single()
        assertEquals(listOf(0.0, 0.0), still.bars.mapNotNull { it.value })
    }

    /** CA23. */
    @Test
    fun mixedUnits() {
        val readings = listOf(
            reading(1, range = 100.0, unit = DistanceUnit.MILES),
            reading(2, range = 200.0, unit = DistanceUnit.KM),
        )
        val km = HistoryFormat.charts(readings, HistoryWindow.DAYS, today).single()
        assertEquals("km", km.unit)
        assertEquals(160.9344, km.bars[0].value!!, 1e-9)
        assertTrue(km.summary, km.summary.endsWith("Hay lecturas en km y en millas: se han pasado a km."))

        val miles = HistoryFormat.charts(readings.take(1), HistoryWindow.DAYS, today).single()
        assertEquals("mi", miles.unit)
        assertEquals(100.0, miles.bars[0].value!!, 0.0)
        assertFalse(miles.summary.contains("se han pasado"))
    }

    @Test
    fun countsAndExpiry() {
        assertEquals("0 días guardados", HistoryFormat.savedDays(0))
        assertEquals("1 día guardado", HistoryFormat.savedDays(1))
        assertNull(HistoryFormat.expiring(0))
        assertEquals(
            "1 lectura de hace más de un año se borrará al abrir la app otro día. Si la fecha del móvil está mal, corrígela.",
            HistoryFormat.expiring(1),
        )
        assertTrue(HistoryFormat.expiring(3)!!.startsWith("3 lecturas de hace más de un año se borrarán"))
        for (window in HistoryWindow.entries) assertTrue(HistoryFormat.charts(emptyList(), window, today).isEmpty())
    }

    /** CA25. */
    @Test
    fun toStringsHideValues() {
        val card = HistoryFormat.last(view(reading(20, fuel = 10)), at.toEpochMilli(), ZoneOffset.UTC)!!
        assertEquals("SavedCard(rows=4)", card.toString())
        val chart = HistoryFormat.charts(listOf(reading(20, fuel = 10)), HistoryWindow.DAYS, today).single()
        assertEquals("BarChartData(title=Combustible, bars=31)", chart.toString())
    }

    private fun view(vararg readings: SavedReading) = HistoryView.Available(SavingMode.ON, readings.toList(), at, 0)

    private fun reading(
        day: Int,
        fuel: Int? = null,
        range: Double? = null,
        unit: DistanceUnit? = null,
        odometer: Double? = null,
    ) = SavedReading(january.withDayOfMonth(day), fuel, range, unit, odometer, null)

    private companion object {
        const val DAY = 86_400_000L
    }
}
