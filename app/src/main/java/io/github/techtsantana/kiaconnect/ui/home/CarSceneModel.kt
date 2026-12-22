package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.ui.theme.AppColors
import io.github.techtsantana.kiaconnect.ui.theme.Palette
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Metros, ejes glTF: +Y arriba, +Z delante, +X izquierda. */
data class Vec3(val x: Float, val y: Float, val z: Float)

/** Cámara orbital alrededor de [CarSceneModel.TARGET]: [yawDeg] 0 = de frente, positivo hacia la izquierda del coche. */
data class OrbitCamera(val yawDeg: Float, val pitchDeg: Float = 15f, val distance: Float = 8.0f, val fovDeg: Float = 26f)

/** Marcador sobre una pieza: icono de aviso o de problema (nunca solo el color). */
enum class MarkerKind { WARNING, PROBLEM }

/**
 * Lo que se pinta en una pieza. Colores ARGB; no lleva datos del coche, solo colores y el nivel hecho marcador. [ghost]:
 * sin lectura; desde #30, en imprimación gris opaca o cristal escarchado, no translúcida.
 */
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

/** Óvalo del suelo en fracciones de la vista, como [ScreenPoint]: centro y semiejes (#30). */
data class FloorEllipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float)

/**
 * Lo puro de la vista 3D de Inicio (#27): cámara, proyección de los anclajes de los marcadores (misma convención que
 * `Camera.lookAt` + `setProjection(fov, aspect, NEAR, FAR, Fov.VERTICAL)` de Filament), el aspecto de cada pieza según
 * su estado y el giro inicial. Sin `android.*` ni Filament: se prueba en JVM. Los anclajes salen del modelo generado por
 * `tools/car-model/generate_car_glb.py` (CarModelGlbTest comprueba que caen sobre su pieza).
 */
object CarSceneModel {
    /** Tres cuartos delantero izquierdo. */
    const val DEFAULT_YAW = 35f
    const val DEG_PER_DP = 0.5f
    const val NEAR = 0.1f
    const val FAR = 50f
    val TARGET = Vec3(0f, 0.72f, 0f)

    /** Radio del disco de suelo, en metros: cubre la sombra del modelo (semieje mayor 2,363). */
    const val FLOOR_RADIUS = 2.6f

    /** Gris de la imprimación (#30): la pintura de una pieza sin dato cuando ya hay una lectura. */
    const val PRIMER = 0xFF7E858CL

    /** Cuánta imprimación llevan el neumático y el cristal sin dato. */
    const val PRIMER_MIX = 0.6f

    /** Punto de anclaje del marcador de cada pieza (sobre su superficie) y su normal hacia fuera. Las 15 de CarPart. */
    val anchors: Map<CarPart, Pair<Vec3, Vec3>> = mapOf(
        CarPart.HOOD to (Vec3(0f, 1.12f, 1.57f) to Vec3(0f, 0.99f, 0.12f)),
        CarPart.TRUNK to (Vec3(0f, 1.1f, -2.06f) to Vec3(0f, 0.34f, -0.94f)),
        CarPart.SUNROOF to (Vec3(0f, 1.61f, -0.32f) to Vec3(0f, 1f, -0.01f)),
        CarPart.DOOR_FRONT_LEFT to (Vec3(0.9f, 0.78f, 0.14f) to Vec3(1f, -0.05f, -0.01f)),
        CarPart.DOOR_FRONT_RIGHT to (Vec3(-0.9f, 0.78f, 0.14f) to Vec3(-1f, -0.05f, -0.01f)),
        CarPart.DOOR_REAR_LEFT to (Vec3(0.9f, 0.63f, -0.72f) to Vec3(1f, 0.01f, 0f)),
        CarPart.DOOR_REAR_RIGHT to (Vec3(-0.9f, 0.63f, -0.72f) to Vec3(-1f, 0.01f, 0f)),
        CarPart.WINDOW_FRONT_LEFT to (Vec3(0.75f, 1.4f, 0.32f) to Vec3(0.93f, 0.38f, 0.02f)),
        CarPart.WINDOW_FRONT_RIGHT to (Vec3(-0.75f, 1.4f, 0.32f) to Vec3(-0.93f, 0.38f, 0.02f)),
        CarPart.WINDOW_REAR_LEFT to (Vec3(0.79f, 1.31f, -0.58f) to Vec3(0.94f, 0.34f, 0f)),
        CarPart.WINDOW_REAR_RIGHT to (Vec3(-0.79f, 1.31f, -0.58f) to Vec3(-0.94f, 0.34f, 0f)),
        CarPart.TIRE_FRONT_LEFT to (Vec3(0.89f, 0.66f, 1.35f) to Vec3(0.96f, -0.29f, 0f)),
        CarPart.TIRE_FRONT_RIGHT to (Vec3(-0.89f, 0.66f, 1.35f) to Vec3(-0.96f, -0.29f, 0f)),
        CarPart.TIRE_REAR_LEFT to (Vec3(0.89f, 0.66f, -1.3f) to Vec3(0.96f, -0.29f, 0f)),
        CarPart.TIRE_REAR_RIGHT to (Vec3(-0.89f, 0.66f, -1.3f) to Vec3(-0.96f, -0.29f, 0f)),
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
     * Disco de suelo de radio [FLOOR_RADIUS] bajo el coche, proyectado (#30). La cámara gira alrededor del eje vertical que
     * pasa por su centro, así que se ve igual con cualquier giro: de [camera] solo cuentan la inclinación, la distancia y
     * el campo de visión. El centro del óvalo es el punto medio entre sus bordes lejano y cercano, que por la perspectiva
     * queda algo por debajo de la proyección del centro del disco.
     */
    fun floorEllipse(aspect: Float, camera: OrbitCamera = OrbitCamera(0f)): FloorEllipse {
        val fixed = camera.copy(yawDeg = 0f)
        val up = Vec3(0f, 1f, 0f)
        val left = project(Vec3(-FLOOR_RADIUS, 0f, 0f), up, fixed, aspect)
        val right = project(Vec3(FLOOR_RADIUS, 0f, 0f), up, fixed, aspect)
        val far = project(Vec3(0f, 0f, -FLOOR_RADIUS), up, fixed, aspect)
        val near = project(Vec3(0f, 0f, FLOOR_RADIUS), up, fixed, aspect)
        return FloorEllipse(
            cx = (left.x + right.x) / 2f,
            cy = (far.y + near.y) / 2f,
            rx = (right.x - left.x) / 2f,
            ry = (near.y - far.y) / 2f,
        )
    }

    /**
     * Color de una pieza sin dato cuando ya hay una lectura (#30): la pintura, en [PRIMER]; el neumático y el cristal, su
     * color mezclado con ella (el cristal, casi opaco: «escarchado»).
     */
    fun unknownColor(part: CarPart, palette: Palette): Long = when (part) {
        in GLASS -> withAlpha(AppColors.composite(PRIMER, PRIMER_MIX, palette.carGlass), FROSTED_ALPHA)
        in TIRES -> AppColors.composite(PRIMER, PRIMER_MIX, palette.carTire)
        else -> PRIMER
    }

    /** Pintura de una pieza con aviso o problema (#30): [Palette.carPaint] teñida del color del nivel, opaca. */
    fun tinted(palette: Palette, level: StatusLevel): Long =
        AppColors.composite(AppColors.statusColor(palette, level), palette.carStatusTint, palette.carPaint)

    /**
     * Aspecto de las 15 piezas (#30). Sin ninguna lectura ([hasReading] = false), una pieza sin dato va con su color normal,
     * sin marcador: el coche se ve blanco y lo que avisa es el rótulo de Inicio (`DashboardFormat.carNotice`). En cualquier
     * otro caso manda [look]: un estado con dato nunca se tapa.
     */
    fun looks(states: Map<CarPart, PartState>, palette: Palette, hasReading: Boolean): Map<CarPart, PartLook> =
        CarPart.entries.associateWith { part ->
            val state = states[part]
            if (!hasReading && (state == null || state.level == StatusLevel.UNKNOWN)) {
                PartLook(baseColor(part, palette), null, 0f, ghost = false, marker = null, visible = true)
            } else {
                look(part, state, palette)
            }
        }

    /**
     * Aspecto de [part] con una lectura: OK e INFO con su color base; WARNING y PROBLEM con la pintura teñida, brillo del
     * color del nivel y marcador; UNKNOWN con [unknownColor]. Sin estado: el techo solar se pinta como el techo (el coche no
     * manda ese dato); cualquier otra pieza (no debería pasar), como sin lectura.
     */
    fun look(part: CarPart, state: PartState?, palette: Palette): PartLook {
        val base = baseColor(part, palette)
        if (state == null) {
            return if (part == CarPart.SUNROOF) {
                PartLook(palette.carPaint, null, 0f, ghost = false, marker = null, visible = true)
            } else {
                PartLook(unknownColor(part, palette), null, 0f, ghost = true, marker = null, visible = true)
            }
        }
        val flagged = if (part in GLASS || part in TIRES) base else tinted(palette, state.level)
        return when (state.level) {
            StatusLevel.OK, StatusLevel.INFO -> PartLook(base, null, 0f, ghost = false, marker = null, visible = true)
            StatusLevel.WARNING -> PartLook(flagged, palette.warning, WARNING_GLOW, ghost = false, marker = MarkerKind.WARNING, visible = true)
            StatusLevel.PROBLEM -> PartLook(flagged, palette.problem, PROBLEM_GLOW, ghost = false, marker = MarkerKind.PROBLEM, visible = true)
            StatusLevel.UNKNOWN -> PartLook(unknownColor(part, palette), null, 0f, ghost = true, marker = null, visible = true)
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
        in GLASS -> palette.carGlass
        in TIRES -> palette.carTire
        else -> palette.carPaint
    }

    private fun withAlpha(color: Long, alpha: Long): Long = (color and 0xFFFFFFL) or (alpha shl 24)

    private val GLASS = setOf(CarPart.SUNROOF) + setOf(CarPart.WINDOW_FRONT_LEFT, CarPart.WINDOW_FRONT_RIGHT) +
        setOf(CarPart.WINDOW_REAR_LEFT, CarPart.WINDOW_REAR_RIGHT)
    private val TIRES = setOf(CarPart.TIRE_FRONT_LEFT, CarPart.TIRE_FRONT_RIGHT) +
        setOf(CarPart.TIRE_REAR_LEFT, CarPart.TIRE_REAR_RIGHT)
    private const val FROSTED_ALPHA = 0xE0L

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
