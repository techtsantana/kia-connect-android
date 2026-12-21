package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.Door
import io.github.techtsantana.kiaconnect.core.api.PressureUnit
import io.github.techtsantana.kiaconnect.core.api.StatusField
import io.github.techtsantana.kiaconnect.core.api.Tire
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import java.util.Locale

/** Piezas de la silueta de Inicio (#21). */
enum class CarPart {
    HOOD, TRUNK, SUNROOF,
    DOOR_FRONT_LEFT, DOOR_FRONT_RIGHT, DOOR_REAR_LEFT, DOOR_REAR_RIGHT,
    WINDOW_FRONT_LEFT, WINDOW_FRONT_RIGHT, WINDOW_REAR_LEFT, WINDOW_REAR_RIGHT,
    TIRE_FRONT_LEFT, TIRE_FRONT_RIGHT, TIRE_REAR_LEFT, TIRE_REAR_RIGHT,
}

/** Estado de una pieza. `toString` sin [text] (S6). */
data class PartState(val level: StatusLevel, val text: String) {
    override fun toString(): String = "PartState(level=$level)"
}

/** Rectángulo redondeado en coordenadas relativas (0..1) de la caja de la silueta; delante = arriba. */
data class PartShape(val left: Float, val top: Float, val right: Float, val bottom: Float, val corner: Float)

/**
 * La silueta cenital de Inicio (#21): un turismo genérico dibujado aquí (no se calca ningún modelo ni imagen), con el
 * estado de cada pieza. Kotlin puro: la pinta CarDiagramView. Solo lee el estado del coche.
 */
object CarDiagram {

    /**
     * Estado de cada pieza. status == null → todas UNKNOWN con «sin lectura», salvo SUNROOF, que no sale. SUNROOF
     * tampoco sale si `StatusField.SUNROOF ∈ notReported`.
     */
    fun states(status: VehicleStatus?): Map<CarPart, PartState> {
        if (status == null) {
            return CarPart.entries.filter { it != CarPart.SUNROOF }
                .associateWith { PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING) }
        }
        val doors = status.doors
        val windows = status.windows
        val tires = status.tires
        val states = linkedMapOf(
            CarPart.HOOD to hatch(status.hoodOpen),
            CarPart.TRUNK to hatch(status.trunkOpen),
        )
        if (StatusField.SUNROOF !in status.notReported) states[CarPart.SUNROOF] = pane(status.sunroofOpen, feminine = false)
        states[CarPart.DOOR_FRONT_LEFT] = door(doors.frontLeft)
        states[CarPart.DOOR_FRONT_RIGHT] = door(doors.frontRight)
        states[CarPart.DOOR_REAR_LEFT] = door(doors.rearLeft)
        states[CarPart.DOOR_REAR_RIGHT] = door(doors.rearRight)
        states[CarPart.WINDOW_FRONT_LEFT] = pane(windows.frontLeftOpen, feminine = true)
        states[CarPart.WINDOW_FRONT_RIGHT] = pane(windows.frontRightOpen, feminine = true)
        states[CarPart.WINDOW_REAR_LEFT] = pane(windows.rearLeftOpen, feminine = true)
        states[CarPart.WINDOW_REAR_RIGHT] = pane(windows.rearRightOpen, feminine = true)
        states[CarPart.TIRE_FRONT_LEFT] = tire(tires.frontLeft, tires.unit)
        states[CarPart.TIRE_FRONT_RIGHT] = tire(tires.frontRight, tires.unit)
        states[CarPart.TIRE_REAR_LEFT] = tire(tires.rearLeft, tires.unit)
        states[CarPart.TIRE_REAR_RIGHT] = tire(tires.rearRight, tires.unit)
        return states
    }

    /** Silueta de la carrocería (rectángulo redondeado), detrás de las piezas. Caja de proporción 1 : 2. */
    val body = PartShape(0.15f, 0.02f, 0.85f, 0.98f, 0.12f)

    /** Forma de cada pieza: las 15 de CarPart, dentro de [0,1] y con left < right y top < bottom. */
    val shapes: Map<CarPart, PartShape> = mapOf(
        CarPart.HOOD to PartShape(0.25f, 0.04f, 0.75f, 0.20f, 0.06f),
        CarPart.TRUNK to PartShape(0.25f, 0.84f, 0.75f, 0.96f, 0.06f),
        CarPart.SUNROOF to PartShape(0.38f, 0.40f, 0.62f, 0.58f, 0.04f),
        CarPart.DOOR_FRONT_LEFT to PartShape(0.15f, 0.31f, 0.24f, 0.50f, 0.02f),
        CarPart.DOOR_REAR_LEFT to PartShape(0.15f, 0.51f, 0.24f, 0.69f, 0.02f),
        CarPart.DOOR_FRONT_RIGHT to PartShape(0.76f, 0.31f, 0.85f, 0.50f, 0.02f),
        CarPart.DOOR_REAR_RIGHT to PartShape(0.76f, 0.51f, 0.85f, 0.69f, 0.02f),
        CarPart.WINDOW_FRONT_LEFT to PartShape(0.26f, 0.32f, 0.32f, 0.49f, 0.02f),
        CarPart.WINDOW_REAR_LEFT to PartShape(0.26f, 0.52f, 0.32f, 0.68f, 0.02f),
        CarPart.WINDOW_FRONT_RIGHT to PartShape(0.68f, 0.32f, 0.74f, 0.49f, 0.02f),
        CarPart.WINDOW_REAR_RIGHT to PartShape(0.68f, 0.52f, 0.74f, 0.68f, 0.02f),
        CarPart.TIRE_FRONT_LEFT to PartShape(0.05f, 0.15f, 0.17f, 0.29f, 0.03f),
        CarPart.TIRE_FRONT_RIGHT to PartShape(0.83f, 0.15f, 0.95f, 0.29f, 0.03f),
        CarPart.TIRE_REAR_LEFT to PartShape(0.05f, 0.71f, 0.17f, 0.85f, 0.03f),
        CarPart.TIRE_REAR_RIGHT to PartShape(0.83f, 0.71f, 0.95f, 0.85f, 0.03f),
    )

    /**
     * Texto para TalkBack y la leyenda visible: «Silueta del coche, vista desde arriba.», un grupo por nivel no OK
     * (PROBLEM, WARNING, UNKNOWN) con sus piezas, y «Todo lo demás, correcto.» o «Todo correcto.». Con [intro] =
     * [INTRO_3D], la de la vista 3D (#27).
     */
    fun description(states: Map<CarPart, PartState>, intro: String = INTRO): String {
        val sentences = mutableListOf(intro)
        for (level in listOf(StatusLevel.PROBLEM, StatusLevel.WARNING, StatusLevel.UNKNOWN)) {
            val parts = CarPart.entries.filter { states[it]?.level == level }
            if (parts.isEmpty()) continue
            val items = parts.joinToString(", ") { part ->
                "${partName(part)} (${states.getValue(part).text.replaceFirstChar { it.lowercase(Locale.ROOT) }})"
            }
            sentences += "${level.label}: $items."
        }
        val ok = states.values.count { it.level == StatusLevel.OK }
        when {
            ok > 0 && ok == states.size -> sentences += "Todo correcto."
            ok > 0 -> sentences += "Todo lo demás, correcto."
        }
        return sentences.joinToString(" ")
    }

    /** Nombre en español de la pieza («puerta delantera izquierda», «maletero»…). */
    fun partName(part: CarPart): String = when (part) {
        CarPart.HOOD -> "capó"
        CarPart.TRUNK -> "maletero"
        CarPart.SUNROOF -> "techo solar"
        CarPart.DOOR_FRONT_LEFT -> "puerta delantera izquierda"
        CarPart.DOOR_FRONT_RIGHT -> "puerta delantera derecha"
        CarPart.DOOR_REAR_LEFT -> "puerta trasera izquierda"
        CarPart.DOOR_REAR_RIGHT -> "puerta trasera derecha"
        CarPart.WINDOW_FRONT_LEFT -> "ventana delantera izquierda"
        CarPart.WINDOW_FRONT_RIGHT -> "ventana delantera derecha"
        CarPart.WINDOW_REAR_LEFT -> "ventana trasera izquierda"
        CarPart.WINDOW_REAR_RIGHT -> "ventana trasera derecha"
        CarPart.TIRE_FRONT_LEFT -> "neumático delantero izquierdo"
        CarPart.TIRE_FRONT_RIGHT -> "neumático delantero derecho"
        CarPart.TIRE_REAR_LEFT -> "neumático trasero izquierdo"
        CarPart.TIRE_REAR_RIGHT -> "neumático trasero derecho"
    }

    /** La frase con la que empieza [description]; la leyenda visible la omite. */
    const val INTRO = "Silueta del coche, vista desde arriba."

    /** La primera frase en la vista 3D de Inicio (#27). */
    const val INTRO_3D = "Vista del coche en 3D."

    /** Mismos textos que `StatusFormat.doorRow`. */
    private fun door(door: Door): PartState = when {
        door.open == true -> PartState(StatusLevel.PROBLEM, "Abierta")
        door.locked == false -> PartState(StatusLevel.WARNING, if (door.open == false) "Cerrada, sin llave" else "Sin llave")
        door.open == false && door.locked == true -> PartState(StatusLevel.OK, "Cerrada, con llave")
        door.open == false -> PartState(StatusLevel.OK, "Cerrada")
        door.locked == true -> PartState(StatusLevel.OK, "Con llave")
        else -> PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING)
    }

    /** Capó y maletero. */
    private fun hatch(open: Boolean?): PartState = when (open) {
        true -> PartState(StatusLevel.PROBLEM, "Abierto")
        false -> PartState(StatusLevel.OK, "Cerrado")
        null -> PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING)
    }

    /** Ventanas y techo solar. */
    private fun pane(open: Boolean?, feminine: Boolean): PartState = when (open) {
        true -> PartState(StatusLevel.WARNING, if (feminine) "Abierta" else "Abierto")
        false -> PartState(StatusLevel.OK, if (feminine) "Cerrada" else "Cerrado")
        null -> PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING)
    }

    /** Con unidad válida y presión, « · <n> <unidad>» como en «Estado». */
    private fun tire(tire: Tire, unit: PressureUnit?): PartState {
        val state = when (tire.lowPressureWarning) {
            true -> PartState(StatusLevel.PROBLEM, "Presión baja")
            false -> PartState(StatusLevel.OK, "Sin aviso")
            null -> PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING)
        }
        val pressure = tire.pressure
        if (unit == null || pressure == null) return state
        return state.copy(text = "${state.text} · ${number(pressure)} ${pressureUnit(unit)}")
    }

    private fun pressureUnit(unit: PressureUnit): String = when (unit) {
        PressureUnit.PSI -> "psi"
        PressureUnit.KPA -> "kPa"
        PressureUnit.BAR -> "bar"
    }
}
