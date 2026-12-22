package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.ui.theme.Palette
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Metros, ejes glTF: +Y arriba, +Z delante, +X izquierda. */
data class Vec3(val x: Float, val y: Float, val z: Float)

/** Cámara orbital alrededor de [CarSceneModel.TARGET]: [yawDeg] 0 = de frente, positivo hacia la izquierda del coche. */
data class OrbitCamera(val yawDeg: Float, val pitchDeg: Float = 22f, val distance: Float = 9.5f, val fovDeg: Float = 28f)

/** Marcador sobre una pieza: icono de aviso o de problema (nunca solo el color). */
enum class MarkerKind { WARNING, PROBLEM }

/** Lo que se pinta en una pieza. Colores ARGB; no lleva datos del coche, solo colores y el nivel hecho marcador. */
data class PartLook(
    val baseColor: Long,
    val emissive: Long?,
    val emissiveStrength: Float,
    val ghost: Boolean,
    val marker: MarkerKind?,
    val visible: Boolean,
)

/** x, y en 0..1 de la vista (origen arriba a la izquierda); facing = la cara del anclaje mira a la cámara. */
data class ScreenPoint(val x: Float, val y: Float, val facing: Boolean)

/**
 * Lo puro de la vista 3D de Inicio (#27): cámara, proyección de los anclajes de los marcadores (misma convención que
 * `Camera.lookAt` + `setProjection(fov, aspect, NEAR, FAR, Fov.VERTICAL)` de Filament), el aspecto de cada pieza según
 * su estado y el giro inicial. Sin `android.*` ni Filament: se prueba en JVM. Los anclajes salen del modelo generado por
 * `tools/car-model/generate_car_glb.py` (CarModelGlbTest comprueba que caen sobre su pieza).
 */
data class FloorEllipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float)

object CarSceneModel {
    const val PRIMER = 0xFF7E858CL

    fun floorEllipse(aspect: Float, camera: OrbitCamera = OrbitCamera(0f)): FloorEllipse =
        project(TARGET, TARGET, camera, aspect).let { FloorEllipse(it.x, it.y, 0.1f, 0.1f) }

    fun unknownColor(part: CarPart, palette: Palette): Long = baseColor(part, palette)

    fun tinted(palette: Palette, level: StatusLevel): Long = if (level == StatusLevel.OK) 0L else palette.carPaint

    fun looks(states: Map<CarPart, PartState>, palette: Palette, hasReading: Boolean): Map<CarPart, PartLook> =
        if (hasReading) emptyMap() else CarPart.entries.associateWith { look(it, states[it], palette) }

    /** Tres cuartos delantero izquierdo. */
    const val DEFAULT_YAW = 35f
    const val DEG_PER_DP = 0.5f
    const val NEAR = 0.1f
    const val FAR = 50f
    val TARGET = Vec3(0f, 0.6f, 0f)

    /** Punto de anclaje del marcador de cada pieza (sobre su superficie) y su normal hacia fuera. Las 15 de CarPart. */
    val anchors: Map<CarPart, Pair<Vec3, Vec3>> = mapOf(
        CarPart.HOOD to (Vec3(0f, 0.96f, 1.5f) to Vec3(0f, 0.96f, 0.29f)),
        CarPart.TRUNK to (Vec3(0f, 1.07f, -1.75f) to Vec3(0f, 0.96f, -0.28f)),
        CarPart.SUNROOF to (Vec3(0f, 1.48f, -0.17f) to Vec3(0f, 1f, 0f)),
        CarPart.DOOR_FRONT_LEFT to (Vec3(0.9f, 0.65f, 0.43f) to Vec3(1f, 0.05f, 0f)),
        CarPart.DOOR_FRONT_RIGHT to (Vec3(-0.9f, 0.65f, 0.43f) to Vec3(-1f, 0.05f, 0f)),
        CarPart.DOOR_REAR_LEFT to (Vec3(0.9f, 0.65f, -0.49f) to Vec3(1f, 0.05f, 0f)),
        CarPart.DOOR_REAR_RIGHT to (Vec3(-0.9f, 0.65f, -0.49f) to Vec3(-1f, 0.05f, 0f)),
        CarPart.WINDOW_FRONT_LEFT to (Vec3(0.74f, 1.19f, 0.3f) to Vec3(0.95f, 0.3f, 0f)),
        CarPart.WINDOW_FRONT_RIGHT to (Vec3(-0.74f, 1.19f, 0.3f) to Vec3(-0.95f, 0.3f, 0f)),
        CarPart.WINDOW_REAR_LEFT to (Vec3(0.74f, 1.19f, -0.47f) to Vec3(0.95f, 0.3f, 0f)),
        CarPart.WINDOW_REAR_RIGHT to (Vec3(-0.74f, 1.19f, -0.47f) to Vec3(-0.95f, 0.3f, 0f)),
        CarPart.TIRE_FRONT_LEFT to (Vec3(0.87f, 0.58f, 1.3f) to Vec3(1f, 0f, 0f)),
        CarPart.TIRE_FRONT_RIGHT to (Vec3(-0.87f, 0.58f, 1.3f) to Vec3(-1f, 0f, 0f)),
        CarPart.TIRE_REAR_LEFT to (Vec3(0.87f, 0.58f, -1.3f) to Vec3(1f, 0f, 0f)),
        CarPart.TIRE_REAR_RIGHT to (Vec3(-0.87f, 0.58f, -1.3f) to Vec3(-1f, 0f, 0f)),
    )

    fun eye(camera: OrbitCamera): Vec3 {
        val yaw = Math.toRadians(camera.yawDeg.toDouble())
        val pitch = Math.toRadians(camera.pitchDeg.toDouble())
        val d = camera.distance.toDouble()
        return Vec3(
            (TARGET.x + d * sin(yaw) * cos(pitch)).toFloat(),
            (TARGET.y + d * sin(pitch)).toFloat(),
            (TARGET.z + d * cos(yaw) * cos(pitch)).toFloat(),
        )
    }

    /** Misma convención que Camera.lookAt + setProjection(fov, aspect, NEAR, FAR, Fov.VERTICAL) de Filament. */
    fun project(point: Vec3, normal: Vec3, camera: OrbitCamera, aspect: Float): ScreenPoint {
        val eye = eye(camera)
        val forward = normalize(sub(TARGET, eye))
        val side = normalize(cross(forward, Vec3(0f, 1f, 0f)))
        val up = cross(side, forward)
        val rel = sub(point, eye)
        val depth = dot(rel, forward)
        val halfTan = tan(Math.toRadians(camera.fovDeg / 2.0)).toFloat()
        val safeDepth = if (depth > NEAR) depth else NEAR
        val ndcX = dot(rel, side) / (safeDepth * halfTan * aspect)
        val ndcY = dot(rel, up) / (safeDepth * halfTan)
        val facing = depth > NEAR && dot(normal, sub(eye, point)) > 0f
        return ScreenPoint((ndcX + 1f) / 2f, (1f - ndcY) / 2f, facing)
    }

    /**
     * Aspecto de [part]: OK e INFO con su color base; WARNING y PROBLEM con brillo del color del nivel y marcador;
     * UNKNOWN en «fantasma» (translúcida). Sin estado: el techo solar se pinta como el techo; cualquier otra pieza (no
     * debería pasar), como sin lectura.
     */
    fun look(part: CarPart, state: PartState?, palette: Palette): PartLook {
        val base = baseColor(part, palette)
        if (state == null) {
            return if (part == CarPart.SUNROOF) {
                PartLook(palette.carPaint, null, 0f, ghost = false, marker = null, visible = true)
            } else {
                PartLook(base, null, 0f, ghost = true, marker = null, visible = true)
            }
        }
        return when (state.level) {
            StatusLevel.OK, StatusLevel.INFO -> PartLook(base, null, 0f, ghost = false, marker = null, visible = true)
            StatusLevel.WARNING -> PartLook(base, palette.warning, WARNING_GLOW, ghost = false, marker = MarkerKind.WARNING, visible = true)
            StatusLevel.PROBLEM -> PartLook(base, palette.problem, PROBLEM_GLOW, ghost = false, marker = MarkerKind.PROBLEM, visible = true)
            StatusLevel.UNKNOWN -> PartLook(base, null, 0f, ghost = true, marker = null, visible = true)
        }
    }

    /**
     * Giro inicial: hacia el lado con más avisos y problemas (izquierda +[DEFAULT_YAW], derecha −[DEFAULT_YAW]); si solo
     * hay en el maletero, desde atrás (180 − [DEFAULT_YAW]).
     */
    fun initialYaw(states: Map<CarPart, PartState>): Float {
        val flagged = states.filterValues { it.level == StatusLevel.WARNING || it.level == StatusLevel.PROBLEM }.keys
        if (flagged.isEmpty()) return DEFAULT_YAW
        if (flagged.all { it in REAR_ONLY }) return 180f - DEFAULT_YAW
        val left = flagged.count { it.name.endsWith("_LEFT") }
        val right = flagged.count { it.name.endsWith("_RIGHT") }
        return if (right > left) -DEFAULT_YAW else DEFAULT_YAW
    }

    /**
     * Giro de entrada (#27): solo si hay animaciones y llega una lectura distinta de la que se mostraba ([previous] es la
     * de la entrada en Inicio o la última que giró). Sin lectura, o con la misma, no gira.
     */
    fun shouldSpin(previous: Long?, current: Long?, animate: Boolean): Boolean =
        animate && current != null && current != previous

    /** En (−180, 180]. */
    fun normalizeYaw(yaw: Float): Float {
        var y = yaw % 360f
        if (y > 180f) y -= 360f
        if (y <= -180f) y += 360f
        return y
    }

    private fun baseColor(part: CarPart, palette: Palette): Long = when (part) {
        CarPart.SUNROOF, CarPart.WINDOW_FRONT_LEFT, CarPart.WINDOW_FRONT_RIGHT, CarPart.WINDOW_REAR_LEFT,
        CarPart.WINDOW_REAR_RIGHT -> palette.carGlass
        CarPart.TIRE_FRONT_LEFT, CarPart.TIRE_FRONT_RIGHT, CarPart.TIRE_REAR_LEFT, CarPart.TIRE_REAR_RIGHT -> palette.carTire
        else -> palette.carPaint
    }

    private val REAR_ONLY = setOf(CarPart.TRUNK)
    private const val WARNING_GLOW = 0.6f
    private const val PROBLEM_GLOW = 1.0f

    private fun sub(a: Vec3, b: Vec3) = Vec3(a.x - b.x, a.y - b.y, a.z - b.z)
    private fun dot(a: Vec3, b: Vec3) = a.x * b.x + a.y * b.y + a.z * b.z
    private fun cross(a: Vec3, b: Vec3) = Vec3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)
    private fun normalize(a: Vec3): Vec3 {
        val l = sqrt(dot(a, a))
        return if (l == 0f) a else Vec3(a.x / l, a.y / l, a.z / l)
    }
}
