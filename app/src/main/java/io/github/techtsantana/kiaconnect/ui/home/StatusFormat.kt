package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.Climate
import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import io.github.techtsantana.kiaconnect.core.api.Door
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.FuelEconomyUnit
import io.github.techtsantana.kiaconnect.core.api.PressureUnit
import io.github.techtsantana.kiaconnect.core.api.SeatClimate
import io.github.techtsantana.kiaconnect.core.api.StatusField
import io.github.techtsantana.kiaconnect.core.api.TemperatureUnit
import io.github.techtsantana.kiaconnect.core.api.Tire
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Una fila «etiqueta: valor» ya formateada. `toString` no imprime el valor (S7). */
data class InfoRow(val label: String, val value: String, val warning: Boolean = false) {
    override fun toString(): String = "InfoRow(label=$label, value=<redactado>)"
}

/**
 * Un bloque con título y, en los de «Estado», su [kind] (#21). [note]: texto fijo que va bajo el título (#36). `toString`:
 * título, tipo y número de filas (S7).
 */
data class InfoBlock(val title: String, val rows: List<InfoRow>, val kind: BlockKind? = null, val note: String? = null) {
    override fun toString(): String = "InfoBlock(title=$title, kind=$kind, rows=${rows.size})"
}

/** Qué bloque de «Estado» es (#21): elige su icono y su tarjeta en Inicio. */
enum class BlockKind { ENERGY, LOCKS, LIGHTS, TIRES, BATTERY_12V, CLIMATE, WARNINGS, DRIVING, UNAVAILABLE }

/**
 * Textos del estado del coche (#9). Kotlin puro, con literales en español y la zona por parámetro, para probarlo en
 * JVM. Un dato que llega pero no se entiende (null) sale como [NO_READING], nunca como un número inventado. Lo que el
 * coche no envía (`VehicleStatus.notReported`) o no aplica a su motor sale de su bloque y va al bloque final
 * [UNAVAILABLE_TITLE] (#20).
 */
object StatusFormat {
    const val NO_READING = "sin lectura"
    const val UNKNOWN_TIME = "Hora del dato desconocida"
    const val NOT_SENT = "No lo envía este coche"
    const val NOT_APPLICABLE = "No aplica a este motor"
    const val NO_WHEEL_SENSOR = "Este coche no la mide (sin sensor en cada rueda)"
    const val UNAVAILABLE_TITLE = "No disponible en este coche"

    /** Nota fija de «Marcha y alimentación» (#36): esos datos no sirven como garantía de seguridad. */
    const val DRIVING_NOTE = "Es lo último que envió el coche y puede ser antiguo. No sirve para saber si está frenado, " +
        "inmovilizado o apagado. La app no tiene el dato del freno de estacionamiento, y los códigos no tienen una tabla " +
        "conocida."

    /**
     * Bloques en este orden: combustible, cierres, luces, neumáticos, 12 V, clima y avisos; y, solo si tienen filas,
     * «Marcha y alimentación» (#36) y [UNAVAILABLE_TITLE] con lo que no llega o no aplica a [engine].
     */
    fun blocks(status: VehicleStatus, engine: EngineType = EngineType.UNKNOWN): List<InfoBlock> {
        val unavailable = Unavailable(status.notReported)
        val blocks = listOfNotNull(
            energy(status, engine, unavailable),
            locks(status, unavailable),
            lights(status),
            tires(status, unavailable),
            battery(status, unavailable),
            climate(status, unavailable),
            warnings(status),
            driving(status, unavailable),
        )
        if (unavailable.rows.isEmpty()) return blocks
        return blocks + InfoBlock(UNAVAILABLE_TITLE, unavailable.rows.toList(), BlockKind.UNAVAILABLE)
    }

    /** «19/12/2026 10:32 (hace 2 h)», o [UNKNOWN_TIME]. */
    fun dataTime(updatedAt: Instant?, nowMillis: Long, zone: ZoneId): String {
        if (updatedAt == null) return UNKNOWN_TIME
        return "${dateTime(updatedAt.toEpochMilli(), zone)} (${age(updatedAt.toEpochMilli(), nowMillis)})"
    }

    /** «hace 5 min», «hace 3 h», «hace 2 días»; menos de un minuto o en el futuro → «ahora». */
    fun age(fromMillis: Long, nowMillis: Long): String {
        val elapsed = nowMillis - fromMillis
        if (elapsed < MINUTE) return "ahora"
        if (elapsed < HOUR) return "hace ${elapsed / MINUTE} min"
        if (elapsed < DAY) return "hace ${elapsed / HOUR} h"
        val days = elapsed / DAY
        return if (days == 1L) "hace 1 día" else "hace $days días"
    }

    fun source(source: StatusSource): String = when (source) {
        StatusSource.SERVER_CACHE -> "Fuente: caché del servidor de Kia (no despierta el coche)"
        StatusSource.FORCED -> "Fuente: lectura forzada (se despertó el coche)"
    }

    /** Las filas que salen de su bloque hacia [UNAVAILABLE_TITLE], en el orden en que aparecen. */
    private class Unavailable(private val notReported: Set<StatusField>) {
        val rows = mutableListOf<InfoRow>()

        fun add(label: String, reason: String) {
            rows += InfoRow(label, reason)
        }

        /** La fila de [build]; si [field] no llega, null y su etiqueta pasa a «No disponible» con [NOT_SENT]. */
        fun row(field: StatusField, build: () -> InfoRow): InfoRow? {
            val row = build()
            if (field !in notReported) return row
            add(row.label, NOT_SENT)
            return null
        }

        fun reported(field: StatusField): Boolean = field !in notReported
    }

    private fun energy(status: VehicleStatus, engine: EngineType, unavailable: Unavailable): InfoBlock {
        val unit = status.range.unit
        return InfoBlock(
            "Combustible, autonomía y odómetro",
            listOfNotNull(
                InfoRow("Combustible", percent(status.fuel.levelPercent), status.fuel.lowWarning == true),
                InfoRow("Aviso de combustible bajo", yesNo(status.fuel.lowWarning), status.fuel.lowWarning == true),
                InfoRow("Autonomía total", distance(status.range.total, unit)),
                evRange(status, engine, unavailable),
                iceRange(status, engine, unavailable),
                InfoRow("Odómetro", status.odometerKm?.let { "${number(it)} km" } ?: NO_READING),
            ) + economyRows(status, unavailable) + InfoRow("Listo para conducir", yesNo(status.engineRunning)),
            BlockKind.ENERGY,
        )
    }

    /** Los consumos medios que envía el coche (#37), los mismos de «Estado»; vacía si no envía ninguno. */
    internal fun economy(status: VehicleStatus): List<InfoRow> = economyRows(status, Unavailable(status.notReported))

    private fun economyRows(status: VehicleStatus, unavailable: Unavailable): List<InfoRow> {
        val economy = status.fuel.averageEconomy
        val unit = economy?.unitCode
        return listOfNotNull(
            unavailable.row(StatusField.ECONOMY_ACCUMULATED) {
                InfoRow("Consumo medio acumulado", economyText(economy?.accumulated, unit))
            },
            unavailable.row(StatusField.ECONOMY_DRIVE) {
                InfoRow("Consumo medio del trayecto", economyText(economy?.drive, unit))
            },
            unavailable.row(StatusField.ECONOMY_AFTER_REFUEL) {
                InfoRow("Consumo medio desde el repostaje", economyText(economy?.afterRefuel, unit))
            },
        )
    }

    /** EV: la autonomía total; HEV e ICE: no aplica; PHEV y motor desconocido: `DTE.EV` si llega. */
    private fun evRange(status: VehicleStatus, engine: EngineType, unavailable: Unavailable): InfoRow? = when (engine) {
        EngineType.EV -> InfoRow(LABEL_RANGE_EV, distance(status.range.total, status.range.unit))
        EngineType.HEV, EngineType.ICE -> {
            unavailable.add(LABEL_RANGE_EV, NOT_APPLICABLE)
            null
        }
        EngineType.PHEV, EngineType.UNKNOWN -> unavailable.row(StatusField.RANGE_EV) {
            InfoRow(LABEL_RANGE_EV, distance(status.range.ev, status.range.unit))
        }
    }

    /** EV, HEV e ICE: no aplica; PHEV y motor desconocido: `DTE.ICE` si llega. */
    private fun iceRange(status: VehicleStatus, engine: EngineType, unavailable: Unavailable): InfoRow? = when (engine) {
        EngineType.EV, EngineType.HEV, EngineType.ICE -> {
            unavailable.add(LABEL_RANGE_ICE, NOT_APPLICABLE)
            null
        }
        EngineType.PHEV, EngineType.UNKNOWN -> unavailable.row(StatusField.RANGE_ICE) {
            InfoRow(LABEL_RANGE_ICE, distance(status.range.ice, status.range.unit))
        }
    }

    private fun locks(status: VehicleStatus, unavailable: Unavailable): InfoBlock {
        val doors = status.doors
        val windows = status.windows
        return InfoBlock(
            "Cierres",
            listOfNotNull(
                InfoRow("Todas las puertas con llave", yesNo(doors.allLocked), doors.allLocked == false),
                doorRow("Puerta delantera izquierda", doors.frontLeft),
                doorRow("Puerta delantera derecha", doors.frontRight),
                doorRow("Puerta trasera izquierda", doors.rearLeft),
                doorRow("Puerta trasera derecha", doors.rearRight),
                windowRow("Ventana delantera izquierda", windows.frontLeftOpen, windows.frontLeftLevel),
                windowRow("Ventana delantera derecha", windows.frontRightOpen, windows.frontRightLevel),
                windowRow("Ventana trasera izquierda", windows.rearLeftOpen, windows.rearLeftLevel),
                windowRow("Ventana trasera derecha", windows.rearRightOpen, windows.rearRightLevel),
                openRow("Capó", status.hoodOpen),
                openRow("Maletero", status.trunkOpen),
                unavailable.row(StatusField.SUNROOF) { openRow("Techo solar", status.sunroofOpen) },
            ),
            BlockKind.LOCKS,
        )
    }

    private fun lights(status: VehicleStatus): InfoBlock {
        val lights = status.lights
        return InfoBlock(
            "Luces",
            listOf(
                warningRow("Sistema de faros", lights.headLampSystemWarning),
                warningRow("Luz de cruce izquierda", lights.lowBeamLeftWarning),
                warningRow("Luz de cruce derecha", lights.lowBeamRightWarning),
                warningRow("Luz larga izquierda", lights.highBeamLeftWarning),
                warningRow("Luz larga derecha", lights.highBeamRightWarning),
                warningRow("Luz de freno izquierda", lights.stopLampLeftWarning),
                warningRow("Luz de freno derecha", lights.stopLampRightWarning),
                warningRow("Intermitente delantero izquierdo", lights.turnSignalFrontLeftWarning),
                warningRow("Intermitente delantero derecho", lights.turnSignalFrontRightWarning),
                warningRow("Intermitente trasero izquierdo", lights.turnSignalRearLeftWarning),
                warningRow("Intermitente trasero derecho", lights.turnSignalRearRightWarning),
                InfoRow("Luces de emergencia", onOff(lights.hazardOn, "Encendidas", "Apagadas")),
            ),
            BlockKind.LIGHTS,
        )
    }

    /**
     * Con unidad conocida y al menos una presión que llega, como en #9. Si no, cada rueda solo muestra su aviso y
     * «Presión de cada rueda» va a «No disponible» ([NO_WHEEL_SENSOR] si llega un código de unidad que no es de
     * presión, p. ej. 3; si no, [NOT_SENT]).
     */
    private fun tires(status: VehicleStatus, unavailable: Unavailable): InfoBlock {
        val tires = status.tires
        val pressuresAvailable = tires.unit != null && TIRE_PRESSURE_FIELDS.any { unavailable.reported(it) }
        val wheels = listOf(
            "Delantero izquierdo" to tires.frontLeft,
            "Delantero derecho" to tires.frontRight,
            "Trasero izquierdo" to tires.rearLeft,
            "Trasero derecho" to tires.rearRight,
        )
        val wheelRows = if (pressuresAvailable) {
            wheels.map { (label, tire) -> tireRow(label, tire, tires.unit) }
        } else {
            val reason = if (tires.pressureUnitCode != null && tires.unit == null) NO_WHEEL_SENSOR else NOT_SENT
            unavailable.add("Presión de cada rueda", reason)
            wheels.map { (label, tire) -> lowPressureRow(label, tire) }
        }
        return InfoBlock(
            "Neumáticos",
            wheelRows + warningRow("Aviso de presión baja", tires.anyLowPressureWarning),
            BlockKind.TIRES,
        )
    }

    private fun battery(status: VehicleStatus, unavailable: Unavailable): InfoBlock {
        val battery = status.battery12v
        return InfoBlock(
            "Batería de 12 V",
            listOfNotNull(
                InfoRow("Nivel", percent(battery.percent)),
                warningRow("Aviso de corte automático", battery.autoCutPreWarning),
                unavailable.row(StatusField.BATTERY_FAIL_WARNING) { warningRow("Aviso de fallo", battery.failWarning) },
            ),
            BlockKind.BATTERY_12V,
        )
    }

    private fun climate(status: VehicleStatus, unavailable: Unavailable): InfoBlock {
        val climate = status.climate
        val setpoint = setpoint(climate)
        return InfoBlock(
            "Clima",
            listOfNotNull(
                InfoRow("Temperatura fijada", setpoint),
                unavailable.row(StatusField.OUTSIDE_TEMPERATURE) {
                    InfoRow(
                        "Temperatura exterior",
                        climate.outsideTemperature?.let { temperature(it, climate.outsideTemperatureUnit) } ?: NO_READING,
                    )
                },
                InfoRow("Ventilador", climate.blowerLevel?.let { "nivel $it" } ?: NO_READING),
                InfoRow("Desempañado delantero", onOff(climate.frontDefrostOn, "Encendido", "Apagado")),
                InfoRow("Desempañado trasero", onOff(climate.rearDefrostOn, "Encendido", "Apagado")),
                InfoRow("Volante calefactado", onOff(climate.steeringWheelHeatOn, "Encendido", "Apagado")),
                unavailable.row(StatusField.STEERING_WHEEL_HEAT_STEP) {
                    InfoRow("Nivel del volante en el clima remoto", climate.steeringWheelHeatStep?.let { "nivel $it" } ?: NO_READING)
                },
                unavailable.row(StatusField.WINDSHIELD_HEAT) {
                    InfoRow("Parabrisas térmico", onOff(climate.windshieldHeatOn, "Encendido", "Apagado"))
                },
                unavailable.row(StatusField.AIR_CLEANING) {
                    InfoRow("Indicador del purificador de aire", onOff(climate.airCleaningIndicatorOn, "Encendido", "Apagado"))
                },
                unavailable.row(StatusField.SEAT_DRIVER) { InfoRow("Asiento del conductor", seat(climate.seatDriverCode)) },
                unavailable.row(StatusField.SEAT_PASSENGER) {
                    InfoRow("Asiento del acompañante", seat(climate.seatPassengerCode))
                },
                unavailable.row(StatusField.SEAT_REAR_LEFT) {
                    InfoRow("Asiento trasero izquierdo", seat(climate.seatRearLeftCode))
                },
                unavailable.row(StatusField.SEAT_REAR_RIGHT) {
                    InfoRow("Asiento trasero derecho", seat(climate.seatRearRightCode))
                },
            ),
            BlockKind.CLIMATE,
        )
    }

    /** La temperatura fijada con su unidad, «Apagado», «Mínima (LO)»… o [NO_READING]. También la usa Inicio (#21). */
    internal fun setpoint(climate: Climate): String =
        climate.driverSetpoint?.let { temperature(it, climate.temperatureUnit) }
            ?: climate.driverSetpointRaw?.let(::setpointWord)
            ?: NO_READING

    private fun warnings(status: VehicleStatus): InfoBlock {
        val warnings = status.warnings
        return InfoBlock(
            "Avisos",
            listOf(
                warningRow("Líquido limpiaparabrisas bajo", warnings.washerFluidLow),
                warningRow("Líquido de frenos", warnings.brakeFluid),
                warningRow("Nivel de aceite", warnings.oilLevel),
                warningRow("Pila de la llave baja", warnings.smartKeyBatteryLow),
            ),
            BlockKind.WARNINGS,
        )
    }

    /**
     * «Marcha y alimentación» (#36), o null si no llega nada. Ninguna fila lleva aviso: son códigos sin tabla y líneas de
     * alimentación, no el estado de seguridad del coche ([DRIVING_NOTE]).
     */
    private fun driving(status: VehicleStatus, unavailable: Unavailable): InfoBlock? {
        val driving = status.drivingState
        val rows = listOfNotNull(
            unavailable.row(StatusField.GEAR_POSITION) { InfoRow("Marcha", codeText(driving.gearCode)) },
            unavailable.row(StatusField.PARKING_POSITION) {
                InfoRow("Posición de aparcamiento de la transmisión", codeText(driving.parkingPositionCode))
            },
            unavailable.row(StatusField.DRIVING_MODE) { InfoRow("Modo de conducción", drivingMode(driving.drivingMode)) },
            unavailable.row(StatusField.ACCESSORY_POWER) {
                InfoRow("Alimentación de accesorios", onOff(driving.accessoryOn, "Encendida", "Apagada"))
            },
            unavailable.row(StatusField.IGNITION3_POWER) {
                InfoRow("Alimentación IGN3", onOff(driving.ignition3On, "Encendida", "Apagada"))
            },
            unavailable.row(StatusField.SLEEP_MODE) {
                InfoRow("Modo de reposo", onOff(driving.sleepModeOn, "Activado", "Desactivado"))
            },
        )
        if (rows.isEmpty()) return null
        return InfoBlock("Marcha y alimentación", rows, BlockKind.DRIVING, DRIVING_NOTE)
    }

    private fun codeText(code: Int?): String = code?.let { "código $it" } ?: NO_READING

    /** El texto del coche tal cual; si solo son cifras, «código N». */
    private fun drivingMode(mode: String?): String = when {
        mode == null -> NO_READING
        mode.all { it in '0'..'9' } -> "código $mode"
        else -> mode
    }

    private fun doorRow(label: String, door: Door): InfoRow {
        val value = when {
            door.open == true -> "Abierta"
            door.open == false && door.locked == true -> "Cerrada, con llave"
            door.open == false && door.locked == false -> "Cerrada, sin llave"
            door.open == false -> "Cerrada"
            door.locked == true -> "Con llave"
            door.locked == false -> "Sin llave"
            else -> NO_READING
        }
        return InfoRow(label, value, door.open == true || door.locked == false)
    }

    private fun openRow(label: String, open: Boolean?): InfoRow =
        InfoRow(label, onOff(open, "Abierto", "Cerrado"), open == true)

    /** Con [level] (#36), «Abierta o entreabierta (nivel N)»: no hay tabla de niveles para Europa. */
    private fun windowRow(label: String, open: Boolean?, level: Int?): InfoRow = InfoRow(
        label,
        if (level != null) "Abierta o entreabierta (nivel $level)" else onOff(open, "Abierta", "Cerrada"),
        open == true,
    )

    private fun warningRow(label: String, warning: Boolean?): InfoRow =
        InfoRow(label, onOff(warning, "Aviso", "Sin aviso"), warning == true)

    private fun tireRow(label: String, tire: Tire, unit: PressureUnit?): InfoRow {
        val pressure = tire.pressure?.let { "${number(it)} ${pressureUnit(unit)}" } ?: NO_READING
        val value = if (tire.lowPressureWarning == true) "$pressure (presión baja)" else pressure
        return InfoRow(label, value, tire.lowPressureWarning == true)
    }

    /** Sin presión por rueda: solo su aviso. */
    private fun lowPressureRow(label: String, tire: Tire): InfoRow =
        InfoRow(label, onOff(tire.lowPressureWarning, "Presión baja", "Sin aviso"), tire.lowPressureWarning == true)

    private fun pressureUnit(unit: PressureUnit?): String = when (unit) {
        PressureUnit.PSI -> "psi"
        PressureUnit.KPA -> "kPa"
        PressureUnit.BAR -> "bar"
        null -> UNKNOWN_UNIT
    }

    internal fun distance(value: Double?, unit: DistanceUnit?): String {
        if (value == null) return NO_READING
        val suffix = when (unit) {
            DistanceUnit.KM -> "km"
            DistanceUnit.MILES -> "mi"
            null -> UNKNOWN_UNIT
        }
        return "${number(value)} $suffix"
    }

    /** Con el símbolo de `FuelEconomyUnit`; con un código fuera de la tabla, «(unidad desconocida)». */
    private fun economyText(value: Double?, unitCode: Int?): String {
        if (value == null) return NO_READING
        val unit = FuelEconomyUnit.fromCode(unitCode) ?: return "${number(value)} $UNKNOWN_UNIT"
        return "${number(value)} ${unit.symbol}"
    }

    private fun temperature(value: Double, unit: TemperatureUnit?): String {
        val suffix = when (unit) {
            TemperatureUnit.CELSIUS -> "°C"
            TemperatureUnit.FAHRENHEIT -> "°F"
            null -> UNKNOWN_UNIT
        }
        return "${number(value)} $suffix"
    }

    /** «OFF», «LO» y «HI» tal como los manda el coche; otro texto, recortado y sin caracteres de control. */
    private fun setpointWord(text: String): String = when (text.trim().uppercase(Locale.ROOT)) {
        "OFF" -> "Apagado"
        "LO" -> "Mínima (LO)"
        "HI" -> "Máxima (HI)"
        else -> text.filterNot { it.isISOControl() }.take(MAX_FREE_TEXT).ifEmpty { NO_READING }
    }

    /** Texto de `SeatClimate`; un código fuera de la tabla, «código N»; null, [NO_READING]. */
    private fun seat(code: Int?): String {
        if (code == null) return NO_READING
        return when (SeatClimate.fromCode(code)) {
            SeatClimate.OFF -> "Apagado"
            SeatClimate.ON -> "Encendido"
            SeatClimate.COOL_LOW -> "Ventilación baja"
            SeatClimate.COOL_MEDIUM -> "Ventilación media"
            SeatClimate.COOL_HIGH -> "Ventilación alta"
            SeatClimate.HEAT_LOW -> "Calefacción baja"
            SeatClimate.HEAT_MEDIUM -> "Calefacción media"
            SeatClimate.HEAT_HIGH -> "Calefacción alta"
            null -> "código $code"
        }
    }

    internal fun percent(value: Int?): String = value?.let { "$it %" } ?: NO_READING

    private fun yesNo(value: Boolean?): String = onOff(value, "Sí", "No")

    private fun onOff(value: Boolean?, on: String, off: String): String = when (value) {
        true -> on
        false -> off
        null -> NO_READING
    }

    private val TIRE_PRESSURE_FIELDS = listOf(
        StatusField.TIRE_PRESSURE_FRONT_LEFT,
        StatusField.TIRE_PRESSURE_FRONT_RIGHT,
        StatusField.TIRE_PRESSURE_REAR_LEFT,
        StatusField.TIRE_PRESSURE_REAR_RIGHT,
    )

    private const val LABEL_RANGE_EV = "Autonomía eléctrica"
    private const val LABEL_RANGE_ICE = "Autonomía de combustión"
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR
    private const val MAX_FREE_TEXT = 16
    private const val UNKNOWN_UNIT = "(unidad desconocida)"
}

/** Texto común de las pantallas de datos (#9). */
internal const val UNVERIFIED = "(unidad sin verificar)"

internal val SPANISH: Locale = Locale.forLanguageTag("es-ES")

/** Hasta [decimals] decimales, con el separador de `es-ES` («12.345,6»). */
internal fun number(value: Double, decimals: Int = 1): String = NumberFormat.getNumberInstance(SPANISH).apply {
    minimumFractionDigits = 0
    maximumFractionDigits = decimals
}.format(value)

/** «dd/MM/aaaa HH:mm» en [zone]. */
internal fun dateTime(epochMillis: Long, zone: ZoneId): String =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", SPANISH).withZone(zone).format(Instant.ofEpochMilli(epochMillis))

/** «HH:mm» en [zone]. */
internal fun clockTime(epochMillis: Long, zone: ZoneId): String =
    DateTimeFormatter.ofPattern("HH:mm", SPANISH).withZone(zone).format(Instant.ofEpochMilli(epochMillis))
