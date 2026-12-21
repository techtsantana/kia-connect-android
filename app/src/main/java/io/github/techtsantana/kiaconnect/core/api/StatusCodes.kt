// Derivado de hyundai_kia_connect_api (MIT), hyundai_kia_connect_api/const.py.
package io.github.techtsantana.kiaconnect.core.api

/** `Cabin.Seat.*.Climate.State` (SEAT_STATUS de upstream). */
enum class SeatClimate {
    OFF, ON, COOL_LOW, COOL_MEDIUM, COOL_HIGH, HEAT_LOW, HEAT_MEDIUM, HEAT_HIGH;

    companion object {
        /** 0, 2 → OFF; 1 → ON; 3..5 → COOL_LOW..COOL_HIGH; 6..8 → HEAT_LOW..HEAT_HIGH; otro o null → null. */
        fun fromCode(code: Int?): SeatClimate? = when (code) {
            0, 2 -> OFF
            1 -> ON
            3 -> COOL_LOW
            4 -> COOL_MEDIUM
            5 -> COOL_HIGH
            6 -> HEAT_LOW
            7 -> HEAT_MEDIUM
            8 -> HEAT_HIGH
            else -> null
        }
    }
}

/** `AverageFuelEconomy.Unit` (FUEL_ECONOMY_UNITS de upstream). */
enum class FuelEconomyUnit(val code: Int, val symbol: String) {
    KM_PER_L(0, "km/L"),
    L_PER_100KM(1, "L/100 km"),
    MPG(2, "mpg"),
    MPG_UK(3, "mpg (UK)"),
    KM_PER_KWH(4, "km/kWh"),
    KWH_PER_100KM(5, "kWh/100 km"),
    MI_PER_KWH(6, "mi/kWh"),
    KM_PER_KG(7, "km/kg"),
    KG_PER_100KM(8, "kg/100 km"),
    MPGE(9, "MPGe"),
    ;

    companion object {
        /** El código de la tabla; otro o null → null. */
        fun fromCode(code: Int?): FuelEconomyUnit? = entries.firstOrNull { it.code == code }
    }
}
