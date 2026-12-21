package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.Door
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.Tire
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA3, CA5, CA6, CA13 y CA15 de #21: CarDiagram con las fixtures sintéticas. */
class CarDiagramTest {

    private val ice = status("carstatus_latest_ice.json")
    private val noCcs2 = status("carstatus_latest_no_ccs2.json")

    /** CA3. */
    @Test
    fun nullStatusAllUnknownNoSunroof() {
        val states = CarDiagram.states(null)
        assertEquals(CarPart.entries.size - 1, states.size)
        assertFalse(CarPart.SUNROOF in states)
        assertTrue(states.values.all { it == PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING) })
    }

    /** CA5: puerta abierta = PROBLEM; sin llave = WARNING; el resto, con el texto de «Estado». */
    @Test
    fun doorStates() {
        val cases = mapOf(
            Door(open = true, locked = true) to PartState(StatusLevel.PROBLEM, "Abierta"),
            Door(open = true, locked = false) to PartState(StatusLevel.PROBLEM, "Abierta"),
            Door(open = true, locked = null) to PartState(StatusLevel.PROBLEM, "Abierta"),
            Door(open = false, locked = false) to PartState(StatusLevel.WARNING, "Cerrada, sin llave"),
            Door(open = null, locked = false) to PartState(StatusLevel.WARNING, "Sin llave"),
            Door(open = false, locked = true) to PartState(StatusLevel.OK, "Cerrada, con llave"),
            Door(open = false, locked = null) to PartState(StatusLevel.OK, "Cerrada"),
            Door(open = null, locked = true) to PartState(StatusLevel.OK, "Con llave"),
            Door(open = null, locked = null) to PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING),
        )
        for ((door, expected) in cases) {
            val states = CarDiagram.states(ice.copy(doors = ice.doors.copy(rearLeft = door)))
            assertEquals(door.toString(), expected, states[CarPart.DOOR_REAR_LEFT])
        }
    }

    /** CA5. */
    @Test
    fun windowsHoodTrunk() {
        val s = ice.copy(
            windows = ice.windows.copy(frontLeftOpen = true, rearRightOpen = null),
            hoodOpen = null,
            trunkOpen = true,
        )
        val states = CarDiagram.states(s)
        assertEquals(PartState(StatusLevel.WARNING, "Abierta"), states[CarPart.WINDOW_FRONT_LEFT])
        assertEquals(PartState(StatusLevel.OK, "Cerrada"), states[CarPart.WINDOW_FRONT_RIGHT])
        assertEquals(PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING), states[CarPart.WINDOW_REAR_RIGHT])
        assertEquals(PartState(StatusLevel.PROBLEM, "Abierto"), states[CarPart.TRUNK])
        assertEquals(PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING), states[CarPart.HOOD])
        assertEquals(PartState(StatusLevel.OK, "Cerrado"), CarDiagram.states(ice)[CarPart.HOOD])
    }

    /** CA6. */
    @Test
    fun sunroofOnlyIfReported() {
        assertEquals(PartState(StatusLevel.OK, "Cerrado"), CarDiagram.states(ice)[CarPart.SUNROOF])
        assertEquals(PartState(StatusLevel.WARNING, "Abierto"), CarDiagram.states(ice.copy(sunroofOpen = true))[CarPart.SUNROOF])
        val states = CarDiagram.states(noCcs2)
        assertFalse(CarPart.SUNROOF in states)
        assertEquals(CarPart.entries.size - 1, states.size)
        assertFalse(CarDiagram.description(states).contains("techo"))
    }

    @Test
    fun tireTextWithPressure() {
        val states = CarDiagram.states(ice)
        assertEquals(PartState(StatusLevel.OK, "Sin aviso · 36 psi"), states[CarPart.TIRE_FRONT_LEFT])
        assertEquals(PartState(StatusLevel.PROBLEM, "Presión baja · 28 psi"), states[CarPart.TIRE_REAR_RIGHT])
        val noPressure = ice.copy(tires = ice.tires.copy(frontLeft = Tire(lowPressureWarning = null, pressure = null)))
        assertEquals(PartState(StatusLevel.UNKNOWN, StatusFormat.NO_READING), CarDiagram.states(noPressure)[CarPart.TIRE_FRONT_LEFT])
    }

    /** no_ccs2 manda el código de unidad 3 (sin sensor por rueda) y ninguna presión: solo el aviso. */
    @Test
    fun tireTextWithoutPressure() {
        val states = CarDiagram.states(noCcs2)
        for (part in listOf(CarPart.TIRE_FRONT_LEFT, CarPart.TIRE_FRONT_RIGHT) + listOf(CarPart.TIRE_REAR_LEFT, CarPart.TIRE_REAR_RIGHT)) {
            assertEquals(part.name, PartState(StatusLevel.OK, "Sin aviso"), states[part])
        }
        val withValue = noCcs2.copy(tires = noCcs2.tires.copy(frontLeft = Tire(lowPressureWarning = true, pressure = 30.0)))
        assertEquals(PartState(StatusLevel.PROBLEM, "Presión baja"), CarDiagram.states(withValue)[CarPart.TIRE_FRONT_LEFT])
    }

    /** CA15. */
    @Test
    fun shapesCoverAllPartsInsideBox() {
        assertEquals(CarPart.entries.toSet(), CarDiagram.shapes.keys)
        val all = CarDiagram.shapes.values + CarDiagram.body
        for (shape in all) {
            for (v in listOf(shape.left, shape.top) + listOf(shape.right, shape.bottom)) {
                assertTrue("$shape fuera de la caja", v in 0f..1f)
            }
            assertTrue("$shape: left < right", shape.left < shape.right)
            assertTrue("$shape: top < bottom", shape.top < shape.bottom)
            assertTrue("$shape: corner", shape.corner >= 0f)
        }
        val left = listOf(CarPart.DOOR_FRONT_LEFT, CarPart.DOOR_REAR_LEFT) + listOf(CarPart.WINDOW_FRONT_LEFT, CarPart.TIRE_FRONT_LEFT)
        val right = listOf(CarPart.DOOR_FRONT_RIGHT, CarPart.DOOR_REAR_RIGHT) + listOf(CarPart.WINDOW_FRONT_RIGHT, CarPart.TIRE_FRONT_RIGHT)
        for (part in left) assertTrue("$part a la izquierda", CarDiagram.shapes.getValue(part).right <= 0.5f)
        for (part in right) assertTrue("$part a la derecha", CarDiagram.shapes.getValue(part).left >= 0.5f)
        val hood = CarDiagram.shapes.getValue(CarPart.HOOD)
        val trunk = CarDiagram.shapes.getValue(CarPart.TRUNK)
        assertTrue("capó por encima del maletero", hood.bottom < trunk.top)
        val front = CarDiagram.shapes.getValue(CarPart.DOOR_FRONT_LEFT)
        val rear = CarDiagram.shapes.getValue(CarPart.DOOR_REAR_LEFT)
        assertTrue("puerta delantera por encima de la trasera", front.bottom <= rear.top)
        // Los neumáticos sobresalen de la carrocería.
        assertTrue(CarDiagram.shapes.getValue(CarPart.TIRE_FRONT_LEFT).left < CarDiagram.body.left)
        assertTrue(CarDiagram.shapes.getValue(CarPart.TIRE_REAR_RIGHT).right > CarDiagram.body.right)
    }

    /** CA5: orden PROBLEM, WARNING, UNKNOWN y la frase final. */
    @Test
    fun descriptionGroupsByLevel() {
        val s = ice.copy(
            trunkOpen = true,
            doors = ice.doors.copy(rearRight = Door(open = true, locked = false)),
            windows = ice.windows.copy(frontLeftOpen = true),
            hoodOpen = null,
        )
        val text = CarDiagram.description(CarDiagram.states(s))
        assertEquals(
            CarDiagram.INTRO +
                " Problema: maletero (abierto), puerta trasera derecha (abierta), neumático trasero derecho (presión baja · 28 psi)." +
                " Aviso: ventana delantera izquierda (abierta)." +
                " Sin lectura: capó (sin lectura)." +
                " Todo lo demás, correcto.",
            text,
        )
        assertEquals(CarDiagram.INTRO, CarDiagram.description(emptyMap()))
        val unknown = CarDiagram.description(CarDiagram.states(null))
        assertTrue(unknown.startsWith(CarDiagram.INTRO + " Sin lectura: capó (sin lectura), maletero (sin lectura),"))
        assertFalse(unknown.contains("correcto"))
    }

    /** #27: la vista 3D cambia solo la primera frase. */
    @Test
    fun descriptionWith3dIntro() {
        assertEquals("Vista del coche en 3D.", CarDiagram.INTRO_3D)
        for (status in listOf(noCcs2, ice, null)) {
            val states = CarDiagram.states(status)
            val solid = CarDiagram.description(states, CarDiagram.INTRO_3D)
            assertTrue(solid.startsWith(CarDiagram.INTRO_3D + " "))
            assertEquals(CarDiagram.description(states).removePrefix(CarDiagram.INTRO), solid.removePrefix(CarDiagram.INTRO_3D))
        }
        val flat = CarDiagram.description(CarDiagram.states(ice))
        val solid = CarDiagram.description(CarDiagram.states(ice), CarDiagram.INTRO_3D)
        assertEquals(flat.removePrefix(CarDiagram.INTRO), solid.removePrefix(CarDiagram.INTRO_3D))
    }

    @Test
    fun descriptionAllOk() {
        val states = CarDiagram.states(noCcs2)
        assertTrue(states.values.all { it.level == StatusLevel.OK })
        assertEquals(CarDiagram.INTRO + " Todo correcto.", CarDiagram.description(states))
    }

    /** CA13 (S6): el texto de la pieza no sale en toString. */
    @Test
    fun partStateHidesText() {
        val state = PartState(StatusLevel.PROBLEM, "Presión baja · 28 psi")
        assertEquals("PartState(level=PROBLEM)", state.toString())
        val all = CarDiagram.states(ice).values.joinToString(" ") { it.toString() }
        assertFalse("dígito en un toString", all.any { it.isDigit() })
        assertFalse(all.contains("psi"))
        assertFalse(all.contains("Abiert"))
    }

    private fun status(name: String): VehicleStatus =
        (KiaResponseParser.parseCarStatus(Fixtures.read(name)) as ApiResult.Success).value
}
