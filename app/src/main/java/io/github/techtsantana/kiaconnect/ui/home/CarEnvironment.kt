package io.github.techtsantana.kiaconnect.ui.home

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Entorno de estudio propio del coche en 3D (#30): cielo en degradado, franja clara de horizonte, focos en banda y suelo
 * oscuro, monocromo. Se calcula aquí, sin ficheros ni imágenes. Solo depende de la altura de la dirección (`dir.y`), así
 * que la orientación horizontal de las caras del cubemap no importa. Las constantes son las de las muestras con las que se
 * aprobó el modelo. Kotlin puro: se prueba en JVM (CarEnvironmentTest).
 */
object CarEnvironment {
    /** Lado del nivel 0. */
    const val FACE_SIZE = 64

    /** Niveles de rugosidad: 64 … 1. */
    const val LEVELS = 7

    /** Por si la orientación vertical resultara al revés en un móvil. */
    const val FLIP_Y = false

    /** En el tema claro, el suelo del estudio es más oscuro: los bajos se separan del fondo. */
    const val FLOOR_SCALE_LIGHT_THEME = 0.6f

    /** (centro en y, sigma, brillo): franja fina de horizonte, banda ancha de focos y banda cenital. */
    val BANDS = floatArrayOf(0.13f, 0.045f, 0.95f, 0.72f, 0.12f, 2.5f, 0.97f, 0.08f, 1.2f)

    /** Cielo: base + ganancia · max(0, y). */
    const val SKY_BASE = 0.20f
    const val SKY_GAIN = 0.16f

    /** Suelo: (base + ganancia · (1 + y)) · floorScale. */
    const val FLOOR_BASE = 0.05f
    const val FLOOR_GAIN = 0.10f

    /** Paso del suelo al cielo. */
    const val HORIZON_Y = -0.015f
    const val HORIZON_SIGMA = 0.012f

    /** Hacia el sol, sin normalizar (+X izquierda, +Y arriba, +Z delante). */
    val SUN_TOWARDS = floatArrayOf(0.45f, 0.85f, 0.35f)

    /** Brillo del sol en las unidades del entorno. */
    const val SUN_RELATIVE = 0.50f

    /** Radiancia RGB lineal en la altura [y] ∈ [-1, 1] para el nivel [level] (0 = espejo). [floorScale] oscurece el suelo. */
    fun radiance(y: Float, level: Int, floorScale: Float = 1f): FloatArray {
        val value = luminance(y.toDouble(), roughness(level), floorScale.toDouble()).toFloat()
        return floatArrayOf(value, value, value)
    }

    /**
     * Las seis caras de un nivel, RGB float contiguas, en el orden +X, -X, +Y, -Y, +Z, -Z y por filas; la dirección de cada
     * texel sigue la tabla de caras de OpenGL ES 3.0. Tamaño: 6 · s² · 3, con s = FACE_SIZE >> level. Cada llamada devuelve
     * un array nuevo; los de los dos temas salen de lo ya calculado ([studio]).
     */
    fun faces(level: Int, floorScale: Float = 1f): FloatArray {
        val shades = studio(floorScale).levels[level]
        val texels = shades.side.size
        val out = FloatArray(6 * texels * 3)
        for (face in 0 until 6) {
            val shade = when (face) {
                UP -> shades.up
                DOWN -> shades.down
                else -> shades.side
            }
            for (i in 0 until texels) out.fill(shade[i], (face * texels + i) * 3, (face * texels + i) * 3 + 3)
        }
        return out
    }

    /**
     * Armónicos esféricos reales de la radiancia, 3 bandas (27 floats, orden `index(l, m) = l(l + 1) + m`), por integración
     * numérica fija de `radiance(y, 0)`. Signos de la base real habitual: el índice 1 es positivo si hay más luz arriba.
     * Para el motor, con [toEngineBasis]. Cada llamada devuelve un array nuevo.
     */
    fun radianceSh(floorScale: Float = 1f): FloatArray = studio(floorScale).sh.copyOf()

    private fun integrateSh(floorScale: Float): FloatArray {
        val sums = DoubleArray(9)
        val step = 2.0 / SH_STEPS
        for (i in 0 until SH_STEPS) {
            val y = -1.0 + (i + 0.5) * step
            val light = luminance(y, 0.0, floorScale.toDouble()) * 2.0 * PI * step
            // Media de x² y de z² en el anillo de altura y.
            val side = (1.0 - y * y) / 2.0
            sums[0] += light * 0.282095
            sums[1] += light * 0.488603 * y
            sums[6] += light * 0.315392 * (3.0 * side - 1.0)
            sums[8] += light * 0.546274 * (side - y * y)
        }
        return FloatArray(27) { sums[it / 3].toFloat() }
    }

    /**
     * Los mismos armónicos en la base que espera `IndirectLight.Builder.radiance`, que lleva la fase de Condon-Shortley: los
     * términos con m impar (índices 1, 3, 5 y 7) cambian de signo. Sin este cambio, la luz ambiental vendría de abajo.
     */
    fun toEngineBasis(sh: FloatArray): FloatArray =
        FloatArray(sh.size) { if ((it / 3) % 2 == 1 && sh[it] != 0f) -sh[it] else sh[it] }

    /** Rugosidad de cada nivel: la inversa de `lod = (LEVELS - 1) · r · (2 - r)`, con la que el motor elige el nivel. */
    internal fun roughness(level: Int): Double = 1.0 - sqrt(1.0 - level.toDouble() / (LEVELS - 1))

    /** Función error, aproximación 7.1.26 de Abramowitz y Stegun (error < 1,5e-7). */
    internal fun erf(x: Double): Double {
        val t = 1.0 / (1.0 + 0.3275911 * abs(x))
        val poly = ((((1.061405429 * t - 1.453152027) * t + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t
        val value = 1.0 - poly * exp(-x * x)
        return if (x < 0) -value else value
    }

    /** Suma de bandas gaussianas en y; cada una se ensancha con la rugosidad sin perder luz (prefiltrado analítico). */
    private fun luminance(y: Double, roughness: Double, floorScale: Double): Double {
        val blur = 0.55 * roughness * roughness + 0.02 * roughness
        val edge = sqrt(HORIZON_SIGMA.toDouble() * HORIZON_SIGMA + blur * blur)
        val above = 0.5 * (1.0 + erf((y - HORIZON_Y) / (sqrt(2.0) * edge)))
        val floor = (FLOOR_BASE + FLOOR_GAIN * (1.0 + y)) * floorScale
        val sky = SKY_BASE + SKY_GAIN * max(0.0, y)
        var value = floor + (sky - floor) * above
        for (band in BANDS.indices step 3) {
            val sigma = BANDS[band + 1].toDouble()
            val wide = sqrt(sigma * sigma + blur * blur)
            val d = (y - BANDS[band]) / wide
            value += BANDS[band + 2] * sigma / wide * exp(-0.5 * d * d)
        }
        return value
    }

    /** Altura (y) de la dirección normalizada del centro de un texel. */
    private fun height(face: Int, column: Int, row: Int, size: Int): Float {
        val s = 2f * (column + 0.5f) / size - 1f
        val t = 2f * (row + 0.5f) / size - 1f
        val length = sqrt(1f + s * s + t * t)
        val y = when (face) {
            UP -> 1f / length
            DOWN -> -1f / length
            else -> -t / length
        }
        return if (FLIP_Y) -y else y
    }

    /** Un canal (es monocromo) de las caras de un nivel. Las cuatro laterales son iguales: su altura no depende de la cara. */
    private class Shades(val side: FloatArray, val up: FloatArray, val down: FloatArray)

    /** El entorno de un tema, calculado una vez. No sale de este fichero: fuera solo se dan copias. */
    private class Studio(floorScale: Float) {
        val levels = List(LEVELS) { level ->
            Shades(shade(SIDE, level, floorScale), shade(UP, level, floorScale), shade(DOWN, level, floorScale))
        }
        val sh = integrateSh(floorScale)
    }

    private val darkTheme by lazy { Studio(1f) }
    private val lightTheme by lazy { Studio(FLOOR_SCALE_LIGHT_THEME) }

    /** Solo se guardan los dos temas; cualquier otra escala se calcula cada vez. */
    private fun studio(floorScale: Float): Studio = when (floorScale) {
        1f -> darkTheme
        FLOOR_SCALE_LIGHT_THEME -> lightTheme
        else -> Studio(floorScale)
    }

    private fun shade(face: Int, level: Int, floorScale: Float): FloatArray {
        val size = FACE_SIZE shr level
        return FloatArray(size * size) { radiance(height(face, it % size, it / size, size), level, floorScale)[0] }
    }

    private const val SIDE = 0
    private const val UP = 2
    private const val DOWN = 3
    private const val SH_STEPS = 4096
}
