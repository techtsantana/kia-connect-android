package io.github.techtsantana.kiaconnect.ui.theme

import kotlin.math.pow

/** Nivel de un dato o una pieza (#21). Nunca se muestra solo con color: siempre con [label] y su icono. */
enum class StatusLevel(val label: String) {
    OK("Correcto"),
    WARNING("Aviso"),
    PROBLEM("Problema"),
    INFO("Información"),
    UNKNOWN("Sin lectura"),
}

/**
 * Escalón de un nivel continuo (#29), de peor a mejor. Nunca se muestra solo con color: el texto lo da `LevelBands`
 * (ui/home) y el icono, la insignia.
 */
enum class LevelBand { CRITICAL, LOW, MEDIUM, HIGH }

/** Colores ARGB (0xAARRGGBB). Sin Compose ni android.*: se prueban en JVM. */
class Palette(
    val background: Long,
    val surface: Long,
    val surfaceHigh: Long,
    val onSurface: Long,
    val onSurfaceVariant: Long,
    val primary: Long,
    val onPrimary: Long,
    val outline: Long,
    val ok: Long,
    val warning: Long,
    val problem: Long,
    val unknown: Long,
    /** Degradado del fondo (#27), opacos: arriba y abajo. */
    val backgroundTop: Long,
    val backgroundBottom: Long,
    /** Opacidad de las tarjetas «de cristal» sobre el degradado (sin desenfoque). */
    val glassAlpha: Float,
    /** Borde en degradado de las tarjetas, con alfa. */
    val glassBorderTop: Long,
    val glassBorderBottom: Long,
    /** Coche en 3D (#27, #30): pintura blanca, cristal del modelo (con alfa), neumático, llanta y la opacidad de #27. */
    val carPaint: Long,
    val carGlass: Long,
    val carTire: Long,
    val carRim: Long,
    val carGhostAlpha: Float,
    /** Cuánto color del nivel lleva la pintura de una pieza con aviso o problema (#30). */
    val carStatusTint: Float,
    /** Centro del óvalo de suelo bajo el coche en 3D (#30), con alfa; alfa 0 = no se pinta. */
    val carFloor: Long,
    /** Naranja del escalón LOW (#29), entre `problem` y `warning`. */
    val caution: Long,
    /** Opacidad de la barra inferior sobre el degradado (#29; antes una constante de HomeNavigationBar.kt). */
    val barAlpha: Float,
)

/**
 * Paleta propia de la app (#21), oscura y clara: grises azulados con acento cian. Ninguno es un color corporativo. Los
 * colores de texto y de estado llegan a 4,5:1 (WCAG AA) sobre los tres fondos (AppColorsTest).
 */
object AppColors {
    val Dark = Palette(
        background = 0xFF0E1216,
        surface = 0xFF182027,
        surfaceHigh = 0xFF212B34,
        onSurface = 0xFFE7ECF0,
        onSurfaceVariant = 0xFFA7B3BD,
        primary = 0xFF5BC8E8,
        onPrimary = 0xFF00202B,
        outline = 0xFF5B6873,
        ok = 0xFF4CD38A,
        warning = 0xFFFFC145,
        problem = 0xFFFF7A70,
        unknown = 0xFF9AA6B1,
        backgroundTop = 0xFF14202A,
        backgroundBottom = 0xFF07090C,
        glassAlpha = 0.72f,
        glassBorderTop = 0x2EFFFFFF,
        glassBorderBottom = 0x0AFFFFFF,
        carPaint = 0xFFE4E6E4,
        carGlass = 0xC71C2126,
        carTire = 0xFF16191C,
        carRim = 0xFFB9C3CB,
        carGhostAlpha = 0.28f,
        carStatusTint = 0.55f,
        carFloor = 0x2EA7B3BD,
        caution = 0xFFFF9A4D,
        barAlpha = 0.92f,
    )

    val Light = Palette(
        background = 0xFFF3F5F7,
        surface = 0xFFFFFFFF,
        surfaceHigh = 0xFFE8EDF1,
        onSurface = 0xFF151B21,
        onSurfaceVariant = 0xFF47525D,
        primary = 0xFF00677D,
        onPrimary = 0xFFFFFFFF,
        outline = 0xFF79858F,
        ok = 0xFF1A7A41,
        warning = 0xFF8A5800,
        problem = 0xFFB3261E,
        unknown = 0xFF5C6873,
        backgroundTop = 0xFFF7FAFC,
        backgroundBottom = 0xFFE8EDF1,
        glassAlpha = 0.80f,
        glassBorderTop = 0x1F000000,
        glassBorderBottom = 0x0A000000,
        carPaint = 0xFFE4E6E4,
        carGlass = 0xC71C2126,
        carTire = 0xFF202428,
        carRim = 0xFFA9B4BD,
        carGhostAlpha = 0.30f,
        carStatusTint = 0.30f,
        carFloor = 0x00000000,
        caution = 0xFFA54A00,
        barAlpha = 0.92f,
    )

    /** INFO → primary. */
    fun statusColor(palette: Palette, level: StatusLevel): Long = when (level) {
        StatusLevel.OK -> palette.ok
        StatusLevel.WARNING -> palette.warning
        StatusLevel.PROBLEM -> palette.problem
        StatusLevel.INFO -> palette.primary
        StatusLevel.UNKNOWN -> palette.unknown
    }

    /** CRITICAL → problem, LOW → caution, MEDIUM → warning, HIGH → ok (#29). */
    fun bandColor(palette: Palette, band: LevelBand): Long = when (band) {
        LevelBand.CRITICAL -> palette.problem
        LevelBand.LOW -> palette.caution
        LevelBand.MEDIUM -> palette.warning
        LevelBand.HIGH -> palette.ok
    }

    /** Color de texto e iconos por defecto sobre cualquier superficie de la app: `onSurface` (#29). */
    fun contentColor(palette: Palette): Long = palette.onSurface

    /**
     * Todos los fondos reales donde va texto (#29), opacos: los cinco de la paleta y el cristal ([Palette.glassAlpha]) y la
     * barra inferior ([Palette.barAlpha]) compuestos sobre los dos extremos del degradado.
     */
    fun textBackgrounds(palette: Palette): Map<String, Long> {
        val opaque = mapOf("background" to palette.background, "surface" to palette.surface) +
            mapOf("surfaceHigh" to palette.surfaceHigh) +
            mapOf("backgroundTop" to palette.backgroundTop, "backgroundBottom" to palette.backgroundBottom)
        val stops = mapOf("backgroundTop" to palette.backgroundTop, "backgroundBottom" to palette.backgroundBottom)
        val composed = stops.flatMap { (stop, bg) ->
            listOf(
                "cristal sobre $stop" to composite(palette.surface, palette.glassAlpha, bg),
                "barra sobre $stop" to composite(palette.surface, palette.barAlpha, bg),
            )
        }.toMap()
        return opaque + composed
    }

    /**
     * Color del trazo y del punto marcador de una pieza de la silueta en aviso o problema: el fondo de la paleta, que
     * llega a 3:1 (WCAG 1.4.11, elementos gráficos) sobre `warning` y `problem` en los dos temas (AppColorsTest).
     */
    fun marker(palette: Palette): Long = palette.background

    /** Relación de contraste WCAG 2.x entre dos colores opacos, (L1 + 0,05) / (L2 + 0,05). */
    fun contrast(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** [fg] con opacidad [alpha] sobre el color opaco [bg]: ARGB opaco, canal a canal y redondeado. */
    fun composite(fg: Long, alpha: Float, bg: Long): Long {
        val a = alpha.coerceIn(0f, 1f).toDouble()
        var rgb = 0L
        for (shift in intArrayOf(16, 8, 0)) {
            val f = (fg shr shift) and 0xFF
            val b = (bg shr shift) and 0xFF
            val c = Math.round(f * a + b * (1.0 - a)).coerceIn(0L, 255L)
            rgb = rgb or (c shl shift)
        }
        return 0xFF000000L or rgb
    }

    /** Color lineal 0..1 (r, g, b, a) para un parámetro `float4` de Filament: sRGB → lineal; el alfa no se toca. */
    fun toLinear(color: Long): FloatArray {
        fun channel(shift: Int): Float {
            val c = ((color shr shift) and 0xFF).toDouble() / 255.0
            return (if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)).toFloat()
        }
        val alpha = ((color shr 24) and 0xFF).toFloat() / 255f
        return floatArrayOf(channel(16), channel(8), channel(0), alpha)
    }

    /** Luminancia relativa de WCAG 2.x: sRGB linealizado (umbral 0,04045). */
    private fun luminance(color: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((color shr shift) and 0xFF).toDouble() / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
