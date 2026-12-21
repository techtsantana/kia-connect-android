package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import io.github.techtsantana.kiaconnect.core.budget.Battery12VPolicy
import io.github.techtsantana.kiaconnect.ui.theme.LevelBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA5 de #29: escalones de combustible, autonomía y 12 V, con sus límites a cada lado y sus textos. */
class LevelBandsTest {

    @Test
    fun fuelLimits() {
        assertEquals(LevelBand.CRITICAL, LevelBands.fuel(0))
        assertEquals(LevelBand.CRITICAL, LevelBands.fuel(14))
        assertEquals(LevelBand.LOW, LevelBands.fuel(15))
        assertEquals(LevelBand.LOW, LevelBands.fuel(24))
        assertEquals(LevelBand.MEDIUM, LevelBands.fuel(25))
        assertEquals(LevelBand.MEDIUM, LevelBands.fuel(49))
        assertEquals(LevelBand.HIGH, LevelBands.fuel(50))
        assertEquals(LevelBand.HIGH, LevelBands.fuel(100))
        assertEquals(LevelBand.HIGH, LevelBands.fuel(140))
        assertEquals(LevelBand.CRITICAL, LevelBands.fuel(-5))
        assertNull(LevelBands.fuel(null))
        assertEquals("Reserva", LevelBands.fuelText(LevelBands.fuel(14)!!))
    }

    @Test
    fun batteryLimits() {
        assertEquals(LevelBand.CRITICAL, LevelBands.battery12v(49))
        assertEquals(LevelBand.LOW, LevelBands.battery12v(50))
        assertEquals(LevelBand.LOW, LevelBands.battery12v(69))
        assertEquals(LevelBand.MEDIUM, LevelBands.battery12v(70))
        assertEquals(LevelBand.MEDIUM, LevelBands.battery12v(79))
        assertEquals(LevelBand.HIGH, LevelBands.battery12v(80))
        assertEquals(LevelBand.HIGH, LevelBands.battery12v(255))
        assertNull(LevelBands.battery12v(null))
    }

    /** S2 de la pasada `plan`: por debajo del umbral de la lectura forzada, el escalón nunca es MEDIUM ni HIGH. */
    @Test
    fun batteryLowFollowsForcePolicy() {
        assertEquals(Battery12VPolicy.MIN_PERCENT, LevelBands.BATTERY_LOW_BELOW)
        for (percent in 0 until Battery12VPolicy.MIN_PERCENT) {
            val band = LevelBands.battery12v(percent)
            assertTrue("$percent %: $band", band == LevelBand.LOW || band == LevelBand.CRITICAL)
        }
    }

    @Test
    fun rangeLimitsAndMiles() {
        assertEquals(LevelBand.CRITICAL, LevelBands.range(49.9, DistanceUnit.KM))
        assertEquals(LevelBand.LOW, LevelBands.range(50.0, DistanceUnit.KM))
        assertEquals(LevelBand.LOW, LevelBands.range(99.9, DistanceUnit.KM))
        assertEquals(LevelBand.MEDIUM, LevelBands.range(100.0, DistanceUnit.KM))
        assertEquals(LevelBand.MEDIUM, LevelBands.range(199.9, DistanceUnit.KM))
        assertEquals(LevelBand.HIGH, LevelBands.range(200.0, DistanceUnit.KM))
        assertEquals(LevelBand.CRITICAL, LevelBands.range(0.0, DistanceUnit.KM))
        // 31 mi ≈ 49,9 km; 32 mi ≈ 51,5 km.
        assertEquals(LevelBand.CRITICAL, LevelBands.range(31.0, DistanceUnit.MILES))
        assertEquals(LevelBand.LOW, LevelBands.range(32.0, DistanceUnit.MILES))
        assertEquals(LevelBand.HIGH, LevelBands.range(125.0, DistanceUnit.MILES))

        assertNull(LevelBands.range(null, DistanceUnit.KM))
        assertNull(LevelBands.range(40.0, null))
        assertNull(LevelBands.range(Double.NaN, DistanceUnit.KM))
        assertNull(LevelBands.range(Double.POSITIVE_INFINITY, DistanceUnit.KM))
        assertNull(LevelBands.range(-1.0, DistanceUnit.KM))
    }

    @Test
    fun worstOfTwo() {
        assertEquals(LevelBand.CRITICAL, LevelBands.worst(LevelBand.HIGH, LevelBand.CRITICAL))
        assertEquals(LevelBand.LOW, LevelBands.worst(LevelBand.LOW, LevelBand.MEDIUM))
        assertEquals(LevelBand.MEDIUM, LevelBands.worst(null, LevelBand.MEDIUM))
        assertEquals(LevelBand.HIGH, LevelBands.worst(LevelBand.HIGH, null))
        assertNull(LevelBands.worst(null, null))
    }

    @Test
    fun twelveTexts() {
        val fuel = listOf("Reserva", "Depósito bajo") + listOf("Depósito medio", "Depósito alto")
        val range = listOf("Autonomía muy baja", "Autonomía baja") + listOf("Autonomía media", "Autonomía amplia")
        val battery = listOf("Carga muy baja (orientativo)", "Carga baja (orientativo)") +
            listOf("Carga media (orientativo)", "Carga alta (orientativo)")
        assertEquals(fuel, LevelBand.entries.map { LevelBands.fuelText(it) })
        assertEquals(range, LevelBand.entries.map { LevelBands.rangeText(it) })
        assertEquals(battery, LevelBand.entries.map { LevelBands.batteryText(it) })
        assertEquals(12, (fuel + range + battery).toSet().size)
    }
}
