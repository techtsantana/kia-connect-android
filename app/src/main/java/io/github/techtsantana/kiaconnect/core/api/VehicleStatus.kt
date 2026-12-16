package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.JsonObject
import java.time.Instant

/** 1 → KM; 2, 3 → MILES; 0, ausente u otro → null. */
enum class DistanceUnit { KM, MILES }

/** 0 → CELSIUS; 1 → FAHRENHEIT. */
enum class TemperatureUnit { CELSIUS, FAHRENHEIT }

/** Código de `Chassis.Axle.Tire.PressureUnit` y factor que pasa la lectura cruda a esa unidad. */
enum class PressureUnit(val code: Int, val scale: Double) { PSI(0, 1.0), KPA(1, 5.0), BAR(2, 0.1) }

/**
 * Estado CCS2 del vehículo (`resMsg.state.Vehicle`). Un campo ausente o que no se entiende es null.
 */
data class VehicleStatus(
    val updatedAt: Instant?,
    /** `DrivingReady` (raíz). */
    val engineRunning: Boolean?,
    /** `Drivetrain.Odometer`, en km. */
    val odometerKm: Double?,
    val fuel: Fuel,
    val range: DrivingRange,
    val doors: Doors,
    val windows: Windows,
    /** `Body.Hood.Open`. */
    val hoodOpen: Boolean?,
    /** `Body.Trunk.Open`. */
    val trunkOpen: Boolean?,
    /** `Body.Sunroof.Glass.Open`, solo 0/1. */
    val sunroofOpen: Boolean?,
    val lights: Lights,
    val tires: Tires,
    val battery12v: Battery12V,
    val climate: Climate,
    val warnings: Warnings,
    /** `state.Vehicle` completo, incluido lo desconocido. */
    val raw: JsonObject,
) {
    /** Todos los campos salvo `raw`, que puede llevar VIN, ubicación o ids. */
    override fun toString(): String =
        "VehicleStatus(updatedAt=$updatedAt, engineRunning=$engineRunning, odometerKm=$odometerKm, " +
            "fuel=$fuel, range=$range, doors=$doors, windows=$windows, hoodOpen=$hoodOpen, " +
            "trunkOpen=$trunkOpen, sunroofOpen=$sunroofOpen, lights=$lights, tires=$tires, " +
            "battery12v=$battery12v, climate=$climate, warnings=$warnings, raw=<omitido>)"
}

data class Fuel(val levelPercent: Int?, val lowWarning: Boolean?, val averageEconomy: FuelEconomy?)

data class FuelEconomy(val accumulated: Double?, val drive: Double?, val afterRefuel: Double?, val unitCode: Int?)

data class DrivingRange(val total: Double?, val ev: Double?, val ice: Double?, val unit: DistanceUnit?)

data class Door(val open: Boolean?, val locked: Boolean?)

data class Doors(
    val frontLeft: Door,
    val frontRight: Door,
    val rearLeft: Door,
    val rearRight: Door,
    val allLocked: Boolean?,
)

data class Windows(
    val frontLeftOpen: Boolean?,
    val frontRightOpen: Boolean?,
    val rearLeftOpen: Boolean?,
    val rearRightOpen: Boolean?,
)

data class Lights(
    val headLampSystemWarning: Boolean?,
    val lowBeamLeftWarning: Boolean?,
    val lowBeamRightWarning: Boolean?,
    val highBeamLeftWarning: Boolean?,
    val highBeamRightWarning: Boolean?,
    val stopLampLeftWarning: Boolean?,
    val stopLampRightWarning: Boolean?,
    val turnSignalFrontLeftWarning: Boolean?,
    val turnSignalFrontRightWarning: Boolean?,
    val turnSignalRearLeftWarning: Boolean?,
    val turnSignalRearRightWarning: Boolean?,
    val hazardOn: Boolean?,
)

data class Tire(val lowPressureWarning: Boolean?, val pressure: Double?)

data class Tires(
    val frontLeft: Tire,
    val frontRight: Tire,
    val rearLeft: Tire,
    val rearRight: Tire,
    val anyLowPressureWarning: Boolean?,
    val unit: PressureUnit?,
)

data class Battery12V(val percent: Int?, val autoCutPreWarning: Boolean?, val failWarning: Boolean?)

data class Climate(
    /** Numérico si `Temperature.Value` lo es (o es una cadena numérica); "OFF"/"LO"/"HI" → null. */
    val driverSetpoint: Double?,
    /** El valor tal cual como texto ("22.0", "OFF", "LO"). */
    val driverSetpointRaw: String?,
    val temperatureUnit: TemperatureUnit?,
    val outsideTemperature: Double?,
    val outsideTemperatureUnit: TemperatureUnit?,
    val blowerLevel: Int?,
    val frontDefrostOn: Boolean?,
    val rearDefrostOn: Boolean?,
    val steeringWheelHeatOn: Boolean?,
    val seatDriverCode: Int?,
    val seatPassengerCode: Int?,
    val seatRearLeftCode: Int?,
    val seatRearRightCode: Int?,
)

data class Warnings(
    val washerFluidLow: Boolean?,
    val brakeFluid: Boolean?,
    val oilLevel: Boolean?,
    val smartKeyBatteryLow: Boolean?,
)
