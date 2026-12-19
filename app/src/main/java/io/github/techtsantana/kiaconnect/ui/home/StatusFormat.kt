package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import io.github.techtsantana.kiaconnect.core.api.Door
import io.github.techtsantana.kiaconnect.core.api.PressureUnit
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

/** Un bloque con título. `toString`: el título y el número de filas (S7). */
data class InfoBlock(val title: String, val rows: List<InfoRow>) {
    override fun toString(): String = "InfoBlock(title=$title, rows=${rows.size})"
}

/**
 * Textos del estado del coche (#9). Kotlin puro, con literales en español y la zona por parámetro, para probarlo en
 * JVM. Un dato que no se entiende (null) sale como [NO_READING], nunca como un número inventado.
 */
object StatusFormat {
    const val NO_READING = "sin lectura"
    const val UNKNOWN_TIME = "Hora del dato desconocida"

    /** Bloques en este orden: combustible, cierres, luces, neumáticos, 12 V, clima y avisos. */
    fun blocks(status: VehicleStatus): List<InfoBlock> = listOf(
        energy(status),
        locks(status),
        lights(status),
        tires(status),
        battery(status),
        climate(status),
        warnings(status),
    )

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

    private fun energy(status: VehicleStatus): InfoBlock {
        val unit = status.range.unit
        val economy = status.fuel.averageEconomy
        return InfoBlock(
            "Combustible, autonomía y odómetro",
            listOf(
                InfoRow("Combustible", percent(status.fuel.levelPercent), status.fuel.lowWarning == true),
                InfoRow("Aviso de combustible bajo", yesNo(status.fuel.lowWarning), status.fuel.lowWarning == true),
                InfoRow("Autonomía total", distance(status.range.total, unit)),
                InfoRow("Autonomía eléctrica", distance(status.range.ev, unit)),
                InfoRow("Autonomía de combustión", distance(status.range.ice, unit)),
                InfoRow("Odómetro", status.odometerKm?.let { "${number(it)} km" } ?: NO_READING),
                InfoRow("Consumo medio acumulado", unverified(economy?.accumulated)),
                InfoRow("Consumo medio del trayecto", unverified(economy?.drive)),
                InfoRow("Consumo medio desde el repostaje", unverified(economy?.afterRefuel)),
                InfoRow("Listo para conducir", yesNo(status.engineRunning)),
            ),
        )
    }

    private fun locks(status: VehicleStatus): InfoBlock {
        val doors = status.doors
        val windows = status.windows
        return InfoBlock(
            "Cierres",
            listOf(
                InfoRow("Todas las puertas con llave", yesNo(doors.allLocked), doors.allLocked == false),
                doorRow("Puerta delantera izquierda", doors.frontLeft),
                doorRow("Puerta delantera derecha", doors.frontRight),
                doorRow("Puerta trasera izquierda", doors.rearLeft),
                doorRow("Puerta trasera derecha", doors.rearRight),
                openRow("Ventana delantera izquierda", windows.frontLeftOpen, feminine = true),
                openRow("Ventana delantera derecha", windows.frontRightOpen, feminine = true),
                openRow("Ventana trasera izquierda", windows.rearLeftOpen, feminine = true),
                openRow("Ventana trasera derecha", windows.rearRightOpen, feminine = true),
                openRow("Capó", status.hoodOpen),
                openRow("Maletero", status.trunkOpen),
                openRow("Techo solar", status.sunroofOpen),
            ),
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
        )
    }

    private fun tires(status: VehicleStatus): InfoBlock {
        val tires = status.tires
        return InfoBlock(
            "Neumáticos",
            listOf(
                tireRow("Delantero izquierdo", tires.frontLeft, tires.unit),
                tireRow("Delantero derecho", tires.frontRight, tires.unit),
                tireRow("Trasero izquierdo", tires.rearLeft, tires.unit),
                tireRow("Trasero derecho", tires.rearRight, tires.unit),
                warningRow("Aviso de presión baja", tires.anyLowPressureWarning),
            ),
        )
    }

    private fun battery(status: VehicleStatus): InfoBlock {
        val battery = status.battery12v
        return InfoBlock(
            "Batería de 12 V",
            listOf(
                InfoRow("Nivel", percent(battery.percent)),
                warningRow("Aviso de corte automático", battery.autoCutPreWarning),
                warningRow("Aviso de fallo", battery.failWarning),
            ),
        )
    }

    private fun climate(status: VehicleStatus): InfoBlock {
        val climate = status.climate
        val setpoint = climate.driverSetpoint?.let { temperature(it, climate.temperatureUnit) }
            ?: climate.driverSetpointRaw?.let(::setpointWord)
            ?: NO_READING
        return InfoBlock(
            "Clima",
            listOf(
                InfoRow("Temperatura fijada", setpoint),
                InfoRow(
                    "Temperatura exterior",
                    climate.outsideTemperature?.let { temperature(it, climate.outsideTemperatureUnit) } ?: NO_READING,
                ),
                InfoRow("Ventilador", climate.blowerLevel?.let { "nivel $it" } ?: NO_READING),
                InfoRow("Desempañado delantero", onOff(climate.frontDefrostOn, "Encendido", "Apagado")),
                InfoRow("Desempañado trasero", onOff(climate.rearDefrostOn, "Encendido", "Apagado")),
                InfoRow("Volante calefactado", onOff(climate.steeringWheelHeatOn, "Encendido", "Apagado")),
                InfoRow("Asiento del conductor", code(climate.seatDriverCode)),
                InfoRow("Asiento del acompañante", code(climate.seatPassengerCode)),
                InfoRow("Asiento trasero izquierdo", code(climate.seatRearLeftCode)),
                InfoRow("Asiento trasero derecho", code(climate.seatRearRightCode)),
            ),
        )
    }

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
        )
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

    private fun openRow(label: String, open: Boolean?, feminine: Boolean = false): InfoRow =
        InfoRow(label, if (feminine) onOff(open, "Abierta", "Cerrada") else onOff(open, "Abierto", "Cerrado"), open == true)

    private fun warningRow(label: String, warning: Boolean?): InfoRow =
        InfoRow(label, onOff(warning, "Aviso", "Sin aviso"), warning == true)

    private fun tireRow(label: String, tire: Tire, unit: PressureUnit?): InfoRow {
        val pressure = tire.pressure?.let { "${number(it)} ${pressureUnit(unit)}" } ?: NO_READING
        val value = if (tire.lowPressureWarning == true) "$pressure (presión baja)" else pressure
        return InfoRow(label, value, tire.lowPressureWarning == true)
    }

    private fun pressureUnit(unit: PressureUnit?): String = when (unit) {
        PressureUnit.PSI -> "psi"
        PressureUnit.KPA -> "kPa"
        PressureUnit.BAR -> "bar"
        null -> UNKNOWN_UNIT
    }

    private fun distance(value: Double?, unit: DistanceUnit?): String {
        if (value == null) return NO_READING
        val suffix = when (unit) {
            DistanceUnit.KM -> "km"
            DistanceUnit.MILES -> "mi"
            null -> UNKNOWN_UNIT
        }
        return "${number(value)} $suffix"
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

    private fun percent(value: Int?): String = value?.let { "$it %" } ?: NO_READING

    private fun yesNo(value: Boolean?): String = onOff(value, "Sí", "No")

    private fun onOff(value: Boolean?, on: String, off: String): String = when (value) {
        true -> on
        false -> off
        null -> NO_READING
    }

    private fun code(value: Int?): String = value?.let { "código $it" } ?: NO_READING

    private fun unverified(value: Double?): String = value?.let { "${number(it)} $UNVERIFIED" } ?: NO_READING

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
