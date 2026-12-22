package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DailyDrivingStats
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriodStats
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** CA15-CA18 y CA22 de #37: el reparto del consumo, con fixtures sintéticas y valores inventados. */
class ConsumptionFormatTest {

    /** CA15. */
    @Test
    fun sharesAddUpTo100() {
        val share = ConsumptionFormat.share(fixture())
        assertNull(share.message)
        assertEquals(
            listOf("Motor", "Clima") + listOf("Electrónica", "Cuidado de la batería"),
            share.parts.map { it.label },
        )
        assertEquals(listOf("80 %", "15 %") + listOf("5 %", "Kia da 0"), share.parts.map { it.percent })
        assertEquals("800 $UNVERIFIED", share.parts[0].value)
        assertEquals(0.8f, share.parts[0].fraction ?: 0f, 1e-6f)
        assertNull(share.parts[3].fraction)
        assertTrue(share.hasZeroPart)
        assertEquals("Energía regenerada: 120 $UNVERIFIED. Va aparte: ni se suma ni se resta del reparto.", share.regenerated)

        // Tres tercios: el punto que falta va al primero. Restos distintos: a los mayores.
        assertEquals(listOf("34 %", "33 %") + listOf("33 %", "Kia da 0"), percents(3.0, 1.0, 1.0, 1.0, 0.0))
        assertEquals(listOf("25 %", "25 %") + listOf("25 %", "25 %"), percents(4.0, 1.0, 1.0, 1.0, 1.0))
        assertEquals(listOf("100 %", "menos del 1 %"), percents(1000.0, 999.0, 1.0, 0.0, 0.0).take(2))
        for (values in listOf(listOf(7.0, 11.0, 13.0, 17.0), listOf(1.0, 2.0, 3.0, 5.0), listOf(29.0, 29.0, 29.0, 14.0))) {
            val percents = percents(values.sum(), values[0], values[1], values[2], values[3])
            assertEquals("$values", 100, percents.sumOf { required(it).removeSuffix(" %").toInt() })
        }
    }

    /** CA16. */
    @Test
    fun everyCaseHasItsMessage() {
        val noTotal = "Kia no da el consumo de energía de este periodo."
        assertMessage(noTotal, 0, history())
        assertMessage(noTotal, 0, history(entry(10.0, 10.0), entry(10.0, 10.0)))
        for (odd in listOf(null, -1.0) + listOf(Double.NaN, Double.POSITIVE_INFINITY)) {
            assertMessage(noTotal, 0, history(entry(odd, 10.0)))
        }
        assertMessage(
            "Kia da un consumo de energía de 0 en este periodo: no hay nada que repartir.", 0, history(entry(0.0, 0.0)),
        )
        val missing = history(entry(10.0, 10.0, null))
        assertMessage("Kia no da todas las partes: no se calcula el reparto.", 4, missing)
        assertEquals(StatusFormat.NO_READING, ConsumptionFormat.share(missing).parts[1].value)
        assertMessage("Kia da el total, pero todas las partes a 0: no se calcula el reparto.", 4, history(entry(10.0, 0.0)))
        val max = Double.MAX_VALUE
        assertMessage(
            "Las cifras de Kia no se pueden sumar: no se calcula el reparto.", 4, history(entry(max, max, max, max, max)),
        )
        val tooMuch = "Las partes suman más que el total que da Kia: no se calcula el reparto."
        assertMessage(tooMuch, 4, history(entry(1000.0, 1021.0)))
        assertMessage(tooMuch, 4, history(entry(Double.MIN_VALUE, max)))

        // Justo en el 2 %, por los dos lados, cuadra; un poco menos, una quinta parte sin repartir.
        assertMessage(null, 4, history(entry(1000.0, 1020.0)))
        assertMessage(null, 4, history(entry(1000.0, 980.0)))
        assertMessage(null, 4, history(entry(max, max)))
        val less = history(entry(1000.0, 979.0))
        assertMessage(null, 5, less)
        val rest = ConsumptionFormat.share(less).parts.last()
        assertEquals("Sin repartir por Kia", rest.label)
        assertEquals("21 $UNVERIFIED", rest.value)
        assertEquals("2 %", rest.percent)
        val almostNothing = ConsumptionFormat.share(history(entry(max, 1.0)))
        assertEquals(listOf("menos del 1 %", "100 %"), listOf(almostNothing.parts.first().percent, almostNothing.parts.last().percent))
    }

    /** CA17. */
    @Test
    fun onlyTotalPeriodCounts() {
        val full = fixture()
        val alone = full.copy(periods = full.periods.filter { it.drivingPeriod == 0 })
        assertEquals(3, full.periods.size)
        assertEquals(
            ConsumptionFormat.share(alone).parts.map { "${it.label} ${it.value} ${it.percent}" },
            ConsumptionFormat.share(full).parts.map { "${it.label} ${it.value} ${it.percent}" },
        )
        val others = ConsumptionFormat.share(full.copy(periods = full.periods.filter { it.drivingPeriod != 0 }))
        assertTrue(others.parts.isEmpty())
        assertNotNull(others.message)
        assertNull(others.mismatch)
    }

    /** CA18. */
    @Test
    fun mismatchIsTold() {
        fun mismatch(vararg days: Double?) =
            ConsumptionFormat.share(history(entry(1000.0, 1000.0)).copy(daily = days.map(::daily))).mismatch

        assertNull(mismatch())
        assertNull(mismatch(600.0, 400.0))
        assertNull(mismatch(600.0, 420.0))
        assertNull(mismatch(600.0, 380.0))
        assertEquals(
            "Los días o meses de abajo suman 970 y Kia da un total de ${number(1000.0)}. Aquí se usa el total de Kia.",
            mismatch(600.0, 370.0),
        )
        assertNotNull(mismatch(600.0, 430.0))
        // Con un día sin dato no se sabe si cuadra; una suma que no es finita no se enseña.
        assertNull(mismatch(600.0, null))
        assertNull(mismatch(Double.MAX_VALUE, Double.MAX_VALUE))
        assertNull(ConsumptionFormat.share(fixture()).mismatch)
    }

    /** S3 de la pasada impl: el texto es cierto en cada estado de la lectura de «Estado». */
    @Test
    fun fuelPendingFollowsStatus() {
        val idle = required(ConsumptionFormat.fuelPending(Load.Idle))
        assertEquals("El consumo medio de combustible sale aquí después de leer «Estado» (1 petición).", idle)
        assertEquals(
            "Leyendo «Estado». Si el coche da el consumo medio, saldrá aquí.",
            ConsumptionFormat.fuelPending(Load.Loading),
        )
        assertEquals(
            "Kia no da el estado de este coche: no hay consumo medio que enseñar.",
            ConsumptionFormat.fuelPending(Load.NoData),
        )
        for (action in DataAction.entries) {
            assertEquals(
                "No se ha podido leer «Estado»: no hay consumo medio que enseñar. Abre «Estado» para ver el motivo.",
                ConsumptionFormat.fuelPending(Load.Failed("error", action)),
            )
        }
        val body = Fixtures.read("carstatus_latest_hev.json")
        val status = (KiaResponseParser.parseCarStatus(body) as ApiResult.Success).value
        assertNull(ConsumptionFormat.fuelPending(Load.Loaded(StatusView(status, StatusSource.SERVER_CACHE), 0L)))
    }

    /** CA22. */
    @Test
    fun toStringsHideValues() {
        val share = ConsumptionFormat.share(fixture())
        assertEquals("ConsumptionShare(parts=4)", share.toString())
        assertEquals("SharePart(label=Motor)", share.parts.first().toString())
    }

    private fun assertMessage(expected: String?, parts: Int, history: DrivingHistory) {
        val share = ConsumptionFormat.share(history)
        assertEquals(expected, share.message)
        assertEquals("$expected", parts, share.parts.size)
        if (expected != null) assertTrue(expected, share.parts.all { it.percent == null && it.fraction == null })
        assertFalse(share.parts.any { part -> part.fraction?.let { it.isNaN() || it !in 0f..1f } == true })
    }

    private fun percents(total: Double, engine: Double, climate: Double, electronics: Double, care: Double): List<String?> =
        ConsumptionFormat.share(history(entry(total, engine, climate, electronics, care))).parts.map { it.percent }

    private fun entry(
        total: Double?,
        engine: Double?,
        climate: Double? = 0.0,
        electronics: Double? = 0.0,
        care: Double? = 0.0,
    ) = DrivingPeriodStats(0, total, null, null, engine, climate, electronics, care)

    private fun daily(total: Double?) =
        DailyDrivingStats(LocalDate.of(2020, 1, 1), total, null, null, null, null, null, null)

    private fun history(vararg periods: DrivingPeriodStats) =
        DrivingHistory(DrivingPeriod.LAST_30_DAYS, periods.toList(), emptyList(), JsonObject(emptyMap()))

    private fun fixture(): DrivingHistory {
        val body = Fixtures.read("drvhistory_30d_periods.json")
        return (KiaResponseParser.parseDrivingHistory(body, DrivingPeriod.LAST_30_DAYS) as ApiResult.Success).value
    }

    private fun <T : Any> required(value: T?): T = checkNotNull(value) { "Se esperaba un valor" }
}
