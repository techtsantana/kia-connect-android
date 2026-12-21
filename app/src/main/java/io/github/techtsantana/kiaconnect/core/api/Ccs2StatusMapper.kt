// Derivado de hyundai_kia_connect_api (MIT), hyundai_kia_connect_api/ApiImplType1.py y utils.py.
package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Pasa `resMsg.state.Vehicle` (CCS2) a [VehicleStatus]. Las rutas son las de
 * `_update_vehicle_properties_ccs2`, relativas a `state.Vehicle`. Nunca lanza por un dato raro:
 * lo que no se entiende queda en null y el JSON entero se conserva en [VehicleStatus.raw].
 */
internal object Ccs2StatusMapper {

    /** Zona de los datos EU sin zona propia (`Location.TimeStamp`). */
    val EU_DATA_ZONE: ZoneId = ZoneId.of("Europe/Berlin")

    private const val PRESSURE_NO_READING = 255.0
    private const val DTE_SENTINEL = 4095.0
    private const val DTE_EV_SENTINEL = 1023.0
    private const val DTE_MAX = 4094.0
    private const val SENSOR_UNRELIABLE = 1.0
    private const val COMPACT_DATE_LENGTH = 14

    fun map(state: JsonObject, locationZone: ZoneId = EU_DATA_ZONE): VehicleStatus = VehicleStatus(
        updatedAt = updatedAt(state, locationZone),
        engineRunning = state.bool("DrivingReady"),
        odometerKm = state.double("Drivetrain.Odometer"),
        fuel = fuel(state),
        range = range(state),
        doors = doors(state),
        windows = windows(state),
        hoodOpen = state.bool("Body.Hood.Open"),
        trunkOpen = state.bool("Body.Trunk.Open"),
        sunroofOpen = JsonPaths.flag(state.at("Body.Sunroof.Glass.Open")),
        lights = lights(state),
        tires = tires(state),
        battery12v = battery12v(state),
        climate = climate(state),
        warnings = warnings(state),
        notReported = notReported(state),
        raw = state,
    )

    // --- Lo que no llega (#20) -----------------------------------------------------------------

    /** Ruta de cada campo opcional, relativa a `state.Vehicle`. */
    private val FIELD_PATHS: Map<StatusField, String> = mapOf(
        StatusField.RANGE_EV to "Drivetrain.FuelSystem.DTE.EV",
        StatusField.RANGE_ICE to "Drivetrain.FuelSystem.DTE.ICE",
        StatusField.ECONOMY_ACCUMULATED to "Drivetrain.FuelSystem.AverageFuelEconomy.Accumulated",
        StatusField.ECONOMY_DRIVE to "Drivetrain.FuelSystem.AverageFuelEconomy.Drive",
        StatusField.ECONOMY_AFTER_REFUEL to "Drivetrain.FuelSystem.AverageFuelEconomy.AfterRefuel",
        StatusField.SUNROOF to "Body.Sunroof.Glass.Open",
        StatusField.TIRE_PRESSURE_FRONT_LEFT to "Chassis.Axle.Row1.Left.Tire.Pressure",
        StatusField.TIRE_PRESSURE_FRONT_RIGHT to "Chassis.Axle.Row1.Right.Tire.Pressure",
        StatusField.TIRE_PRESSURE_REAR_LEFT to "Chassis.Axle.Row2.Left.Tire.Pressure",
        StatusField.TIRE_PRESSURE_REAR_RIGHT to "Chassis.Axle.Row2.Right.Tire.Pressure",
        StatusField.BATTERY_FAIL_WARNING to "Electronics.Battery.Auxiliary.FailWarning",
        StatusField.OUTSIDE_TEMPERATURE to "Cabin.HVAC.OutsideTemperature.Value",
        StatusField.SEAT_DRIVER to "Cabin.Seat.Row1.Driver.Climate.State",
        StatusField.SEAT_PASSENGER to "Cabin.Seat.Row1.Passenger.Climate.State",
        StatusField.SEAT_REAR_LEFT to "Cabin.Seat.Row2.Left.Climate.State",
        StatusField.SEAT_REAR_RIGHT to "Cabin.Seat.Row2.Right.Climate.State",
    )

    /** Campos cuya ruta no existe o vale `JsonNull`. Un valor presente pero ilegible no cuenta. */
    private fun notReported(state: JsonObject): Set<StatusField> =
        FIELD_PATHS.filterValues { path -> state.at(path).let { it == null || it is JsonNull } }.keys.toSet()

    // --- Fecha ---------------------------------------------------------------------------------

    private fun updatedAt(state: JsonObject, locationZone: ZoneId): Instant? {
        val date = state.at("Date")
        if (date != null && date !is JsonNull) return parseCompactUtc(JsonPaths.string(date))
        // Sin Date: la hora de la ubicación, que no lleva zona. Sin ninguna de las dos, null
        // (upstream pondría "ahora", que sería un dato falso).
        return locationTimestamp(state, locationZone)
    }

    /** "20200101120000.000", "2020-01-01T12:00:00Z"... → los 14 primeros dígitos en UTC. */
    private fun parseCompactUtc(value: String?): Instant? {
        val digits = value?.filterNot { it == '-' || it == 'T' || it == ':' || it == 'Z' } ?: return null
        if (digits.length < COMPACT_DATE_LENGTH) return null
        val head = digits.take(COMPACT_DATE_LENGTH)
        if (!head.all { it in '0'..'9' }) return null
        val dateTime = localDateTime(
            year = head.substring(0, 4).toIntOrNull(),
            month = head.substring(4, 6).toIntOrNull(),
            day = head.substring(6, 8).toIntOrNull(),
            hour = head.substring(8, 10).toIntOrNull(),
            minute = head.substring(10, 12).toIntOrNull(),
            second = head.substring(12, 14).toIntOrNull(),
        )
        return dateTime?.toInstant(ZoneOffset.UTC)
    }

    private fun locationTimestamp(state: JsonObject, zone: ZoneId): Instant? {
        val stamp = state.at("Location.TimeStamp") as? JsonObject ?: return null
        val dateTime = localDateTime(
            year = stamp.int("Year"),
            month = stamp.int("Mon"),
            day = stamp.int("Day"),
            hour = stamp.int("Hour"),
            minute = stamp.int("Min"),
            second = stamp.int("Sec"),
        )
        return dateTime?.atZone(zone)?.toInstant()
    }

    private fun localDateTime(year: Int?, month: Int?, day: Int?, hour: Int?, minute: Int?, second: Int?): LocalDateTime? {
        if (year == null || month == null || day == null || hour == null || minute == null || second == null) return null
        return try {
            LocalDateTime.of(year, month, day, hour, minute, second)
        } catch (e: DateTimeException) {
            // Fecha imposible (mes 13...): se descarta sin guardar la excepción, que lleva el valor.
            null
        }
    }

    // --- Combustible y autonomía ---------------------------------------------------------------

    private fun fuel(state: JsonObject): Fuel {
        val economy = state.at("Drivetrain.FuelSystem.AverageFuelEconomy") as? JsonObject
        return Fuel(
            levelPercent = state.int("Drivetrain.FuelSystem.FuelLevel"),
            lowWarning = state.bool("Drivetrain.FuelSystem.LowFuelWarning"),
            averageEconomy = economy?.let {
                FuelEconomy(
                    accumulated = it.double("Accumulated"),
                    drive = it.double("Drive"),
                    afterRefuel = it.double("AfterRefuel"),
                    unitCode = it.int("Unit"),
                )
            },
        )
    }

    private fun range(state: JsonObject): DrivingRange {
        val unit = when (state.int("Drivetrain.FuelSystem.DTE.Unit")) {
            1 -> DistanceUnit.KM
            2, 3 -> DistanceUnit.MILES
            else -> null
        }
        val total = if (unit == null) null else refineDte(state.double("Drivetrain.FuelSystem.DTE.Total"), DTE_SENTINEL)
        val known = total != null
        return DrivingRange(
            total = total,
            ev = if (known) refineDte(state.double("Drivetrain.FuelSystem.DTE.EV"), DTE_EV_SENTINEL) else null,
            ice = if (known) refineDte(state.double("Drivetrain.FuelSystem.DTE.ICE"), DTE_SENTINEL) else null,
            unit = unit,
        )
    }

    /** `refine_dte_distance`: el centinela de 12 bits o un valor fuera de 0..4094 es «sin dato». */
    private fun refineDte(value: Double?, sentinel: Double): Double? {
        if (value == null || value == sentinel || value == DTE_SENTINEL) return null
        if (value < 0.0 || value > DTE_MAX) return null
        return value
    }

    // --- Carrocería ----------------------------------------------------------------------------

    private fun doors(state: JsonObject): Doors {
        fun door(seat: String) = Door(
            open = state.bool("Cabin.Door.$seat.Open"),
            // 0/false = cerrada con llave.
            locked = state.bool("Cabin.Door.$seat.Lock")?.not(),
        )
        val frontLeft = door("Row1.Driver")
        val frontRight = door("Row1.Passenger")
        val rearLeft = door("Row2.Left")
        val rearRight = door("Row2.Right")
        val locks = listOf(frontLeft.locked, frontRight.locked, rearLeft.locked, rearRight.locked)
        return Doors(
            frontLeft = frontLeft,
            frontRight = frontRight,
            rearLeft = rearLeft,
            rearRight = rearRight,
            allLocked = when {
                locks.any { it == false } -> false
                locks.any { it == null } -> null
                else -> true
            },
        )
    }

    private fun windows(state: JsonObject): Windows {
        // window_is_open: abierta del todo (Open) o entreabierta (OpenLevel > 0); null si faltan los dos.
        fun isOpen(seat: String): Boolean? {
            val open = state.bool("Cabin.Window.$seat.Open")
            val level = state.bool("Cabin.Window.$seat.OpenLevel")
            if (open == null && level == null) return null
            return open == true || level == true
        }
        return Windows(
            frontLeftOpen = isOpen("Row1.Driver"),
            frontRightOpen = isOpen("Row1.Passenger"),
            rearLeftOpen = isOpen("Row2.Left"),
            rearRightOpen = isOpen("Row2.Right"),
        )
    }

    private fun lights(state: JsonObject) = Lights(
        headLampSystemWarning = state.bool("Body.Lights.Front.HeadLamp.SystemWarning"),
        lowBeamLeftWarning = state.bool("Body.Lights.Front.Left.Low.Warning"),
        lowBeamRightWarning = state.bool("Body.Lights.Front.Right.Low.Warning"),
        highBeamLeftWarning = state.bool("Body.Lights.Front.Left.High.Warning"),
        highBeamRightWarning = state.bool("Body.Lights.Front.Right.High.Warning"),
        stopLampLeftWarning = state.bool("Body.Lights.Rear.Left.StopLamp.Warning"),
        stopLampRightWarning = state.bool("Body.Lights.Rear.Right.StopLamp.Warning"),
        turnSignalFrontLeftWarning = state.bool("Body.Lights.Front.Left.TurnSignal.Warning"),
        turnSignalFrontRightWarning = state.bool("Body.Lights.Front.Right.TurnSignal.Warning"),
        turnSignalRearLeftWarning = state.bool("Body.Lights.Rear.Left.TurnSignal.Warning"),
        turnSignalRearRightWarning = state.bool("Body.Lights.Rear.Right.TurnSignal.Warning"),
        hazardOn = state.bool("Body.Lights.Hazard.Alert"),
    )

    // --- Neumáticos ----------------------------------------------------------------------------

    private fun tires(state: JsonObject): Tires {
        val unitCode = state.int("Chassis.Axle.Tire.PressureUnit")
        // Un código fuera de 0/1/2 (p. ej. 3, TPMS indirecto) anula las presiones.
        val unit = PressureUnit.entries.firstOrNull { it.code == unitCode }
        fun tire(wheel: String) = Tire(
            lowPressureWarning = state.bool("Chassis.Axle.$wheel.Tire.PressureLow"),
            pressure = pressure(state.double("Chassis.Axle.$wheel.Tire.Pressure"), unit),
        )
        return Tires(
            frontLeft = tire("Row1.Left"),
            frontRight = tire("Row1.Right"),
            rearLeft = tire("Row2.Left"),
            rearRight = tire("Row2.Right"),
            anyLowPressureWarning = state.bool("Chassis.Axle.Tire.PressureLow"),
            unit = unit,
            pressureUnitCode = unitCode,
        )
    }

    /** `pressure_or_none` + escala de la unidad, redondeado a un decimal. 255 = sin lectura. */
    private fun pressure(raw: Double?, unit: PressureUnit?): Double? {
        if (raw == null || unit == null || raw == PRESSURE_NO_READING) return null
        return Math.round(raw * unit.scale * 10.0) / 10.0
    }

    // --- 12 V, clima y avisos ------------------------------------------------------------------

    private fun battery12v(state: JsonObject): Battery12V {
        // normalize_battery_soc: sensor poco fiable, ausente o fuera de 0..100 → null; si no, trunca.
        val reliability = state.double("Electronics.Battery.SensorReliability")
        val level = state.double("Electronics.Battery.Level")
        val percent = if (reliability == SENSOR_UNRELIABLE || level == null || level < 0.0 || level > 100.0) {
            null
        } else {
            JsonPaths.truncatedInt(state.at("Electronics.Battery.Level"))
        }
        return Battery12V(
            percent = percent,
            autoCutPreWarning = state.bool("Electronics.AutoCut.BatteryPreWarning"),
            failWarning = state.bool("Electronics.Battery.Auxiliary.FailWarning"),
        )
    }

    private fun climate(state: JsonObject): Climate {
        val setpoint = state.at("Cabin.HVAC.Row1.Driver.Temperature.Value")
        return Climate(
            driverSetpoint = JsonPaths.double(setpoint),
            driverSetpointRaw = JsonPaths.string(setpoint),
            temperatureUnit = temperatureUnit(state.int("Cabin.HVAC.Row1.Driver.Temperature.Unit")),
            outsideTemperature = state.double("Cabin.HVAC.OutsideTemperature.Value"),
            outsideTemperatureUnit = temperatureUnit(state.int("Cabin.HVAC.OutsideTemperature.Unit")),
            blowerLevel = state.int("Cabin.HVAC.Row1.Driver.Blower.SpeedLevel"),
            frontDefrostOn = JsonPaths.onOffState(state.at("Body.Windshield.Front.Defog.State")),
            rearDefrostOn = JsonPaths.onOffState(state.at("Body.Windshield.Rear.Defog.State")),
            steeringWheelHeatOn = JsonPaths.onOffState(state.at("Cabin.SteeringWheel.Heat.State")),
            seatDriverCode = state.int("Cabin.Seat.Row1.Driver.Climate.State"),
            seatPassengerCode = state.int("Cabin.Seat.Row1.Passenger.Climate.State"),
            seatRearLeftCode = state.int("Cabin.Seat.Row2.Left.Climate.State"),
            seatRearRightCode = state.int("Cabin.Seat.Row2.Right.Climate.State"),
        )
    }

    private fun temperatureUnit(code: Int?): TemperatureUnit? = when (code) {
        0 -> TemperatureUnit.CELSIUS
        1 -> TemperatureUnit.FAHRENHEIT
        else -> null
    }

    private fun warnings(state: JsonObject) = Warnings(
        washerFluidLow = state.bool("Body.Windshield.Front.WasherFluid.LevelLow"),
        brakeFluid = state.bool("Chassis.Brake.Fluid.Warning"),
        oilLevel = state.bool("Drivetrain.InternalCombustionEngine.OilLevelWarning"),
        smartKeyBatteryLow = state.bool("Electronics.FOB.LowBattery"),
    )

    // --- Atajos sobre JsonPaths ----------------------------------------------------------------

    private fun JsonObject.at(dotted: String): JsonElement? = JsonPaths.path(this, dotted)

    private fun JsonObject.bool(dotted: String): Boolean? = JsonPaths.bool(at(dotted))

    private fun JsonObject.int(dotted: String): Int? = JsonPaths.int(at(dotted))

    private fun JsonObject.double(dotted: String): Double? = JsonPaths.double(at(dotted))
}
