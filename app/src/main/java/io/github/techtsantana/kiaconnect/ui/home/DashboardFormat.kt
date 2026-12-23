package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.StatusField
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.ui.theme.LevelBand
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Una cifra de Inicio (#21; desde #29, autonomía y odómetro). [band] y [bandText], el escalón de la autonomía.
 * `toString` sin valor ni escalón (S6).
 */
data class Headline(
    val label: String,
    val value: String,
    val level: StatusLevel,
    val fraction: Float? = null,
    val band: LevelBand? = null,
    val bandText: String? = null,
) {
    override fun toString(): String = "Headline(label=$label, level=$level)"
}

/** Los dos anillos de Inicio (#27). */
enum class GaugeKind { FUEL, BATTERY_12V }

/**
 * Un anillo de Inicio (#27). [value] es el texto final («62 %» o «sin lectura»); [fraction] 0..1 o null sin lectura;
 * [secondary] una línea bajo la etiqueta (desde #29, ninguna: la autonomía es una cifra propia); [target] el porcentaje
 * entero al que cuenta la animación; [band] y [bandText] el escalón (#29), que colorea el arco. `toString` sin valor,
 * secundaria, objetivo ni escalón (S6).
 */
data class Gauge(
    val kind: GaugeKind,
    val label: String,
    val value: String,
    val level: StatusLevel,
    val fraction: Float?,
    val secondary: String?,
    val target: Int?,
    val band: LevelBand? = null,
    val bandText: String? = null,
) {
    override fun toString(): String = "Gauge(kind=$kind, level=$level)"
}

/**
 * Una tarjeta de Inicio (#21). [band] y [bandText] (#29): el escalón orientativo de la 12 V, solo sin avisos del coche.
 * `toString` sin [summary] ni escalón (S6).
 */
data class DashboardCard(
    val kind: BlockKind,
    val title: String,
    val level: StatusLevel,
    val summary: String,
    val band: LevelBand? = null,
    val bandText: String? = null,
) {
    override fun toString(): String = "DashboardCard(kind=$kind, level=$level)"
}

/**
 * Aviso de combustible bajo de Inicio (#29): [title] «Combustible bajo», o «Autonomía baja» si solo falla la autonomía;
 * [text] las cifras, sin repetir el título. `toString` sin título ni texto (S6).
 */
data class FuelAlert(val level: StatusLevel, val title: String, val text: String) {
    override fun toString(): String = "FuelAlert(level=$level)"
}

/** Qué insignia va bajo un anillo (#29, segunda ronda). */
enum class GaugeBadge { NONE, LEVEL, BAND }

/** Antigüedad del dato del coche (#29): «hace 12 min» y la fecha y hora, o null. `toString` sin valores (S6). */
data class Freshness(val age: String, val at: String?) {
    override fun toString(): String = "Freshness(<redactado>)"
}

/**
 * Cifras y tarjetas de Inicio (#21). Kotlin puro, con literales en español, como [StatusFormat]. Solo lee el estado
 * del coche: nada de ubicación, viajes ni el JSON de Kia (UiRulesTest.overviewShowsOnlyStatus). Lo que está en
 * `VehicleStatus.notReported` no cuenta en ningún nivel. La 12 V solo es «Problema» con los avisos del coche (QT21-3);
 * desde #29 lleva además un escalón orientativo ([LevelBands]) que solo colorea y nunca cambia el nivel.
 */
object DashboardFormat {
    const val LABEL_FUEL = "Combustible"
    const val LABEL_RANGE = "Autonomía"
    const val LABEL_ODOMETER = "Odómetro"
    const val LABEL_BATTERY = "Batería de 12 V"

    /**
     * Combustible y batería de 12 V, en este orden (#27). status == null → los dos UNKNOWN. Desde #29 la autonomía sale
     * del anillo ([figures]) y cada anillo lleva su escalón: el del combustible es el peor entre el depósito y la
     * autonomía, como mínimo LOW con el aviso del coche; el de la 12 V es orientativo y desaparece con cualquier aviso
     * del coche (S1 de la pasada `plan`).
     */
    fun gauges(status: VehicleStatus?): List<Gauge> {
        if (status == null) {
            return listOf(
                Gauge(GaugeKind.FUEL, LABEL_FUEL, NO_READING, StatusLevel.UNKNOWN, null, null, null),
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
        val (fuelBand, fuelBandText) = fuelBand(status)
        val batteryBand = if (batteryLevel == StatusLevel.PROBLEM) null else LevelBands.battery12v(b.percent)
        return listOf(
            Gauge(
                GaugeKind.FUEL,
                LABEL_FUEL,
                StatusFormat.percent(fuel.levelPercent),
                fuelLevel,
                fraction(fuel.levelPercent),
                null,
                fuel.levelPercent?.coerceIn(0, 100),
                fuelBand,
                fuelBandText,
            ),
            Gauge(
                GaugeKind.BATTERY_12V,
                LABEL_BATTERY,
                StatusFormat.percent(b.percent),
                batteryLevel,
                fraction(b.percent),
                null,
                b.percent?.coerceIn(0, 100),
                batteryBand,
                batteryBand?.let { LevelBands.batteryText(it) },
            ),
        )
    }

    /** Autonomía y odómetro, en este orden (#29). status == null → los dos «sin lectura» y UNKNOWN. */
    fun figures(status: VehicleStatus?): List<Headline> {
        val total = status?.range?.total
        val unit = status?.range?.unit
        val band = LevelBands.range(total, unit)
        val range = Headline(
            LABEL_RANGE,
            StatusFormat.distance(total, unit),
            if (total == null) StatusLevel.UNKNOWN else StatusLevel.INFO,
            band = band,
            bandText = band?.let { LevelBands.rangeText(it) },
        )
        return listOf(range, odometer(status))
    }

    /**
     * Aviso de combustible bajo de Inicio (#29): solo con el aviso del coche o con el depósito o la autonomía en CRITICAL.
     * PROBLEM con algún CRITICAL; si no, WARNING. Título «Autonomía baja» si lo único que falla es la autonomía (sin aviso
     * del coche y con el depósito fuera de CRITICAL); si no, «Combustible bajo». El texto no repite el título: «Depósito:
     * 12 % · autonomía: 45 km», más « (aviso del coche)». Solo lee `fuel` y `range`; las partes sin lectura se omiten.
     */
    fun fuelAlert(status: VehicleStatus?): FuelAlert? {
        if (status == null) return null
        val percent = status.fuel.levelPercent
        val total = status.range.total
        val carWarning = status.fuel.lowWarning == true
        val fuelCritical = LevelBands.fuel(percent) == LevelBand.CRITICAL
        val rangeCritical = LevelBands.range(total, status.range.unit) == LevelBand.CRITICAL
        if (!carWarning && !fuelCritical && !rangeCritical) return null
        val title = if (rangeCritical && !fuelCritical && !carWarning) RANGE_ALERT else FUEL_ALERT
        val parts = listOfNotNull(
            percent?.let { "depósito: ${StatusFormat.percent(it)}" },
            total?.let { "autonomía: ${StatusFormat.distance(it, status.range.unit)}" },
        )
        val text = when {
            parts.isEmpty() -> "Aviso del coche"
            carWarning -> parts.joinToString(" · ") + " (aviso del coche)"
            else -> parts.joinToString(" · ")
        }.replaceFirstChar { it.titlecase(Locale.ROOT) }
        val level = if (fuelCritical || rangeCritical) StatusLevel.PROBLEM else StatusLevel.WARNING
        return FuelAlert(level, title, text)
    }

    /**
     * La insignia bajo un anillo (#29, segunda ronda): con PROBLEM, siempre el nivel; con escalón (y su texto), el escalón,
     * también en WARNING (el arco va en el color del escalón y la tarjeta del aviso ya dice que hay aviso); sin escalón, el
     * nivel si es WARNING; si no, ninguna.
     */
    fun gaugeBadge(gauge: Gauge): GaugeBadge = when {
        gauge.level == StatusLevel.PROBLEM -> GaugeBadge.LEVEL
        gauge.band != null && gauge.bandText != null -> GaugeBadge.BAND
        gauge.level == StatusLevel.WARNING -> GaugeBadge.LEVEL
        else -> GaugeBadge.NONE
    }

    // Lo guardado en el móvil (#38).
    internal const val SAVED_AHEAD = "con fecha posterior a la del móvil: revisa su hora"
    private const val SAVED_NOTICE = "Hay un dato guardado"
    private const val MINUTE_MILLIS = 60_000L
    private const val MAX_AHEAD_MILLIS = 5 * MINUTE_MILLIS

    /** Junto al coche mientras Inicio no tiene el estado leído (#30): el dibujo se ve normal y no dice nada del coche. */
    const val CAR_NOTICE = "Sin datos del coche: el dibujo no muestra su estado."

    /** Solo cuando Inicio enseña el botón «Leer estado». */
    const val CAR_NOTICE_ACTION = "Pulsa «Leer estado»."

    /**
     * Rótulo del coche de Inicio (#30), o null con el estado leído. Es lo que avisa de que el dibujo no lleva datos: sin
     * lectura el coche se pinta con su color normal.
     */
    fun carNotice(load: Load<*>): String? = when (load) {
        is Load.Loaded<*> -> null
        Load.Idle -> "$CAR_NOTICE $CAR_NOTICE_ACTION"
        Load.Loading, Load.NoData, is Load.Failed -> CAR_NOTICE
    }

    /** «hace 12 min» y «21/12/2026 10:32» (#29); sin hora, [StatusFormat.UNKNOWN_TIME] y null. */
    fun freshness(updatedAt: Instant?, nowMillis: Long, zone: ZoneId): Freshness {
        if (updatedAt == null) return Freshness(StatusFormat.UNKNOWN_TIME, null)
        val millis = updatedAt.toEpochMilli()
        return Freshness(StatusFormat.age(millis, nowMillis), dateTime(millis, zone))
    }

    /**
     * La línea de Inicio sobre lo guardado (#38): solo que lo hay y de hace cuánto, nunca un valor. Con una hora posterior
     * a la del móvil no dice «ahora»: pide revisar el reloj.
     */
    fun savedNotice(at: Instant, nowMillis: Long): String =
        if (isAhead(at, nowMillis)) "$SAVED_NOTICE $SAVED_AHEAD" else "$SAVED_NOTICE de ${savedAge(at, nowMillis)}"

    /** La antigüedad de un dato guardado: «hace 2 días»; de menos de un minuto, «hace un momento». */
    internal fun savedAge(at: Instant, nowMillis: Long): String =
        if (nowMillis - at.toEpochMilli() < MINUTE_MILLIS) "hace un momento" else StatusFormat.age(at.toEpochMilli(), nowMillis)

    /** Más de cinco minutos por delante del móvil. */
    internal fun isAhead(at: Instant, nowMillis: Long): Boolean = at.toEpochMilli() - nowMillis > MAX_AHEAD_MILLIS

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

    /** Lo que lee TalkBack: siempre el valor final, nunca el de la animación; desde #29, con el escalón. */
    fun gaugeDescription(gauge: Gauge): String {
        val parts = mutableListOf("${gauge.label}: ${gauge.value}.")
        gauge.bandText?.let { parts += "$it." }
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
        // #29: escalón orientativo solo sin avisos del coche; con cualquiera de los dos avisos gana «Problema» (S1).
        val band = if (level == StatusLevel.PROBLEM) null else LevelBands.battery12v(b.percent)
        return DashboardCard(
            BlockKind.BATTERY_12V,
            title(BlockKind.BATTERY_12V),
            level,
            summary,
            band,
            band?.let { LevelBands.batteryText(it) },
        )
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

    /**
     * Escalón del anillo de combustible y su texto: el peor entre depósito y autonomía; si manda la autonomía, su texto.
     * Con el aviso del coche, como mínimo LOW.
     */
    private fun fuelBand(status: VehicleStatus): Pair<LevelBand?, String?> {
        val byFuel = LevelBands.fuel(status.fuel.levelPercent)
        val byRange = LevelBands.range(status.range.total, status.range.unit)
        var band = LevelBands.worst(byFuel, byRange)
        val fromRange = byRange != null && band == byRange && (byFuel == null || byRange.ordinal < byFuel.ordinal)
        if (status.fuel.lowWarning == true) band = LevelBands.worst(band, LevelBand.LOW)
        val text = band?.let { if (fromRange && it == byRange) LevelBands.rangeText(it) else LevelBands.fuelText(it) }
        return band to text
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
        BlockKind.DRIVING -> "Marcha y alimentación"
        BlockKind.UNAVAILABLE -> StatusFormat.UNAVAILABLE_TITLE
    }

    /** «Líquido de frenos, nivel de aceite». */
    private fun sentence(parts: List<String>): String =
        parts.joinToString(", ").replaceFirstChar { it.titlecase(Locale.ROOT) }

    private val CARD_KINDS = listOf(BlockKind.LOCKS, BlockKind.LIGHTS) + listOf(BlockKind.TIRES, BlockKind.BATTERY_12V) +
        listOf(BlockKind.CLIMATE, BlockKind.WARNINGS)

    private const val NO_READING = StatusFormat.NO_READING
    private const val NO_WARNINGS = "Sin avisos"
    private const val FUEL_ALERT = "Combustible bajo"
    private const val RANGE_ALERT = "Autonomía baja"
}
