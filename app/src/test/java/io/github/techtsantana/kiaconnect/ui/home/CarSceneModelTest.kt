package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.ui.theme.AppColors
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CA18-CA20 de #27: cámara, proyección de los anclajes, giro inicial y aspecto de cada pieza. CA7-CA9 y CA19 de #30:
 * encuadre, óvalo de suelo, tintes, piezas sin dato y coche sin lectura.
 */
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
        assertEquals(CarSceneModel.TARGET.y, eye.y, 0.0001f)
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
        // #30: la pintura va teñida del color del nivel; el cristal y el neumático conservan el suyo.
        for (each in listOf(AppColors.Dark, AppColors.Light)) {
            for (level in FLAGGED) {
                assertEquals(CarSceneModel.tinted(each, level), CarSceneModel.look(CarPart.HOOD, PartState(level, ""), each).baseColor)
                assertEquals(each.carGlass, CarSceneModel.look(CarPart.WINDOW_FRONT_LEFT, PartState(level, ""), each).baseColor)
                assertEquals(each.carTire, CarSceneModel.look(CarPart.TIRE_FRONT_LEFT, PartState(level, ""), each).baseColor)
            }
        }
    }

    /** CA20. */
    @Test
    fun lookUnknownIsGhost() {
        val look = CarSceneModel.look(CarPart.TIRE_REAR_RIGHT, PartState(StatusLevel.UNKNOWN, ""), palette)
        assertTrue(look.ghost)
        assertNull(look.marker)
        assertNull(look.emissive)
        assertTrue(look.visible)
        assertEquals(CarSceneModel.unknownColor(CarPart.TIRE_REAR_RIGHT, palette), look.baseColor)
    }

    /** CA20: sin dato del techo solar, el panel se pinta como el techo, sin marcador ni fantasma. */
    @Test
    fun sunroofMissingPaintsRoof() {
        val states = allParts(StatusLevel.OK) - CarPart.SUNROOF
        val look = CarSceneModel.looks(states, palette, hasReading = true).getValue(CarPart.SUNROOF)
        assertEquals(PartLook(palette.carPaint, null, 0f, ghost = false, marker = null, visible = true), look)
        val reported = CarSceneModel.look(CarPart.SUNROOF, PartState(StatusLevel.OK, ""), palette)
        assertEquals(palette.carGlass, reported.baseColor)
    }

    /** CA7 de #30: la caja del coche (sin la sombra) cabe en la vista con cualquier giro y la llena a 35°. */
    @Test
    fun carFillsFrame() {
        val up = Vec3(0f, 1f, 0f)
        fun corners(yaw: Float): List<ScreenPoint> = listOf(-1.025f, 1.025f).flatMap { x ->
            listOf(0f, 1.62f).flatMap { y ->
                listOf(-2.13f, 2.13f).map { z -> CarSceneModel.project(Vec3(x, y, z), up, OrbitCamera(yaw), 1.6f) }
            }
        }
        assertEquals(15f, camera.pitchDeg, 0f)
        assertEquals(8f, camera.distance, 0f)
        for (yaw in -180..180 step 15) {
            for (p in corners(yaw.toFloat())) {
                assertTrue("a $yaw°: x=${p.x}", p.x in 0.02f..0.98f)
                assertTrue("a $yaw°: y=${p.y}", p.y in 0.02f..0.98f)
            }
        }
        val xs = corners(CarSceneModel.DEFAULT_YAW).map { it.x }
        assertTrue("Ancho a 35°: ${xs.max() - xs.min()}", xs.max() - xs.min() >= 0.55f)
    }

    /** CA19 de #30: con cualquier giro, el suelo de la sombra cae dentro del óvalo. */
    @Test
    fun floorEllipseCoversShadow() {
        val ellipse = CarSceneModel.floorEllipse(1.6f)
        for (yaw in -180..180 step 15) {
            for (degrees in 0 until 360 step 5) {
                val angle = Math.toRadians(degrees.toDouble())
                val point = Vec3((2.36 * kotlin.math.sin(angle)).toFloat(), 0f, (2.36 * kotlin.math.cos(angle)).toFloat())
                val p = CarSceneModel.project(point, Vec3(0f, 1f, 0f), OrbitCamera(yaw.toFloat()), 1.6f)
                val distance = kotlin.math.hypot((p.x - ellipse.cx) / ellipse.rx, (p.y - ellipse.cy) / ellipse.ry)
                assertTrue("giro $yaw°, punto $degrees°: $distance", distance <= 1f)
            }
        }
    }

    /** CA19 de #30. */
    @Test
    fun floorEllipseIsFlat() {
        val ellipse = CarSceneModel.floorEllipse(1.6f)
        assertEquals(0.5f, ellipse.cx, 0.0001f)
        assertTrue("ry=${ellipse.ry} rx=${ellipse.rx}", ellipse.ry > 0f && ellipse.ry < ellipse.rx)
        assertTrue("cy=${ellipse.cy}", ellipse.cy > 0.5f)
        assertEquals("No depende del giro", ellipse, CarSceneModel.floorEllipse(1.6f, OrbitCamera(120f)))
    }

    /** CA9 de #30: el tinte se separa del blanco y los dos niveles se distinguen. */
    @Test
    fun flaggedPartsTinted() {
        for (each in listOf(AppColors.Dark, AppColors.Light)) {
            for (level in FLAGGED) {
                val distance = rgbDistance(CarSceneModel.tinted(each, level), each.carPaint)
                assertTrue("$level: $distance", distance >= 70.0)
            }
            assertTrue(CarSceneModel.tinted(each, StatusLevel.WARNING) != CarSceneModel.tinted(each, StatusLevel.PROBLEM))
        }
    }

    /** CA9 de #30 (S2, S15): con lectura, una pieza sin dato no se confunde con la misma pieza correcta. */
    @Test
    fun unknownStandsApart() {
        for (each in listOf(AppColors.Dark, AppColors.Light)) {
            val tints = FLAGGED.map { CarSceneModel.tinted(each, it) }
            for (part in CarPart.entries) {
                val unknown = CarSceneModel.unknownColor(part, each)
                val normal = CarSceneModel.look(part, PartState(StatusLevel.OK, ""), each).baseColor
                val glass = part == CarPart.SUNROOF || part.name.startsWith("WINDOW_")
                val painted = !glass && !part.name.startsWith("TIRE_")
                val ratio = AppColors.contrast(unknown, normal)
                assertTrue("$part: $ratio", ratio >= if (painted) 2.5 else 1.6)
                if (painted) assertEquals("$part", CarSceneModel.PRIMER, unknown)
                assertEquals("$part: alfa", if (glass) 0xE0L else 0xFFL, (unknown shr 24) and 0xFF)
                assertTrue("$part: igual que un tinte", tints.none { (it and 0xFFFFFF) == (unknown and 0xFFFFFF) })
            }
        }
    }

    /** CA8 de #30 (S10): el marcador se lee sobre la pintura blanca y sobre la pieza teñida, donde cae. */
    @Test
    fun markerStandsOutOnCarPaint() {
        for (each in listOf(AppColors.Dark, AppColors.Light)) {
            for (level in FLAGGED) {
                for (under in listOf(each.carPaint, CarSceneModel.tinted(each, level))) {
                    val chip = AppColors.contrast(each.surface, under)
                    val border = AppColors.contrast(AppColors.statusColor(each, level), under)
                    assertTrue("$level: $chip y $border", maxOf(chip, border) >= 3.0)
                }
            }
        }
    }

    /** CA9 y CA23 de #30 (P5): sin ninguna lectura, el coche va con su color normal y sin marcadores. */
    @Test
    fun unreadCarLooksNormal() {
        for (each in listOf(AppColors.Dark, AppColors.Light)) {
            val states = CarDiagram.states(null)
            assertTrue("Los estados siguen sin lectura", states.values.all { it.level == StatusLevel.UNKNOWN })
            val looks = CarSceneModel.looks(states, each, hasReading = false)
            assertEquals(CarPart.entries.toSet(), looks.keys)
            for ((part, look) in looks) {
                val expected = when {
                    part == CarPart.SUNROOF || part.name.startsWith("WINDOW_") -> each.carGlass
                    part.name.startsWith("TIRE_") -> each.carTire
                    else -> each.carPaint
                }
                assertEquals("$part", PartLook(expected, null, 0f, ghost = false, marker = null, visible = true), look)
            }
        }
    }

    /** S21 de #30: aunque no conste la lectura, un estado con dato nunca se tapa con el color normal. */
    @Test
    fun unreadCarKeepsFlaggedParts() {
        for (level in StatusLevel.entries - StatusLevel.UNKNOWN) {
            for ((part, look) in CarSceneModel.looks(allParts(level), palette, hasReading = false)) {
                assertEquals("$part $level", CarSceneModel.look(part, PartState(level, ""), palette), look)
            }
        }
    }

    /** CA9 de #30 (S12, S15, S21): con lectura, cada una de las 15 piezas sin dato se señala, y solo ella. */
    @Test
    fun readCarFlagsMissingParts() {
        for (each in listOf(AppColors.Dark, AppColors.Light)) {
            for (missing in CarPart.entries) {
                val states = allParts(StatusLevel.OK) + (missing to PartState(StatusLevel.UNKNOWN, ""))
                val looks = CarSceneModel.looks(states, each, hasReading = true)
                assertEquals(CarPart.entries.toSet(), looks.keys)
                for ((part, look) in looks) {
                    assertEquals("$part sin dato: $missing", part == missing, look.ghost)
                    assertNull(look.marker)
                    if (part == missing) assertEquals("$part", CarSceneModel.unknownColor(part, each), look.baseColor)
                }
            }
            val none = CarSceneModel.looks(allParts(StatusLevel.UNKNOWN), each, hasReading = true)
            assertTrue("Las 15 sin dato", none.size == 15 && none.values.all { it.ghost })
        }
    }

    private fun allParts(level: StatusLevel): Map<CarPart, PartState> = CarPart.entries.associateWith { PartState(level, "") }

    private fun rgbDistance(a: Long, b: Long): Double =
        kotlin.math.sqrt(listOf(16, 8, 0).sumOf { s -> (((a shr s) and 0xFF) - ((b shr s) and 0xFF)).toDouble().let { it * it } })

    private fun project(part: CarPart, cam: OrbitCamera, aspect: Float = 1.6f): ScreenPoint {
        val (point, normal) = CarSceneModel.anchors.getValue(part)
        return CarSceneModel.project(point, normal, cam, aspect)
    }

    private companion object {
        val FLAGGED = listOf(StatusLevel.WARNING, StatusLevel.PROBLEM)
    }
}
