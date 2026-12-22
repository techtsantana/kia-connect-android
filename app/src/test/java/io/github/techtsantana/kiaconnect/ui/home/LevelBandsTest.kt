package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import io.github.techtsantana.kiaconnect.core.budget.Battery12VPolicy
import io.github.techtsantana.kiaconnect.ui.theme.LevelBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA5 de #29, con los límites de #33: escalones de combustible, autonomía y 12 V, con sus límites a cada lado y sus textos. */
class LevelBandsTest {

    @Test
    fun fuelLimits() {
        assertEquals(LevelBand.CRITICAL, LevelBands.fuel(0))
        assertEquals(LevelBand.CRITICAL, LevelBands.fuel(29))
        assertEquals(LevelBand.LOW, LevelBands.fuel(30))
        assertEquals(LevelBand.LOW, LevelBands.fuel(49))
        assertEquals(LevelBand.MEDIUM, LevelBands.fuel(50))
        assertEquals(LevelBand.MEDIUM, LevelBands.fuel(74))
        assertEquals(LevelBand.HIGH, LevelBands.fuel(75))
        assertEquals(LevelBand.HIGH, LevelBands.fuel(100))
        assertEquals(LevelBand.HIGH, LevelBands.fuel(140))
        assertEquals(LevelBand.CRITICAL, LevelBands.fuel(-5))
        assertNull(LevelBands.fuel(null))
        assertEquals("Depósito muy bajo", LevelBands.fuelText(LevelBands.fuel(29)!!))
    }

    @Test
    fun batteryLimits() {
        assertEquals(LevelBand.CRITICAL, LevelBands.battery12v(59))
        assertEquals(LevelBand.LOW, LevelBands.battery12v(60))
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
        assertEquals(LevelBand.CRITICAL, LevelBands.range(99.9, DistanceUnit.KM))
        assertEquals(LevelBand.LOW, LevelBands.range(100.0, DistanceUnit.KM))
        assertEquals(LevelBand.LOW, LevelBands.range(199.9, DistanceUnit.KM))
        assertEquals(LevelBand.MEDIUM, LevelBands.range(200.0, DistanceUnit.KM))
        assertEquals(LevelBand.MEDIUM, LevelBands.range(299.9, DistanceUnit.KM))
        assertEquals(LevelBand.HIGH, LevelBands.range(300.0, DistanceUnit.KM))
        assertEquals(LevelBand.CRITICAL, LevelBands.range(0.0, DistanceUnit.KM))
        // Cada límite por los dos lados: 62,1 mi ≈ 99,94 km y 62,2 ≈ 100,1; 124,2 ≈ 199,9 y 124,3 ≈ 200,04; 186,4 ≈ 299,98
        // y 186,5 ≈ 300,1.
        assertEquals(LevelBand.CRITICAL, LevelBands.range(62.1, DistanceUnit.MILES))
        assertEquals(LevelBand.LOW, LevelBands.range(62.2, DistanceUnit.MILES))
        assertEquals(LevelBand.LOW, LevelBands.range(124.2, DistanceUnit.MILES))
        assertEquals(LevelBand.MEDIUM, LevelBands.range(124.3, DistanceUnit.MILES))
        assertEquals(LevelBand.MEDIUM, LevelBands.range(186.4, DistanceUnit.MILES))
        assertEquals(LevelBand.HIGH, LevelBands.range(186.5, DistanceUnit.MILES))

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
        val fuel = listOf("Depósito muy bajo", "Depósito bajo") + listOf("Depósito medio", "Depósito alto")
        val range = listOf("Autonomía muy baja", "Autonomía baja") + listOf("Autonomía media", "Autonomía amplia")
        val battery = listOf("Carga muy baja (orientativo)", "Carga baja (orientativo)") +
            listOf("Carga media (orientativo)", "Carga alta (orientativo)")
        assertEquals(fuel, LevelBand.entries.map { LevelBands.fuelText(it) })
        assertEquals(range, LevelBand.entries.map { LevelBands.rangeText(it) })
        assertEquals(battery, LevelBand.entries.map { LevelBands.batteryText(it) })
        assertEquals(12, (fuel + range + battery).toSet().size)
    }
}
