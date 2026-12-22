// Derivado de hyundai_kia_connect_api (MIT), hyundai_kia_connect_api/ApiImplType1.py.
package io.github.techtsantana.kiaconnect.core.api

/**
 * Lista única de las rutas del estado que usa la app (#36), relativas a `state.Vehicle`. `Ccs2StatusMapper` solo puede
 * leer rutas de aquí, y `UnusedFields` da por no usada cualquier otra: una ruta nueva se añade aquí y deja de salir en
 * «Campos sin interpretar». Solo hojas, nunca un objeto (`StatusPathTest`).
 */
internal enum class StatusPath(val path: String) {
    // Fecha, listo para conducir y odómetro
    DATE("Date"),
    LOCATION_YEAR("Location.TimeStamp.Year"),
    LOCATION_MONTH("Location.TimeStamp.Mon"),
    LOCATION_DAY("Location.TimeStamp.Day"),
    LOCATION_HOUR("Location.TimeStamp.Hour"),
    LOCATION_MINUTE("Location.TimeStamp.Min"),
    LOCATION_SECOND("Location.TimeStamp.Sec"),
    DRIVING_READY("DrivingReady"),
    ODOMETER("Drivetrain.Odometer"),

    // Marcha, modo y alimentación (#36)
    GEAR_POSITION("Drivetrain.Transmission.GearPosition"),
    PARKING_POSITION("Drivetrain.Transmission.ParkingPosition"),
    DRIVING_MODE("Chassis.DrivingMode.State"),
    ACCESSORY_POWER("Electronics.PowerSupply.Accessory"),
    IGNITION3_POWER("Electronics.PowerSupply.Ignition3"),
    SLEEP_MODE("RemoteControl.SleepMode"),

    // Combustible y autonomía
    FUEL_LEVEL("Drivetrain.FuelSystem.FuelLevel"),
    LOW_FUEL_WARNING("Drivetrain.FuelSystem.LowFuelWarning"),
    ECONOMY_ACCUMULATED("Drivetrain.FuelSystem.AverageFuelEconomy.Accumulated"),
    ECONOMY_DRIVE("Drivetrain.FuelSystem.AverageFuelEconomy.Drive"),
    ECONOMY_AFTER_REFUEL("Drivetrain.FuelSystem.AverageFuelEconomy.AfterRefuel"),
    ECONOMY_UNIT("Drivetrain.FuelSystem.AverageFuelEconomy.Unit"),
    DTE_TOTAL("Drivetrain.FuelSystem.DTE.Total"),
    DTE_EV("Drivetrain.FuelSystem.DTE.EV"),
    DTE_ICE("Drivetrain.FuelSystem.DTE.ICE"),
    DTE_UNIT("Drivetrain.FuelSystem.DTE.Unit"),

    // Carrocería
    HOOD_OPEN("Body.Hood.Open"),
    TRUNK_OPEN("Body.Trunk.Open"),
    SUNROOF_OPEN("Body.Sunroof.Glass.Open"),
    DOOR_FRONT_LEFT_OPEN("Cabin.Door.Row1.Driver.Open"),
    DOOR_FRONT_LEFT_LOCK("Cabin.Door.Row1.Driver.Lock"),
    DOOR_FRONT_RIGHT_OPEN("Cabin.Door.Row1.Passenger.Open"),
    DOOR_FRONT_RIGHT_LOCK("Cabin.Door.Row1.Passenger.Lock"),
    DOOR_REAR_LEFT_OPEN("Cabin.Door.Row2.Left.Open"),
    DOOR_REAR_LEFT_LOCK("Cabin.Door.Row2.Left.Lock"),
    DOOR_REAR_RIGHT_OPEN("Cabin.Door.Row2.Right.Open"),
    DOOR_REAR_RIGHT_LOCK("Cabin.Door.Row2.Right.Lock"),
    WINDOW_FRONT_LEFT_OPEN("Cabin.Window.Row1.Driver.Open"),
    WINDOW_FRONT_LEFT_LEVEL("Cabin.Window.Row1.Driver.OpenLevel"),
    WINDOW_FRONT_RIGHT_OPEN("Cabin.Window.Row1.Passenger.Open"),
    WINDOW_FRONT_RIGHT_LEVEL("Cabin.Window.Row1.Passenger.OpenLevel"),
    WINDOW_REAR_LEFT_OPEN("Cabin.Window.Row2.Left.Open"),
    WINDOW_REAR_LEFT_LEVEL("Cabin.Window.Row2.Left.OpenLevel"),
    WINDOW_REAR_RIGHT_OPEN("Cabin.Window.Row2.Right.Open"),
    WINDOW_REAR_RIGHT_LEVEL("Cabin.Window.Row2.Right.OpenLevel"),

    // Luces
    HEAD_LAMP_SYSTEM_WARNING("Body.Lights.Front.HeadLamp.SystemWarning"),
    LOW_BEAM_LEFT_WARNING("Body.Lights.Front.Left.Low.Warning"),
    LOW_BEAM_RIGHT_WARNING("Body.Lights.Front.Right.Low.Warning"),
    HIGH_BEAM_LEFT_WARNING("Body.Lights.Front.Left.High.Warning"),
    HIGH_BEAM_RIGHT_WARNING("Body.Lights.Front.Right.High.Warning"),
    STOP_LAMP_LEFT_WARNING("Body.Lights.Rear.Left.StopLamp.Warning"),
    STOP_LAMP_RIGHT_WARNING("Body.Lights.Rear.Right.StopLamp.Warning"),
    TURN_SIGNAL_FRONT_LEFT_WARNING("Body.Lights.Front.Left.TurnSignal.Warning"),
    TURN_SIGNAL_FRONT_RIGHT_WARNING("Body.Lights.Front.Right.TurnSignal.Warning"),
    TURN_SIGNAL_REAR_LEFT_WARNING("Body.Lights.Rear.Left.TurnSignal.Warning"),
    TURN_SIGNAL_REAR_RIGHT_WARNING("Body.Lights.Rear.Right.TurnSignal.Warning"),
    HAZARD_ALERT("Body.Lights.Hazard.Alert"),

    // Neumáticos
    TIRE_FRONT_LEFT_LOW("Chassis.Axle.Row1.Left.Tire.PressureLow"),
    TIRE_FRONT_LEFT_PRESSURE("Chassis.Axle.Row1.Left.Tire.Pressure"),
    TIRE_FRONT_RIGHT_LOW("Chassis.Axle.Row1.Right.Tire.PressureLow"),
    TIRE_FRONT_RIGHT_PRESSURE("Chassis.Axle.Row1.Right.Tire.Pressure"),
    TIRE_REAR_LEFT_LOW("Chassis.Axle.Row2.Left.Tire.PressureLow"),
    TIRE_REAR_LEFT_PRESSURE("Chassis.Axle.Row2.Left.Tire.Pressure"),
    TIRE_REAR_RIGHT_LOW("Chassis.Axle.Row2.Right.Tire.PressureLow"),
    TIRE_REAR_RIGHT_PRESSURE("Chassis.Axle.Row2.Right.Tire.Pressure"),
    TIRE_ANY_LOW("Chassis.Axle.Tire.PressureLow"),
    TIRE_PRESSURE_UNIT("Chassis.Axle.Tire.PressureUnit"),

    // Batería de 12 V
    BATTERY_LEVEL("Electronics.Battery.Level"),
    BATTERY_SENSOR_RELIABILITY("Electronics.Battery.SensorReliability"),
    BATTERY_FAIL_WARNING("Electronics.Battery.Auxiliary.FailWarning"),
    BATTERY_AUTO_CUT_WARNING("Electronics.AutoCut.BatteryPreWarning"),

    // Clima
    DRIVER_TEMPERATURE("Cabin.HVAC.Row1.Driver.Temperature.Value"),
    DRIVER_TEMPERATURE_UNIT("Cabin.HVAC.Row1.Driver.Temperature.Unit"),
    OUTSIDE_TEMPERATURE("Cabin.HVAC.OutsideTemperature.Value"),
    OUTSIDE_TEMPERATURE_UNIT("Cabin.HVAC.OutsideTemperature.Unit"),
    BLOWER_LEVEL("Cabin.HVAC.Row1.Driver.Blower.SpeedLevel"),
    FRONT_DEFOG("Body.Windshield.Front.Defog.State"),
    REAR_DEFOG("Body.Windshield.Rear.Defog.State"),
    STEERING_WHEEL_HEAT("Cabin.SteeringWheel.Heat.State"),
    SEAT_DRIVER("Cabin.Seat.Row1.Driver.Climate.State"),
    SEAT_PASSENGER("Cabin.Seat.Row1.Passenger.Climate.State"),
    SEAT_REAR_LEFT("Cabin.Seat.Row2.Left.Climate.State"),
    SEAT_REAR_RIGHT("Cabin.Seat.Row2.Right.Climate.State"),
    WINDSHIELD_HEAT("Body.Windshield.Front.Heat.State"),
    AIR_CLEANING("Cabin.HVAC.Vent.AirCleaning.Indicator"),
    STEERING_WHEEL_HEAT_STEP("Cabin.SteeringWheel.Heat.RemoteControl.Step"),

    // Avisos
    WASHER_FLUID_LOW("Body.Windshield.Front.WasherFluid.LevelLow"),
    BRAKE_FLUID_WARNING("Chassis.Brake.Fluid.Warning"),
    OIL_LEVEL_WARNING("Drivetrain.InternalCombustionEngine.OilLevelWarning"),
    KEY_BATTERY_LOW("Electronics.FOB.LowBattery"),
}
