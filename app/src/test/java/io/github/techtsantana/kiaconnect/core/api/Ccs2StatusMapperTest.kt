package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class Ccs2StatusMapperTest {

    private fun status(fixture: String): VehicleStatus {
        val result = KiaResponseParser.parseCarStatus(Fixtures.read(fixture))
        assertTrue("se esperaba Success en $fixture", result is ApiResult.Success)
        return (result as ApiResult.Success).value
    }

    private fun state(json: String): JsonObject = Json.parseToJsonElement(json) as JsonObject

    private fun assertNear(expected: Double, actual: Double?) {
        assertTrue("se esperaba un número", actual != null)
        assertEquals(expected, actual!!, 1e-9)
    }

    @Test
    fun hevFixtureMapsAllBlocks() {
        val s = status("carstatus_latest_hev.json")

        // Date gana a Location.TimeStamp (que en la fixture es otra hora).
        assertEquals(Instant.parse("2020-01-01T12:00:00Z"), s.updatedAt)
        assertEquals(false, s.engineRunning)
        assertNear(12345.6, s.odometerKm)

        assertEquals(80, s.fuel.levelPercent)
        assertEquals(false, s.fuel.lowWarning)
        assertEquals(FuelEconomy(5.2, 4.8, 5.0, 1), s.fuel.averageEconomy)

        assertEquals(DrivingRange(600.0, null, null, DistanceUnit.KM), s.range)

        assertEquals(90, s.battery12v.percent)
        assertEquals(false, s.battery12v.autoCutPreWarning)
        assertEquals(false, s.battery12v.failWarning)

        assertEquals(false, s.hoodOpen)
        assertEquals(false, s.trunkOpen)
        assertEquals(false, s.sunroofOpen)

        val closedAndLocked = Door(open = false, locked = true)
        assertEquals(closedAndLocked, s.doors.frontLeft)
        assertEquals(closedAndLocked, s.doors.frontRight)
        assertEquals(closedAndLocked, s.doors.rearLeft)
        assertEquals(closedAndLocked, s.doors.rearRight)
        assertEquals(true, s.doors.allLocked)

        assertEquals(false, s.windows.frontLeftOpen)
        assertEquals(true, s.windows.frontRightOpen) // Open 0, OpenLevel 2: entreabierta
        assertEquals(false, s.windows.rearLeftOpen)
        assertEquals(false, s.windows.rearRightOpen)

        assertEquals(PressureUnit.BAR, s.tires.unit)
        assertNear(2.4, s.tires.frontLeft.pressure)
        assertNear(2.5, s.tires.frontRight.pressure)
        assertNear(2.6, s.tires.rearLeft.pressure)
        assertNear(2.7, s.tires.rearRight.pressure)
        assertEquals(false, s.tires.frontLeft.lowPressureWarning)
        assertEquals(false, s.tires.anyLowPressureWarning)

        assertNull(s.climate.driverSetpoint)
        assertEquals("OFF", s.climate.driverSetpointRaw)
        assertEquals(TemperatureUnit.CELSIUS, s.climate.temperatureUnit)
        assertNear(15.0, s.climate.outsideTemperature)
        assertEquals(TemperatureUnit.CELSIUS, s.climate.outsideTemperatureUnit)
        assertEquals(3, s.climate.blowerLevel)
        assertEquals(false, s.climate.frontDefrostOn)
        assertEquals(true, s.climate.rearDefrostOn)
        assertEquals(false, s.climate.steeringWheelHeatOn)
        assertEquals(2, s.climate.seatDriverCode)
        assertEquals(0, s.climate.seatPassengerCode)
        assertEquals(0, s.climate.seatRearLeftCode)
        assertEquals(0, s.climate.seatRearRightCode)

        val noWarning = false
        assertEquals(
            Lights(
                noWarning, noWarning, noWarning, noWarning, noWarning, noWarning,
                noWarning, noWarning, noWarning, noWarning, noWarning, noWarning,
            ),
            s.lights,
        )
        assertEquals(Warnings(false, false, false, false), s.warnings)
    }

    @Test
    fun iceFixtureHandlesBooleanLocksAndNumericSetpoint() {
        val s = status("carstatus_latest_ice.json")

        assertEquals(Instant.parse("2020-01-01T12:00:00Z"), s.updatedAt)
        assertEquals(true, s.doors.frontLeft.locked)
        assertEquals(true, s.doors.frontRight.locked)
        assertEquals(true, s.doors.rearLeft.locked)
        assertEquals(false, s.doors.rearRight.locked)
        assertEquals(false, s.doors.rearRight.open)
        assertEquals(false, s.doors.allLocked)

        assertNear(21.5, s.climate.driverSetpoint)
        assertEquals("21.5", s.climate.driverSetpointRaw)

        assertEquals(PressureUnit.PSI, s.tires.unit)
        assertNear(28.0, s.tires.rearRight.pressure)
        assertEquals(true, s.tires.rearRight.lowPressureWarning)
        assertEquals(true, s.tires.anyLowPressureWarning)
        assertEquals(75, s.battery12v.percent) // 75.6 trunca a 75
        assertEquals(true, s.battery12v.autoCutPreWarning)
        assertEquals(Warnings(true, false, true, true), s.warnings)
        assertEquals(true, s.lights.stopLampRightWarning)
        assertEquals(false, s.lights.stopLampLeftWarning)
        assertEquals(false, s.engineRunning)
        assertEquals(DrivingRange(420.0, null, null, DistanceUnit.KM), s.range)
    }

    @Test
    fun sentinelsBecomeNull() {
        val s = status("carstatus_latest_sentinels.json")

        assertEquals(PressureUnit.BAR, s.tires.unit)
        assertNull(s.tires.frontLeft.pressure)
        assertNull(s.tires.frontRight.pressure)
        assertNull(s.tires.rearLeft.pressure)
        assertNull(s.tires.rearRight.pressure)

        assertNull(s.range.total)
        assertNull(s.range.ev)
        assertNull(s.range.ice)
        assertEquals(DistanceUnit.KM, s.range.unit)

        assertNull(s.battery12v.percent)
        assertNull(s.sunroofOpen)
        assertEquals(false, s.climate.frontDefrostOn)
        assertNull(s.climate.driverSetpoint)
        assertEquals("LO", s.climate.driverSetpointRaw)
    }

    @Test
    fun fallsBackToLocationTimestampInBerlin() {
        val s = status("carstatus_latest_sentinels.json")
        // 2020-07-01 12:00 en Europe/Berlin (CEST, UTC+2).
        assertEquals(Instant.parse("2020-07-01T10:00:00Z"), s.updatedAt)

        // Sin Date ni Location.TimeStamp: null, no «ahora».
        assertNull(Ccs2StatusMapper.map(state("""{"Location":{"GeoCoord":{"Latitude":0.0}}}""")).updatedAt)
        // Date ilegible: null, sin excepción.
        assertNull(Ccs2StatusMapper.map(state("""{"Date":"20201399999999"}""")).updatedAt)
        assertNull(Ccs2StatusMapper.map(state("""{"Date":"OFF"}""")).updatedAt)
        // Formato ISO también vale.
        assertEquals(
            Instant.parse("2020-01-01T12:00:00Z"),
            Ccs2StatusMapper.map(state("""{"Date":"2020-01-01T12:00:00Z"}""")).updatedAt,
        )
    }

    @Test
    fun unknownPressureUnitNullsPressures() {
        val tires = """"Row1":{"Left":{"Tire":{"Pressure":30}}}"""
        val unknownUnit = Ccs2StatusMapper.map(state("""{"Chassis":{"Axle":{"Tire":{"PressureUnit":3},$tires}}}"""))
        assertNull(unknownUnit.tires.unit)
        assertNull(unknownUnit.tires.frontLeft.pressure)

        // La misma lectura con una unidad conocida sí sale.
        val psi = Ccs2StatusMapper.map(state("""{"Chassis":{"Axle":{"Tire":{"PressureUnit":0},$tires}}}"""))
        assertEquals(PressureUnit.PSI, psi.tires.unit)
        assertNear(30.0, psi.tires.frontLeft.pressure)
        val kpa = Ccs2StatusMapper.map(state("""{"Chassis":{"Axle":{"Tire":{"PressureUnit":1},$tires}}}"""))
        assertNear(150.0, kpa.tires.frontLeft.pressure)
    }

    @Test
    fun unreliable12vSensorIsNull() {
        val unreliable = Ccs2StatusMapper.map(state("""{"Electronics":{"Battery":{"Level":80,"SensorReliability":1}}}"""))
        assertNull(unreliable.battery12v.percent)

        val reliable = Ccs2StatusMapper.map(state("""{"Electronics":{"Battery":{"Level":80,"SensorReliability":0}}}"""))
        assertEquals(80, reliable.battery12v.percent)
        val noReliability = Ccs2StatusMapper.map(state("""{"Electronics":{"Battery":{"Level":80}}}"""))
        assertEquals(80, noReliability.battery12v.percent)
        val negative = Ccs2StatusMapper.map(state("""{"Electronics":{"Battery":{"Level":-1}}}"""))
        assertNull(negative.battery12v.percent)
    }

    @Test
    fun emptyStateGivesAllNullAndNoException() {
        val s = status("carstatus_latest_minimal.json")
        val noDoor = Door(null, null)
        val noTire = Tire(null, null)
        val expected = VehicleStatus(
            updatedAt = null,
            engineRunning = null,
            odometerKm = null,
            fuel = Fuel(null, null, null),
            range = DrivingRange(null, null, null, null),
            doors = Doors(noDoor, noDoor, noDoor, noDoor, null),
            windows = Windows(null, null, null, null, null, null, null, null),
            hoodOpen = null,
            trunkOpen = null,
            sunroofOpen = null,
            lights = Lights(null, null, null, null, null, null, null, null, null, null, null, null),
            tires = Tires(noTire, noTire, noTire, noTire, null, null, pressureUnitCode = null),
            battery12v = Battery12V(null, null, null),
            climate = Climate(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
            ),
            warnings = Warnings(null, null, null, null),
            drivingState = DrivingState(null, null, null, null, null, null),
            unusedFields = UnusedFields(emptyMap(), hidden = 0, truncated = false),
            notReported = StatusField.entries.toSet(),
            raw = JsonObject(emptyMap()),
        )
        assertEquals(expected, s)
    }

    /** CA1 y CA14 de #20. */
    @Test
    fun noCcs2FixtureReportsMissingFields() {
        val s = status("carstatus_latest_no_ccs2.json")

        val expected = setOf(
            StatusField.RANGE_EV, StatusField.RANGE_ICE,
            StatusField.ECONOMY_ACCUMULATED, StatusField.ECONOMY_DRIVE, StatusField.ECONOMY_AFTER_REFUEL,
            StatusField.SUNROOF,
            StatusField.TIRE_PRESSURE_FRONT_LEFT, StatusField.TIRE_PRESSURE_FRONT_RIGHT,
            StatusField.TIRE_PRESSURE_REAR_LEFT, StatusField.TIRE_PRESSURE_REAR_RIGHT,
            StatusField.BATTERY_FAIL_WARNING,
            StatusField.OUTSIDE_TEMPERATURE,
        ) + NEW_FIELDS
        assertEquals(expected, s.notReported)
        // Lo que sí llega se sigue leyendo.
        assertEquals(35, s.fuel.levelPercent)
        assertEquals(DrivingRange(420.0, null, null, DistanceUnit.KM), s.range)
        assertEquals(2, s.climate.seatDriverCode)

        val text = s.toString()
        val list = Regex("""notReported=\[([^\]]*)]""").find(text)?.groupValues?.get(1)
        assertTrue("notReported en el toString", list != null)
        val names = list!!.split(", ").toSet()
        assertEquals(expected.map { it.name }.toSet(), names)
        assertTrue(names.all { name -> StatusField.entries.any { it.name == name } })
        assertTrue(text.endsWith("raw=<omitido>)"))
        assertTrue(text.contains("fuel=Fuel(levelPercent=35"))
    }

    /** CA2 de #20. */
    @Test
    fun fullFixturesReportOnlyMissingRanges() {
        for (fixture in listOf("carstatus_latest_hev.json", "carstatus_latest_ice.json")) {
            assertEquals(fixture, setOf(StatusField.RANGE_EV, StatusField.RANGE_ICE), status(fixture).notReported)
        }
    }

    /** CA3 de #20: una clave con `null` cuenta como «no llega». */
    @Test
    fun jsonNullCountsAsNotReported() {
        val s = Ccs2StatusMapper.map(state("""{"Cabin":{"HVAC":{"OutsideTemperature":{"Value":null}}}}"""))
        assertTrue(StatusField.OUTSIDE_TEMPERATURE in s.notReported)
        assertNull(s.climate.outsideTemperature)
    }

    /** CA3 de #20: una clave presente con un valor que no se entiende no está en `notReported`. */
    @Test
    fun unreadableValueIsReported() {
        val s = Ccs2StatusMapper.map(state("""{"Cabin":{"HVAC":{"OutsideTemperature":{"Value":"abc"}}}}"""))
        assertTrue(StatusField.OUTSIDE_TEMPERATURE !in s.notReported)
        assertNull(s.climate.outsideTemperature)

        val sentinels = status("carstatus_latest_sentinels.json")
        assertTrue(StatusField.TIRE_PRESSURE_FRONT_LEFT !in sentinels.notReported)
        assertTrue(StatusField.RANGE_EV !in sentinels.notReported)
        assertTrue(StatusField.SUNROOF !in sentinels.notReported)
    }

    /** CA4 de #20. */
    @Test
    fun pressureUnitCodeIsKept() {
        val indirect = status("carstatus_latest_no_ccs2.json")
        assertNull(indirect.tires.unit)
        assertEquals(3, indirect.tires.pressureUnitCode)

        val bar = status("carstatus_latest_hev.json")
        assertEquals(PressureUnit.BAR, bar.tires.unit)
        assertEquals(2, bar.tires.pressureUnitCode)
    }

    @Test
    fun rangeKeepsEvAndIceWhenPresent() {
        val s = Ccs2StatusMapper.map(
            state("""{"Drivetrain":{"FuelSystem":{"DTE":{"Total":500,"Unit":2,"EV":40,"ICE":460}}}}"""),
        )
        assertEquals(DrivingRange(500.0, 40.0, 460.0, DistanceUnit.MILES), s.range)

        val noUnit = Ccs2StatusMapper.map(state("""{"Drivetrain":{"FuelSystem":{"DTE":{"Total":500,"Unit":0,"EV":40}}}}"""))
        assertEquals(DrivingRange(null, null, null, null), noUnit.range)
    }

    /** CA3 de #36: los nueve campos nuevos, y el nivel de cada ventanilla. */
    @Test
    fun newFieldsAreMapped() {
        val hev = status("carstatus_latest_hev.json")
        assertEquals(DrivingState(0, 1, "Eco", accessoryOn = false, ignition3On = true, sleepModeOn = false), hev.drivingState)
        assertEquals(false, hev.climate.windshieldHeatOn)
        assertEquals(true, hev.climate.airCleaningIndicatorOn)
        assertEquals(2, hev.climate.steeringWheelHeatStep)
        assertNull(hev.windows.frontLeftLevel)
        assertEquals(2, hev.windows.frontRightLevel)

        // Booleanos donde otros mandan números.
        val ice = status("carstatus_latest_ice.json")
        assertEquals(DrivingState(3, 0, "Normal", accessoryOn = true, ignition3On = false, sleepModeOn = true), ice.drivingState)
        assertEquals(true, ice.climate.windshieldHeatOn)
        assertEquals(false, ice.climate.airCleaningIndicatorOn)
        assertEquals(0, ice.climate.steeringWheelHeatStep)
        assertNull(ice.windows.frontRightLevel)

        // Con la ventanilla abierta del todo, el nivel sobra.
        val open = Ccs2StatusMapper.map(state("""{"Cabin":{"Window":{"Row2":{"Left":{"Open":1,"OpenLevel":3}}}}}"""))
        assertEquals(true, open.windows.rearLeftOpen)
        assertNull(open.windows.rearLeftLevel)

        for (part in listOf(hev.drivingState, hev.windows, hev.climate)) {
            assertEquals("${part::class.simpleName}(<redactado>)", part.toString())
        }
        assertTrue(hev.toString().endsWith("raw=<omitido>)"))
        assertTrue(hev.toString().contains("drivingState=DrivingState(<redactado>)"))
    }

    /** CA4 de #36: sin clave o con `null` no llegan; con un valor ilegible llegan, pero sin lectura. */
    @Test
    fun newFieldsMissingOrUnreadable() {
        for (value in listOf(null, "null")) {
            val s = if (value == null) Ccs2StatusMapper.map(state("{}")) else Ccs2StatusMapper.map(newFields(value))
            assertTrue("valor $value", s.notReported.containsAll(NEW_FIELDS))
            assertNoNewValues(s)
        }

        val weird = Ccs2StatusMapper.map(newFields("\"¿raro? 2020\""))
        assertTrue(weird.notReported.none { it in NEW_FIELDS })
        assertNoNewValues(weird)

        // Un 2 no es ni encendido ni apagado en los campos de 0/1.
        val two = Ccs2StatusMapper.map(newFields("2"))
        assertTrue(two.notReported.none { it in NEW_FIELDS })
        val driving = two.drivingState
        for (flag in listOf(driving.accessoryOn, driving.ignition3On, driving.sleepModeOn) +
            listOf(two.climate.windshieldHeatOn, two.climate.airCleaningIndicatorOn)) {
            assertNull(flag)
        }
        assertEquals(2, driving.gearCode)
        assertEquals("2", driving.drivingMode)
    }

    /** El modo de conducción solo pasa si es un nombre corto o un código de hasta tres cifras. */
    @Test
    fun drivingModeIsCleaned() {
        assertEquals("Eco", DrivingState.cleanMode(" Eco "))
        assertEquals("Sport+", DrivingState.cleanMode("Sport+"))
        assertEquals("12", DrivingState.cleanMode("12"))
        for (bad in listOf(null, "", "1234", "a".repeat(17), "Eco\nX", "¿Eco?", "a@b.c")) {
            assertNull(DrivingState.cleanMode(bad))
        }

        // En el estado: texto o número; un booleano llega, pero sin lectura.
        fun mode(value: String) = Ccs2StatusMapper.map(only("Chassis.DrivingMode.State", value))
        assertEquals("Eco", mode("\"Eco\"").drivingState.drivingMode)
        assertEquals("3", mode("3").drivingState.drivingMode)
        for (bad in listOf("true", "false", "{}", "[1]")) {
            assertNull(bad, mode(bad).drivingState.drivingMode)
            assertTrue(bad, StatusField.DRIVING_MODE !in mode(bad).notReported)
        }
    }

    /** Cada dato de #36 sale de su ruta: con una sola encendida, solo cambia el suyo. */
    @Test
    fun newFieldsAreNotCrossed() {
        val none = DrivingState(null, null, null, null, null, null)
        fun driving(path: String) = Ccs2StatusMapper.map(only(path, "1")).drivingState
        assertEquals(none.copy(gearCode = 1), driving("Drivetrain.Transmission.GearPosition"))
        assertEquals(none.copy(parkingPositionCode = 1), driving("Drivetrain.Transmission.ParkingPosition"))
        assertEquals(none.copy(drivingMode = "1"), driving("Chassis.DrivingMode.State"))
        assertEquals(none.copy(accessoryOn = true), driving("Electronics.PowerSupply.Accessory"))
        assertEquals(none.copy(ignition3On = true), driving("Electronics.PowerSupply.Ignition3"))
        assertEquals(none.copy(sleepModeOn = true), driving("RemoteControl.SleepMode"))

        fun climate(path: String) = Ccs2StatusMapper.map(only(path, "1")).climate
            .let { listOf(it.windshieldHeatOn, it.airCleaningIndicatorOn, it.steeringWheelHeatStep) }
        assertEquals(listOf(true, null, null), climate("Body.Windshield.Front.Heat.State"))
        assertEquals(listOf(null, true, null), climate("Cabin.HVAC.Vent.AirCleaning.Indicator"))
        assertEquals(listOf(null, null, 1), climate("Cabin.SteeringWheel.Heat.RemoteControl.Step"))

        val seats = listOf("Row1.Driver", "Row1.Passenger", "Row2.Left", "Row2.Right")
        for ((index, seat) in seats.withIndex()) {
            val windows = Ccs2StatusMapper.map(only("Cabin.Window.$seat.OpenLevel", "3")).windows
            val open = listOf(windows.frontLeftOpen, windows.frontRightOpen, windows.rearLeftOpen, windows.rearRightOpen)
            val levels = listOf(windows.frontLeftLevel, windows.frontRightLevel, windows.rearLeftLevel, windows.rearRightLevel)
            assertEquals(seat, seats.indices.map { if (it == index) true else null }, open)
            assertEquals(seat, seats.indices.map { if (it == index) 3 else null }, levels)
        }
    }

    /** Cada campo opcional mira su propia ruta: si solo llega esa, es el único que no falta. */
    @Test
    fun everyOptionalFieldChecksItsOwnPath() {
        assertEquals(StatusField.entries.toSet(), OPTIONAL_PATHS.keys)
        for ((field, path) in OPTIONAL_PATHS) {
            val missing = Ccs2StatusMapper.map(only(path, "1")).notReported
            assertEquals(path, StatusField.entries.toSet() - field, missing)
        }
    }

    /** Consumo sin ninguna de sus cuatro hojas: null, aunque llegue el objeto vacío. */
    @Test
    fun economyNeedsOneLeaf() {
        fun economy(json: String) =
            Ccs2StatusMapper.map(state("""{"Drivetrain":{"FuelSystem":{"AverageFuelEconomy":$json}}}""")).fuel.averageEconomy
        assertNull(economy("{}"))
        assertNull(economy("""{"Other":1}"""))
        assertEquals(FuelEconomy(null, null, null, 1), economy("""{"Unit":1}"""))
    }

    /** Un estado con [value] en [path] y nada más. */
    private fun only(path: String, value: String): JsonObject =
        state(path.split('.').foldRight(value) { key, inner -> "{\"$key\":$inner}" })

    /** Un estado con las nueve rutas nuevas y el mismo [value] en todas. */
    private fun newFields(value: String): JsonObject = state(
        """{"Drivetrain":{"Transmission":{"GearPosition":$value,"ParkingPosition":$value}},""" +
            """"Chassis":{"DrivingMode":{"State":$value}},""" +
            """"Electronics":{"PowerSupply":{"Accessory":$value,"Ignition3":$value}},""" +
            """"RemoteControl":{"SleepMode":$value},""" +
            """"Body":{"Windshield":{"Front":{"Heat":{"State":$value}}}},""" +
            """"Cabin":{"HVAC":{"Vent":{"AirCleaning":{"Indicator":$value}}},""" +
            """"SteeringWheel":{"Heat":{"RemoteControl":{"Step":$value}}}}}""",
    )

    private fun assertNoNewValues(s: VehicleStatus) {
        assertEquals(DrivingState(null, null, null, null, null, null), s.drivingState)
        assertNull(s.climate.windshieldHeatOn)
        assertNull(s.climate.airCleaningIndicatorOn)
        assertNull(s.climate.steeringWheelHeatStep)
    }

    private companion object {
        /** Escritas aquí a mano, sin [StatusPath], para que un cruce en el código se note. */
        val OPTIONAL_PATHS = mapOf(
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
            StatusField.GEAR_POSITION to "Drivetrain.Transmission.GearPosition",
            StatusField.PARKING_POSITION to "Drivetrain.Transmission.ParkingPosition",
            StatusField.DRIVING_MODE to "Chassis.DrivingMode.State",
            StatusField.ACCESSORY_POWER to "Electronics.PowerSupply.Accessory",
            StatusField.IGNITION3_POWER to "Electronics.PowerSupply.Ignition3",
            StatusField.SLEEP_MODE to "RemoteControl.SleepMode",
            StatusField.WINDSHIELD_HEAT to "Body.Windshield.Front.Heat.State",
            StatusField.AIR_CLEANING to "Cabin.HVAC.Vent.AirCleaning.Indicator",
            StatusField.STEERING_WHEEL_HEAT_STEP to "Cabin.SteeringWheel.Heat.RemoteControl.Step",
        )

        /** Los campos opcionales de #36. */
        val NEW_FIELDS = setOf(
            StatusField.GEAR_POSITION, StatusField.PARKING_POSITION, StatusField.DRIVING_MODE,
            StatusField.ACCESSORY_POWER, StatusField.IGNITION3_POWER, StatusField.SLEEP_MODE,
            StatusField.WINDSHIELD_HEAT, StatusField.AIR_CLEANING, StatusField.STEERING_WHEEL_HEAT_STEP,
        )
    }
}
