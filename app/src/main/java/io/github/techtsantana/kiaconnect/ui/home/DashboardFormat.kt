package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.StatusField
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import java.util.Locale

/** Una cifra grande de Inicio (#21). [fraction] solo en combustible: 0..1, o null sin lectura. `toString` sin valor (S6). */
data class Headline(val label: String, val value: String, val level: StatusLevel, val fraction: Float? = null) {
    override fun toString(): String = "Headline(label=$label, level=$level)"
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

    /** Combustible, autonomía total y odómetro, en este orden. status == null → tres «sin lectura» con UNKNOWN. */
    fun headlines(status: VehicleStatus?): List<Headline> {
        if (status == null) {
            return listOf(LABEL_FUEL, LABEL_RANGE, LABEL_ODOMETER).map { Headline(it, NO_READING, StatusLevel.UNKNOWN) }
        }
        val fuel = status.fuel
        val fuelLevel = when {
            fuel.lowWarning == true -> StatusLevel.WARNING
            fuel.levelPercent == null -> StatusLevel.UNKNOWN
            else -> StatusLevel.OK
        }
        val fraction = fuel.levelPercent?.let { (it / 100f).coerceIn(0f, 1f) }
        val total = status.range.total
        val odometer = status.odometerKm
        return listOf(
            Headline(LABEL_FUEL, StatusFormat.percent(fuel.levelPercent), fuelLevel, fraction),
            Headline(
                LABEL_RANGE,
                StatusFormat.distance(total, status.range.unit),
                if (total == null) StatusLevel.UNKNOWN else StatusLevel.INFO,
            ),
            Headline(
                LABEL_ODOMETER,
                odometer?.let { "${number(it)} km" } ?: NO_READING,
                if (odometer == null) StatusLevel.UNKNOWN else StatusLevel.INFO,
            ),
        )
    }

    /**
     * LOCKS, LIGHTS, TIRES, BATTERY_12V, CLIMATE, WARNINGS, en este orden. status == null → todas UNKNOWN, «sin lectura».
     * [engine] no cambia hoy ninguna tarjeta: va en la firma para que Inicio y «Estado» reciban lo mismo.
     */
    fun cards(status: VehicleStatus?, @Suppress("UNUSED_PARAMETER") engine: EngineType = EngineType.UNKNOWN): List<DashboardCard> {
        if (status == null) return CARD_KINDS.map { DashboardCard(it, title(it), StatusLevel.UNKNOWN, NO_READING) }
        return listOf(locks(status), lights(status), tires(status), battery(status), climate(status), warnings(status))
    }

    /** 1 columna con fontScale ≥ 1.5 o ancho < 360 dp; si no, 2. */
    fun cardColumns(widthDp: Float, fontScale: Float): Int = if (fontScale >= 1.5f || widthDp < NARROW_DP) 1 else 2

    /** 3 cifras por fila con fontScale < 1.3 y ancho ≥ 360 dp; si no, 1. */
    fun headlinesPerRow(widthDp: Float, fontScale: Float): Int = if (fontScale < 1.3f && widthDp >= NARROW_DP) 3 else 1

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
    private const val NARROW_DP = 360f
}
