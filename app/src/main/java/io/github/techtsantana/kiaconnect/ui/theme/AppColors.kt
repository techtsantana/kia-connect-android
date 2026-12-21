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
    )

    /** INFO → primary. */
    fun statusColor(palette: Palette, level: StatusLevel): Long = when (level) {
        StatusLevel.OK -> palette.ok
        StatusLevel.WARNING -> palette.warning
        StatusLevel.PROBLEM -> palette.problem
        StatusLevel.INFO -> palette.primary
        StatusLevel.UNKNOWN -> palette.unknown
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

    /** Luminancia relativa de WCAG 2.x: sRGB linealizado (umbral 0,04045). */
    private fun luminance(color: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((color shr shift) and 0xFF).toDouble() / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
