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
 * `_update_vehicle_properties_ccs2`, relativas a `state.Vehicle`, y están todas en [StatusPath] (#36). Nunca lanza por
 * un dato raro: lo que no se entiende queda en null y el JSON entero se conserva en [VehicleStatus.raw].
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
        engineRunning = state.bool(StatusPath.DRIVING_READY),
        odometerKm = state.double(StatusPath.ODOMETER),
        fuel = fuel(state),
        range = range(state),
        doors = doors(state),
        windows = windows(state),
        hoodOpen = state.bool(StatusPath.HOOD_OPEN),
        trunkOpen = state.bool(StatusPath.TRUNK_OPEN),
        sunroofOpen = state.flag(StatusPath.SUNROOF_OPEN),
        lights = lights(state),
        tires = tires(state),
        battery12v = battery12v(state),
        climate = climate(state),
        warnings = warnings(state),
        drivingState = drivingState(state),
        unusedFields = UnusedFields.of(state),
        notReported = notReported(state),
        raw = state,
    )

    // --- Lo que no llega (#20) -----------------------------------------------------------------

    /** Ruta de cada campo opcional, relativa a `state.Vehicle`. */
    private val FIELD_PATHS: Map<StatusField, StatusPath> = mapOf(
        StatusField.RANGE_EV to StatusPath.DTE_EV,
        StatusField.RANGE_ICE to StatusPath.DTE_ICE,
        StatusField.ECONOMY_ACCUMULATED to StatusPath.ECONOMY_ACCUMULATED,
        StatusField.ECONOMY_DRIVE to StatusPath.ECONOMY_DRIVE,
        StatusField.ECONOMY_AFTER_REFUEL to StatusPath.ECONOMY_AFTER_REFUEL,
        StatusField.SUNROOF to StatusPath.SUNROOF_OPEN,
        StatusField.TIRE_PRESSURE_FRONT_LEFT to StatusPath.TIRE_FRONT_LEFT_PRESSURE,
        StatusField.TIRE_PRESSURE_FRONT_RIGHT to StatusPath.TIRE_FRONT_RIGHT_PRESSURE,
        StatusField.TIRE_PRESSURE_REAR_LEFT to StatusPath.TIRE_REAR_LEFT_PRESSURE,
        StatusField.TIRE_PRESSURE_REAR_RIGHT to StatusPath.TIRE_REAR_RIGHT_PRESSURE,
        StatusField.BATTERY_FAIL_WARNING to StatusPath.BATTERY_FAIL_WARNING,
        StatusField.OUTSIDE_TEMPERATURE to StatusPath.OUTSIDE_TEMPERATURE,
        StatusField.SEAT_DRIVER to StatusPath.SEAT_DRIVER,
        StatusField.SEAT_PASSENGER to StatusPath.SEAT_PASSENGER,
        StatusField.SEAT_REAR_LEFT to StatusPath.SEAT_REAR_LEFT,
        StatusField.SEAT_REAR_RIGHT to StatusPath.SEAT_REAR_RIGHT,
        StatusField.GEAR_POSITION to StatusPath.GEAR_POSITION,
        StatusField.PARKING_POSITION to StatusPath.PARKING_POSITION,
        StatusField.DRIVING_MODE to StatusPath.DRIVING_MODE,
        StatusField.ACCESSORY_POWER to StatusPath.ACCESSORY_POWER,
        StatusField.IGNITION3_POWER to StatusPath.IGNITION3_POWER,
        StatusField.SLEEP_MODE to StatusPath.SLEEP_MODE,
        StatusField.WINDSHIELD_HEAT to StatusPath.WINDSHIELD_HEAT,
        StatusField.AIR_CLEANING to StatusPath.AIR_CLEANING,
        StatusField.STEERING_WHEEL_HEAT_STEP to StatusPath.STEERING_WHEEL_HEAT_STEP,
    )

    /** Campos cuya ruta no existe o vale `JsonNull`. Un valor presente pero ilegible no cuenta. */
    private fun notReported(state: JsonObject): Set<StatusField> =
        FIELD_PATHS.filterValues { path -> !state.reports(path) }.keys.toSet()

    // --- Fecha ---------------------------------------------------------------------------------

    private fun updatedAt(state: JsonObject, locationZone: ZoneId): Instant? {
        val date = state.at(StatusPath.DATE)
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
        val dateTime = localDateTime(
            year = state.int(StatusPath.LOCATION_YEAR),
            month = state.int(StatusPath.LOCATION_MONTH),
            day = state.int(StatusPath.LOCATION_DAY),
            hour = state.int(StatusPath.LOCATION_HOUR),
            minute = state.int(StatusPath.LOCATION_MINUTE),
            second = state.int(StatusPath.LOCATION_SECOND),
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

    private val ECONOMY_PATHS = listOf(
        StatusPath.ECONOMY_ACCUMULATED,
        StatusPath.ECONOMY_DRIVE,
        StatusPath.ECONOMY_AFTER_REFUEL,
        StatusPath.ECONOMY_UNIT,
    )

    private fun fuel(state: JsonObject): Fuel = Fuel(
        levelPercent = state.int(StatusPath.FUEL_LEVEL),
        lowWarning = state.bool(StatusPath.LOW_FUEL_WARNING),
        averageEconomy = fuelEconomy(state),
    )

    /** null si no llega ninguna de sus cuatro hojas. */
    private fun fuelEconomy(state: JsonObject): FuelEconomy? {
        if (ECONOMY_PATHS.none { state.reports(it) }) return null
        return FuelEconomy(
            accumulated = state.double(StatusPath.ECONOMY_ACCUMULATED),
            drive = state.double(StatusPath.ECONOMY_DRIVE),
            afterRefuel = state.double(StatusPath.ECONOMY_AFTER_REFUEL),
            unitCode = state.int(StatusPath.ECONOMY_UNIT),
        )
    }

    private fun range(state: JsonObject): DrivingRange {
        val unit = when (state.int(StatusPath.DTE_UNIT)) {
            1 -> DistanceUnit.KM
            2, 3 -> DistanceUnit.MILES
            else -> null
        }
        val total = if (unit == null) null else refineDte(state.double(StatusPath.DTE_TOTAL), DTE_SENTINEL)
        val known = total != null
        return DrivingRange(
            total = total,
            ev = if (known) refineDte(state.double(StatusPath.DTE_EV), DTE_EV_SENTINEL) else null,
            ice = if (known) refineDte(state.double(StatusPath.DTE_ICE), DTE_SENTINEL) else null,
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
        fun door(open: StatusPath, lock: StatusPath) = Door(
            open = state.bool(open),
            // 0/false = cerrada con llave.
            locked = state.bool(lock)?.not(),
        )
        val frontLeft = door(StatusPath.DOOR_FRONT_LEFT_OPEN, StatusPath.DOOR_FRONT_LEFT_LOCK)
        val frontRight = door(StatusPath.DOOR_FRONT_RIGHT_OPEN, StatusPath.DOOR_FRONT_RIGHT_LOCK)
        val rearLeft = door(StatusPath.DOOR_REAR_LEFT_OPEN, StatusPath.DOOR_REAR_LEFT_LOCK)
        val rearRight = door(StatusPath.DOOR_REAR_RIGHT_OPEN, StatusPath.DOOR_REAR_RIGHT_LOCK)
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
        fun isOpen(openPath: StatusPath, levelPath: StatusPath): Boolean? {
            val open = state.bool(openPath)
            val level = state.bool(levelPath)
            if (open == null && level == null) return null
            return open == true || level == true
        }
        fun level(openPath: StatusPath, levelPath: StatusPath): Int? =
            state.int(levelPath)?.takeIf { it > 0 && state.bool(openPath) != true }
        return Windows(
            frontLeftOpen = isOpen(StatusPath.WINDOW_FRONT_LEFT_OPEN, StatusPath.WINDOW_FRONT_LEFT_LEVEL),
            frontRightOpen = isOpen(StatusPath.WINDOW_FRONT_RIGHT_OPEN, StatusPath.WINDOW_FRONT_RIGHT_LEVEL),
            rearLeftOpen = isOpen(StatusPath.WINDOW_REAR_LEFT_OPEN, StatusPath.WINDOW_REAR_LEFT_LEVEL),
            rearRightOpen = isOpen(StatusPath.WINDOW_REAR_RIGHT_OPEN, StatusPath.WINDOW_REAR_RIGHT_LEVEL),
            frontLeftLevel = level(StatusPath.WINDOW_FRONT_LEFT_OPEN, StatusPath.WINDOW_FRONT_LEFT_LEVEL),
            frontRightLevel = level(StatusPath.WINDOW_FRONT_RIGHT_OPEN, StatusPath.WINDOW_FRONT_RIGHT_LEVEL),
            rearLeftLevel = level(StatusPath.WINDOW_REAR_LEFT_OPEN, StatusPath.WINDOW_REAR_LEFT_LEVEL),
            rearRightLevel = level(StatusPath.WINDOW_REAR_RIGHT_OPEN, StatusPath.WINDOW_REAR_RIGHT_LEVEL),
        )
    }

    private fun lights(state: JsonObject) = Lights(
        headLampSystemWarning = state.bool(StatusPath.HEAD_LAMP_SYSTEM_WARNING),
        lowBeamLeftWarning = state.bool(StatusPath.LOW_BEAM_LEFT_WARNING),
        lowBeamRightWarning = state.bool(StatusPath.LOW_BEAM_RIGHT_WARNING),
        highBeamLeftWarning = state.bool(StatusPath.HIGH_BEAM_LEFT_WARNING),
        highBeamRightWarning = state.bool(StatusPath.HIGH_BEAM_RIGHT_WARNING),
        stopLampLeftWarning = state.bool(StatusPath.STOP_LAMP_LEFT_WARNING),
        stopLampRightWarning = state.bool(StatusPath.STOP_LAMP_RIGHT_WARNING),
        turnSignalFrontLeftWarning = state.bool(StatusPath.TURN_SIGNAL_FRONT_LEFT_WARNING),
        turnSignalFrontRightWarning = state.bool(StatusPath.TURN_SIGNAL_FRONT_RIGHT_WARNING),
        turnSignalRearLeftWarning = state.bool(StatusPath.TURN_SIGNAL_REAR_LEFT_WARNING),
        turnSignalRearRightWarning = state.bool(StatusPath.TURN_SIGNAL_REAR_RIGHT_WARNING),
        hazardOn = state.bool(StatusPath.HAZARD_ALERT),
    )

    // --- Neumáticos ----------------------------------------------------------------------------

    private fun tires(state: JsonObject): Tires {
        val unitCode = state.int(StatusPath.TIRE_PRESSURE_UNIT)
        // Un código fuera de 0/1/2 (p. ej. 3, TPMS indirecto) anula las presiones.
        val unit = PressureUnit.entries.firstOrNull { it.code == unitCode }
        fun tire(lowPath: StatusPath, pressurePath: StatusPath) = Tire(
            lowPressureWarning = state.bool(lowPath),
            pressure = pressure(state.double(pressurePath), unit),
        )
        return Tires(
            frontLeft = tire(StatusPath.TIRE_FRONT_LEFT_LOW, StatusPath.TIRE_FRONT_LEFT_PRESSURE),
            frontRight = tire(StatusPath.TIRE_FRONT_RIGHT_LOW, StatusPath.TIRE_FRONT_RIGHT_PRESSURE),
            rearLeft = tire(StatusPath.TIRE_REAR_LEFT_LOW, StatusPath.TIRE_REAR_LEFT_PRESSURE),
            rearRight = tire(StatusPath.TIRE_REAR_RIGHT_LOW, StatusPath.TIRE_REAR_RIGHT_PRESSURE),
            anyLowPressureWarning = state.bool(StatusPath.TIRE_ANY_LOW),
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
        val reliability = state.double(StatusPath.BATTERY_SENSOR_RELIABILITY)
        val levelElement = state.at(StatusPath.BATTERY_LEVEL)
        val level = JsonPaths.double(levelElement)
        val percent = if (reliability == SENSOR_UNRELIABLE || level == null || level < 0.0 || level > 100.0) {
            null
        } else {
            JsonPaths.truncatedInt(levelElement)
        }
        return Battery12V(
            percent = percent,
            autoCutPreWarning = state.bool(StatusPath.BATTERY_AUTO_CUT_WARNING),
            failWarning = state.bool(StatusPath.BATTERY_FAIL_WARNING),
        )
    }

    private fun climate(state: JsonObject): Climate {
        val setpoint = state.at(StatusPath.DRIVER_TEMPERATURE)
        return Climate(
            driverSetpoint = JsonPaths.double(setpoint),
            driverSetpointRaw = JsonPaths.string(setpoint),
            temperatureUnit = temperatureUnit(state.int(StatusPath.DRIVER_TEMPERATURE_UNIT)),
            outsideTemperature = state.double(StatusPath.OUTSIDE_TEMPERATURE),
            outsideTemperatureUnit = temperatureUnit(state.int(StatusPath.OUTSIDE_TEMPERATURE_UNIT)),
            blowerLevel = state.int(StatusPath.BLOWER_LEVEL),
            frontDefrostOn = JsonPaths.onOffState(state.at(StatusPath.FRONT_DEFOG)),
            rearDefrostOn = JsonPaths.onOffState(state.at(StatusPath.REAR_DEFOG)),
            steeringWheelHeatOn = JsonPaths.onOffState(state.at(StatusPath.STEERING_WHEEL_HEAT)),
            seatDriverCode = state.int(StatusPath.SEAT_DRIVER),
            seatPassengerCode = state.int(StatusPath.SEAT_PASSENGER),
            seatRearLeftCode = state.int(StatusPath.SEAT_REAR_LEFT),
            seatRearRightCode = state.int(StatusPath.SEAT_REAR_RIGHT),
            windshieldHeatOn = state.flag(StatusPath.WINDSHIELD_HEAT),
            airCleaningIndicatorOn = state.flag(StatusPath.AIR_CLEANING),
            steeringWheelHeatStep = state.int(StatusPath.STEERING_WHEEL_HEAT_STEP),
        )
    }

    private fun temperatureUnit(code: Int?): TemperatureUnit? = when (code) {
        0 -> TemperatureUnit.CELSIUS
        1 -> TemperatureUnit.FAHRENHEIT
        else -> null
    }

    private fun warnings(state: JsonObject) = Warnings(
        washerFluidLow = state.bool(StatusPath.WASHER_FLUID_LOW),
        brakeFluid = state.bool(StatusPath.BRAKE_FLUID_WARNING),
        oilLevel = state.bool(StatusPath.OIL_LEVEL_WARNING),
        smartKeyBatteryLow = state.bool(StatusPath.KEY_BATTERY_LOW),
    )

    // --- Marcha y alimentación (#36) -----------------------------------------------------------

    private fun drivingState(state: JsonObject) = DrivingState(
        gearCode = state.code(StatusPath.GEAR_POSITION),
        parkingPositionCode = state.code(StatusPath.PARKING_POSITION),
        drivingMode = DrivingState.cleanMode(JsonPaths.textOrNumber(state.at(StatusPath.DRIVING_MODE))),
        accessoryOn = state.flag(StatusPath.ACCESSORY_POWER),
        ignition3On = state.flag(StatusPath.IGNITION3_POWER),
        sleepModeOn = state.flag(StatusPath.SLEEP_MODE),
    )

    // --- Atajos sobre JsonPaths ----------------------------------------------------------------

    // Solo aceptan StatusPath: leer una ruta que no esté en la lista no compila, y StatusPathTest cierra los atajos.

    private fun JsonObject.at(path: StatusPath): JsonElement? = JsonPaths.path(this, path.path)

    /** Si la ruta existe y no vale `JsonNull`. */
    private fun JsonObject.reports(path: StatusPath): Boolean = at(path).let { it != null && it !is JsonNull }

    private fun JsonObject.bool(path: StatusPath): Boolean? = JsonPaths.bool(at(path))

    /** Solo 0/1; cualquier otro valor, null. */
    private fun JsonObject.flag(path: StatusPath): Boolean? = JsonPaths.flag(at(path))

    /** Un código sin tabla: el entero, o un booleano como 0/1 (`int_or_none` de upstream). */
    private fun JsonObject.code(path: StatusPath): Int? = int(path) ?: flag(path)?.let { if (it) 1 else 0 }

    private fun JsonObject.int(path: StatusPath): Int? = JsonPaths.int(at(path))

    private fun JsonObject.double(path: StatusPath): Double? = JsonPaths.double(at(path))
}
