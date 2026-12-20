package io.github.techtsantana.kiaconnect.core.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** CA11 de #20: tablas de asientos y de unidades de consumo. */
class StatusCodesTest {

    @Test
    fun seatClimateTable() {
        val expected = mapOf(
            0 to SeatClimate.OFF,
            1 to SeatClimate.ON,
            2 to SeatClimate.OFF,
            3 to SeatClimate.COOL_LOW,
            4 to SeatClimate.COOL_MEDIUM,
            5 to SeatClimate.COOL_HIGH,
            6 to SeatClimate.HEAT_LOW,
            7 to SeatClimate.HEAT_MEDIUM,
            8 to SeatClimate.HEAT_HIGH,
        )
        for ((code, climate) in expected) assertEquals("código $code", climate, SeatClimate.fromCode(code))
        assertNull(SeatClimate.fromCode(9))
        assertNull(SeatClimate.fromCode(-1))
        assertNull(SeatClimate.fromCode(null))
    }

    @Test
    fun fuelEconomyUnitTable() {
        val expected = mapOf(
            0 to "km/L",
            1 to "L/100 km",
            2 to "mpg",
            3 to "mpg (UK)",
            4 to "km/kWh",
            5 to "kWh/100 km",
            6 to "mi/kWh",
            7 to "km/kg",
            8 to "kg/100 km",
            9 to "MPGe",
        )
        for ((code, symbol) in expected) {
            val unit = FuelEconomyUnit.fromCode(code)
            assertEquals("código $code", symbol, unit?.symbol)
            assertEquals(code, unit?.code)
        }
        assertEquals(FuelEconomyUnit.L_PER_100KM, FuelEconomyUnit.fromCode(1))
        assertNull(FuelEconomyUnit.fromCode(10))
        assertNull(FuelEconomyUnit.fromCode(99))
        assertNull(FuelEconomyUnit.fromCode(null))
    }
}
