package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.ui.theme.AppColors
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA18-CA20 de #27: cámara, proyección de los anclajes, giro inicial y aspecto de cada pieza. */
class CarSceneModelTest {

    private val camera = OrbitCamera(CarSceneModel.DEFAULT_YAW)
    private val palette = AppColors.Dark

    @Test
    fun anchorsCoverAllParts() {
        assertEquals(CarPart.entries.toSet(), CarSceneModel.anchors.keys)
        for ((part, anchor) in CarSceneModel.anchors) {
            val n = anchor.second
            val length = kotlin.math.sqrt(n.x * n.x + n.y * n.y + n.z * n.z)
            assertTrue("$part: normal", length in 0.9f..1.1f)
        }
    }

    @Test
    fun projectTargetIsCenter() {
        for (yaw in listOf(0f, 35f, -120f, 180f)) {
            val p = CarSceneModel.project(CarSceneModel.TARGET, Vec3(0f, 1f, 0f), OrbitCamera(yaw), 1.6f)
            assertEquals(0.5f, p.x, 0.0001f)
            assertEquals(0.5f, p.y, 0.0001f)
        }
        val eye = CarSceneModel.eye(OrbitCamera(0f, pitchDeg = 0f, distance = 10f))
        assertEquals(0f, eye.x, 0.0001f)
        assertEquals(0.6f, eye.y, 0.0001f)
        assertEquals(10f, eye.z, 0.0001f)
    }

    /** CA18. */
    @Test
    fun defaultYawShowsLeftDoors() {
        assertTrue(project(CarPart.DOOR_FRONT_LEFT, camera).facing)
        assertTrue(project(CarPart.DOOR_REAR_LEFT, camera).facing)
        assertFalse(project(CarPart.DOOR_FRONT_RIGHT, camera).facing)
        assertFalse(project(CarPart.DOOR_REAR_RIGHT, camera).facing)
        assertTrue(project(CarPart.HOOD, camera).facing)
    }

    /** CA18. */
    @Test
    fun mirroredYawShowsRightDoors() {
        val mirrored = OrbitCamera(-CarSceneModel.DEFAULT_YAW)
        assertTrue(project(CarPart.DOOR_FRONT_RIGHT, mirrored).facing)
        assertFalse(project(CarPart.DOOR_FRONT_LEFT, mirrored).facing)
        val left = project(CarPart.DOOR_FRONT_LEFT, camera)
        val right = project(CarPart.DOOR_FRONT_RIGHT, mirrored)
        assertEquals(1f - left.x, right.x, 0.0001f)
        assertEquals(left.y, right.y, 0.0001f)
    }

    /** CA18: con cualquier giro, los anclajes visibles caen dentro de la vista. */
    @Test
    fun visibleAnchorsInsideView() {
        for (yaw in -180..180 step 15) {
            val cam = OrbitCamera(yaw.toFloat())
            for (part in CarPart.entries) {
                val p = project(part, cam)
                if (!p.facing) continue
                assertTrue("$part a $yaw°: x=${p.x}", p.x in 0.02f..0.98f)
                assertTrue("$part a $yaw°: y=${p.y}", p.y in 0.02f..0.98f)
            }
        }
    }

    /** Una vista más estrecha separa más los puntos en horizontal: la proporción entra en la proyección. */
    @Test
    fun projectionMatchesAspect() {
        val wide = project(CarPart.DOOR_FRONT_LEFT, camera, 2f)
        val narrow = project(CarPart.DOOR_FRONT_LEFT, camera, 1f)
        assertEquals((narrow.x - 0.5f) / 2f, wide.x - 0.5f, 0.0001f)
        assertEquals(narrow.y, wide.y, 0.0001f)
    }

    /** CA19. */
    @Test
    fun initialYawFollowsProblems() {
        val ok = CarPart.entries.associateWith { PartState(StatusLevel.OK, "") }
        assertEquals(CarSceneModel.DEFAULT_YAW, CarSceneModel.initialYaw(ok), 0f)
        val right = ok + (CarPart.DOOR_REAR_RIGHT to PartState(StatusLevel.PROBLEM, ""))
        assertEquals(-CarSceneModel.DEFAULT_YAW, CarSceneModel.initialYaw(right), 0f)
        val left = right + (CarPart.WINDOW_FRONT_LEFT to PartState(StatusLevel.WARNING, "")) +
            (CarPart.TIRE_REAR_LEFT to PartState(StatusLevel.PROBLEM, ""))
        assertEquals(CarSceneModel.DEFAULT_YAW, CarSceneModel.initialYaw(left), 0f)
        val trunk = ok + (CarPart.TRUNK to PartState(StatusLevel.PROBLEM, ""))
        assertEquals(180f - CarSceneModel.DEFAULT_YAW, CarSceneModel.initialYaw(trunk), 0f)
        val unknown = ok + (CarPart.DOOR_FRONT_RIGHT to PartState(StatusLevel.UNKNOWN, ""))
        assertEquals(CarSceneModel.DEFAULT_YAW, CarSceneModel.initialYaw(unknown), 0f)
    }

    /** Revisión de #27 (hallazgo 5): el coche gira solo con una lectura nueva, no al entrar en Inicio. */
    @Test
    fun spinsOnlyOnNewReading() {
        assertFalse("Entrar sin lectura", CarSceneModel.shouldSpin(null, null, animate = true))
        assertFalse("Entrar con la lectura que ya había", CarSceneModel.shouldSpin(1_000L, 1_000L, animate = true))
        assertTrue("Primera lectura en Inicio", CarSceneModel.shouldSpin(null, 1_000L, animate = true))
        assertTrue("Actualizar en Inicio", CarSceneModel.shouldSpin(1_000L, 2_000L, animate = true))
        assertFalse("Sin animaciones", CarSceneModel.shouldSpin(null, 1_000L, animate = false))
        assertFalse("La lectura se pierde", CarSceneModel.shouldSpin(1_000L, null, animate = true))
    }

    @Test
    fun normalizeYawRange() {
        assertEquals(180f, CarSceneModel.normalizeYaw(180f), 0f)
        assertEquals(180f, CarSceneModel.normalizeYaw(-180f), 0f)
        assertEquals(-170f, CarSceneModel.normalizeYaw(190f), 0.0001f)
        assertEquals(10f, CarSceneModel.normalizeYaw(730f), 0.0001f)
        assertEquals(-35f, CarSceneModel.normalizeYaw(-35f), 0f)
        assertEquals(0f, CarSceneModel.normalizeYaw(360f), 0f)
    }

    /** CA20. */
    @Test
    fun lookOkHasNoMarker() {
        for (level in listOf(StatusLevel.OK, StatusLevel.INFO)) {
            val look = CarSceneModel.look(CarPart.DOOR_FRONT_LEFT, PartState(level, ""), palette)
            assertEquals(PartLook(palette.carPaint, null, 0f, ghost = false, marker = null, visible = true), look)
        }
        assertEquals(palette.carGlass, CarSceneModel.look(CarPart.WINDOW_REAR_RIGHT, PartState(StatusLevel.OK, ""), palette).baseColor)
        assertEquals(palette.carTire, CarSceneModel.look(CarPart.TIRE_FRONT_LEFT, PartState(StatusLevel.OK, ""), palette).baseColor)
    }

    /** CA20. */
    @Test
    fun lookWarningAndProblem() {
        val warning = CarSceneModel.look(CarPart.HOOD, PartState(StatusLevel.WARNING, ""), palette)
        assertEquals(palette.warning, warning.emissive)
        assertEquals(0.6f, warning.emissiveStrength, 0f)
        assertEquals(MarkerKind.WARNING, warning.marker)
        assertFalse(warning.ghost)
        val problem = CarSceneModel.look(CarPart.TRUNK, PartState(StatusLevel.PROBLEM, ""), palette)
        assertEquals(palette.problem, problem.emissive)
        assertEquals(1f, problem.emissiveStrength, 0f)
        assertEquals(MarkerKind.PROBLEM, problem.marker)
    }

    /** CA20. */
    @Test
    fun lookUnknownIsGhost() {
        val look = CarSceneModel.look(CarPart.TIRE_REAR_RIGHT, PartState(StatusLevel.UNKNOWN, ""), palette)
        assertTrue(look.ghost)
        assertNull(look.marker)
        assertNull(look.emissive)
        assertTrue(look.visible)
    }

    /** CA20: sin dato del techo solar, el panel se pinta como el techo, sin marcador ni fantasma. */
    @Test
    fun sunroofMissingPaintsRoof() {
        val look = CarSceneModel.look(CarPart.SUNROOF, null, palette)
        assertEquals(PartLook(palette.carPaint, null, 0f, ghost = false, marker = null, visible = true), look)
        val reported = CarSceneModel.look(CarPart.SUNROOF, PartState(StatusLevel.OK, ""), palette)
        assertEquals(palette.carGlass, reported.baseColor)
    }

    private fun project(part: CarPart, cam: OrbitCamera, aspect: Float = 1.6f): ScreenPoint {
        val (point, normal) = CarSceneModel.anchors.getValue(part)
        return CarSceneModel.project(point, normal, cam, aspect)
    }
}
