package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.StatusField
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import java.util.Locale
import kotlin.math.roundToInt

/** Una cifra de Inicio (#21; desde #27, solo el odómetro). `toString` sin valor (S6). */
data class Headline(val label: String, val value: String, val level: StatusLevel, val fraction: Float? = null) {
    override fun toString(): String = "Headline(label=$label, level=$level)"
}

/** Los dos anillos de Inicio (#27). */
enum class GaugeKind { FUEL, BATTERY_12V }

/**
 * Un anillo de Inicio (#27). [value] es el texto final («62 %» o «sin lectura»); [fraction] 0..1 o null sin lectura;
 * [secondary] la autonomía en combustible; [target] el porcentaje entero al que cuenta la animación. `toString` sin
 * valor, secundaria ni objetivo (S6).
 */
data class Gauge(
    val kind: GaugeKind,
    val label: String,
    val value: String,
    val level: StatusLevel,
    val fraction: Float?,
    val secondary: String?,
    val target: Int?,
) {
    override fun toString(): String = "Gauge(kind=$kind, level=$level)"
}
/** Una tarjeta de Inicio (#21). `toString` sin [summary] (S6). */
data class DashboardCard(val kind: BlockKind, val title: String, val level: StatusLevel, val summary: String) {
    override fun toString(): String = "DashboardCard(kind=$kind, level=$level)"
}

/**
 * Cifras y tarjetas de Inicio (#21). Kotlin puro, con literales en español, como [StatusFormat]. Solo lee el estado
 * del coche: nada de ubicación, viajes ni el JSON de Kia (UiRulesTest.overviewShowsOnlyStatus). Lo que está en
 * `VehicleStatus.notReported` no cuenta en ningún nivel. La 12 V no tiene umbral propio (QT21-3).
 */
object DashboardFormat {
    const val LABEL_FUEL = "Combustible"
    const val LABEL_RANGE = "Autonomía"
    const val LABEL_ODOMETER = "Odómetro"
    const val LABEL_BATTERY = "Batería de 12 V"

    /** Combustible (con la autonomía dentro) y batería de 12 V, en este orden (#27). status == null → los dos UNKNOWN. */
    fun gauges(status: VehicleStatus?): List<Gauge> {
        if (status == null) {
            return listOf(
                Gauge(GaugeKind.FUEL, LABEL_FUEL, NO_READING, StatusLevel.UNKNOWN, null, rangeLine(null, null), null),
                Gauge(GaugeKind.BATTERY_12V, LABEL_BATTERY, NO_READING, StatusLevel.UNKNOWN, null, null, null),
            )
        }
        val fuel = status.fuel
        val fuelLevel = when {
            fuel.lowWarning == true -> StatusLevel.WARNING
            fuel.levelPercent == null -> StatusLevel.UNKNOWN
            else -> StatusLevel.OK
        }
        val b = status.battery12v
        val failWarning = StatusField.BATTERY_FAIL_WARNING !in status.notReported && b.failWarning == true
        val batteryLevel = when {
            b.autoCutPreWarning == true || failWarning -> StatusLevel.PROBLEM
            b.percent != null -> StatusLevel.OK
            else -> StatusLevel.UNKNOWN
        }
        return listOf(
            Gauge(
                GaugeKind.FUEL,
                LABEL_FUEL,
                StatusFormat.percent(fuel.levelPercent),
                fuelLevel,
                fraction(fuel.levelPercent),
                rangeLine(status.range.total, status),
                fuel.levelPercent?.coerceIn(0, 100),
            ),
            Gauge(
                GaugeKind.BATTERY_12V,
                LABEL_BATTERY,
                StatusFormat.percent(b.percent),
                batteryLevel,
                fraction(b.percent),
                null,
                b.percent?.coerceIn(0, 100),
            ),
        )
    }

    /** El odómetro como cifra (#27; antes la tercera de `headlines`). */
    fun odometer(status: VehicleStatus?): Headline {
        val km = status?.odometerKm
        return Headline(
            LABEL_ODOMETER,
            km?.let { "${number(it)} km" } ?: NO_READING,
            if (km == null) StatusLevel.UNKNOWN else StatusLevel.INFO,
        )
    }

    /** La cifra del anillo a mitad de animación: de 0 al objetivo; sin objetivo, el valor final. */
    fun gaugeValueAt(gauge: Gauge, progress: Float): String {
        val target = gauge.target ?: return gauge.value
        return StatusFormat.percent((target * progress.coerceIn(0f, 1f)).roundToInt())
    }

    /** Lo que lee TalkBack: siempre el valor final, nunca el de la animación. */
    fun gaugeDescription(gauge: Gauge): String {
        val parts = mutableListOf("${gauge.label}: ${gauge.value}.")
        gauge.secondary?.let { parts += "$it." }
        if (gauge.level == StatusLevel.WARNING || gauge.level == StatusLevel.PROBLEM) parts += "${gauge.level.label}."
        return parts.joinToString(" ")
    }
    /**
     * LOCKS, LIGHTS, TIRES, BATTERY_12V, CLIMATE, WARNINGS, en este orden. status == null → todas UNKNOWN, «sin lectura».
     * [engine] no cambia hoy ninguna tarjeta: va en la firma para que Inicio y «Estado» reciban lo mismo.
     */
    fun cards(status: VehicleStatus?, @Suppress("UNUSED_PARAMETER") engine: EngineType = EngineType.UNKNOWN): List<DashboardCard> {
        if (status == null) return CARD_KINDS.map { DashboardCard(it, title(it), StatusLevel.UNKNOWN, NO_READING) }
        return listOf(locks(status), lights(status), tires(status), battery(status), climate(status), warnings(status))
    }

    private fun locks(status: VehicleStatus): DashboardCard {
        val doors = status.doors
        val doorList = listOf(
            CarPart.DOOR_FRONT_LEFT to doors.frontLeft,
            CarPart.DOOR_FRONT_RIGHT to doors.frontRight,
            CarPart.DOOR_REAR_LEFT to doors.rearLeft,
            CarPart.DOOR_REAR_RIGHT to doors.rearRight,
        )
        val open = doorList.filter { it.second.open == true }.map { it.first } +
            listOfNotNull(CarPart.HOOD.takeIf { status.hoodOpen == true }, CarPart.TRUNK.takeIf { status.trunkOpen == true })
        val windows = status.windows
        val sunroofOpen = StatusField.SUNROOF !in status.notReported && status.sunroofOpen == true
        val windowOpen = listOf(windows.frontLeftOpen, windows.frontRightOpen, windows.rearLeftOpen, windows.rearRightOpen)
            .any { it == true } || sunroofOpen
        val (level, summary) = when {
            open.isNotEmpty() -> StatusLevel.PROBLEM to "Abierto: " + open.joinToString(", ") { CarDiagram.partName(it) }
            doors.allLocked == false || doorList.any { it.second.locked == false } -> StatusLevel.WARNING to "Sin llave"
            windowOpen -> StatusLevel.WARNING to "Ventana abierta"
            doors.allLocked == true -> StatusLevel.OK to "Todo cerrado con llave"
            else -> StatusLevel.UNKNOWN to NO_READING
        }
        return card(BlockKind.LOCKS, level, summary)
    }

    private fun lights(status: VehicleStatus): DashboardCard {
        val l = status.lights
        val warnings = listOf(l.headLampSystemWarning, l.lowBeamLeftWarning) + listOf(l.lowBeamRightWarning, l.highBeamLeftWarning) +
            listOf(l.highBeamRightWarning, l.stopLampLeftWarning) + listOf(l.stopLampRightWarning, l.turnSignalFrontLeftWarning) +
            listOf(l.turnSignalFrontRightWarning, l.turnSignalRearLeftWarning) + listOf(l.turnSignalRearRightWarning)
        val active = warnings.count { it == true }
        val (level, summary) = when {
            active == 1 -> StatusLevel.PROBLEM to "1 aviso de luces"
            active > 1 -> StatusLevel.PROBLEM to "$active avisos de luces"
            l.hazardOn == true -> StatusLevel.WARNING to "Luces de emergencia encendidas"
            warnings.all { it == false } -> StatusLevel.OK to NO_WARNINGS
            else -> StatusLevel.UNKNOWN to NO_READING
        }
        return card(BlockKind.LIGHTS, level, summary)
    }

    private fun tires(status: VehicleStatus): DashboardCard {
        val t = status.tires
        val wheels = listOf(t.frontLeft, t.frontRight, t.rearLeft, t.rearRight)
        val (level, summary) = when {
            t.anyLowPressureWarning == true || wheels.any { it.lowPressureWarning == true } ->
                StatusLevel.PROBLEM to "Presión baja"
            t.anyLowPressureWarning == false -> StatusLevel.OK to "Sin aviso"
            else -> StatusLevel.UNKNOWN to NO_READING
        }
        return card(BlockKind.TIRES, level, summary)
    }

    private fun battery(status: VehicleStatus): DashboardCard {
        val b = status.battery12v
        val failWarning = StatusField.BATTERY_FAIL_WARNING !in status.notReported && b.failWarning == true
        val (level, summary) = when {
            b.autoCutPreWarning == true || failWarning -> StatusLevel.PROBLEM to "Aviso de la batería"
            b.percent != null -> StatusLevel.OK to StatusFormat.percent(b.percent)
            else -> StatusLevel.UNKNOWN to NO_READING
        }
        return card(BlockKind.BATTERY_12V, level, summary)
    }

    private fun climate(status: VehicleStatus): DashboardCard {
        val c = status.climate
        val known = listOf(c.driverSetpoint, c.driverSetpointRaw, c.frontDefrostOn) +
            listOf(c.rearDefrostOn, c.steeringWheelHeatOn)
        if (known.all { it == null }) return card(BlockKind.CLIMATE, StatusLevel.UNKNOWN, NO_READING)
        val parts = listOfNotNull(
            StatusFormat.setpoint(c),
            "desempañado".takeIf { c.frontDefrostOn == true || c.rearDefrostOn == true },
            "volante".takeIf { c.steeringWheelHeatOn == true },
        )
        return card(BlockKind.CLIMATE, StatusLevel.INFO, parts.joinToString(" · "))
    }

    private fun warnings(status: VehicleStatus): DashboardCard {
        val w = status.warnings
        val serious = listOfNotNull("líquido de frenos".takeIf { w.brakeFluid == true }, "nivel de aceite".takeIf { w.oilLevel == true })
        val minor = listOfNotNull(
            "líquido limpiaparabrisas bajo".takeIf { w.washerFluidLow == true },
            "pila de la llave baja".takeIf { w.smartKeyBatteryLow == true },
        )
        val all = listOf(w.washerFluidLow, w.brakeFluid) + listOf(w.oilLevel, w.smartKeyBatteryLow)
        val (level, summary) = when {
            serious.isNotEmpty() -> StatusLevel.PROBLEM to sentence(serious)
            minor.isNotEmpty() -> StatusLevel.WARNING to sentence(minor)
            all.all { it == false } -> StatusLevel.OK to NO_WARNINGS
            else -> StatusLevel.UNKNOWN to NO_READING
        }
        return card(BlockKind.WARNINGS, level, summary)
    }

    private fun fraction(percent: Int?): Float? = percent?.let { (it / 100f).coerceIn(0f, 1f) }

    /** "Autonomía: 540 km"; la unidad, la del estado. */
    private fun rangeLine(total: Double?, status: VehicleStatus?): String =
        "$LABEL_RANGE: ${StatusFormat.distance(total, status?.range?.unit)}"

    private fun card(kind: BlockKind, level: StatusLevel, summary: String) = DashboardCard(kind, title(kind), level, summary)

    private fun title(kind: BlockKind): String = when (kind) {
        BlockKind.LOCKS -> "Cierres"
        BlockKind.LIGHTS -> "Luces"
        BlockKind.TIRES -> "Neumáticos"
        BlockKind.BATTERY_12V -> "Batería de 12 V"
        BlockKind.CLIMATE -> "Clima"
        BlockKind.WARNINGS -> "Avisos"
        BlockKind.ENERGY -> "Combustible, autonomía y odómetro"
        BlockKind.UNAVAILABLE -> StatusFormat.UNAVAILABLE_TITLE
    }

    /** «Líquido de frenos, nivel de aceite». */
    private fun sentence(parts: List<String>): String =
        parts.joinToString(", ").replaceFirstChar { it.titlecase(Locale.ROOT) }

    private val CARD_KINDS = listOf(BlockKind.LOCKS, BlockKind.LIGHTS) + listOf(BlockKind.TIRES, BlockKind.BATTERY_12V) +
        listOf(BlockKind.CLIMATE, BlockKind.WARNINGS)

    private const val NO_READING = StatusFormat.NO_READING
    private const val NO_WARNINGS = "Sin avisos"
}
