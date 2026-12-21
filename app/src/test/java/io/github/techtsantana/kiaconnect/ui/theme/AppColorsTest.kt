package io.github.techtsantana.kiaconnect.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA1 y CA2 de #21: contraste WCAG de las dos paletas y etiqueta de cada nivel. */
class AppColorsTest {

    @Test
    fun contrastFormula() {
        assertEquals(21.0, AppColors.contrast(0xFFFFFFFF, 0xFF000000), 0.01)
        assertEquals(21.0, AppColors.contrast(0xFF000000, 0xFFFFFFFF), 0.01)
        assertEquals(1.0, AppColors.contrast(0xFF5BC8E8, 0xFF5BC8E8), 0.0001)
    }

    /** CA1: los 7 colores de texto sobre los 3 fondos, en las 2 paletas. `outline` es decorativo y queda fuera. */
    @Test
    fun textColorsMeetAA() {
        for ((name, palette) in palettes()) {
            val texts = mapOf("onSurface" to palette.onSurface, "onSurfaceVariant" to palette.onSurfaceVariant) +
                mapOf("primary" to palette.primary, "ok" to palette.ok) +
                mapOf("warning" to palette.warning, "problem" to palette.problem) + mapOf("unknown" to palette.unknown)
            val backgrounds = mapOf("background" to palette.background, "surface" to palette.surface) +
                mapOf("surfaceHigh" to palette.surfaceHigh)
            assertEquals(7, texts.size)
            for ((text, fg) in texts) {
                for ((background, bg) in backgrounds) {
                    val ratio = AppColors.contrast(fg, bg)
                    assertTrue("$name: $text sobre $background = $ratio", ratio >= AA)
                }
            }
        }
    }

    @Test
    fun onPrimaryMeetsAA() {
        for ((name, palette) in palettes()) {
            val ratio = AppColors.contrast(palette.onPrimary, palette.primary)
            assertTrue("$name: onPrimary = $ratio", ratio >= AA)
        }
    }

    /** Menor 1 del reviewer (PR A): el marcador de la silueta sobre las piezas en aviso o problema, ≥ 3:1. */
    @Test
    fun markerMeetsGraphicContrast() {
        for ((name, palette) in palettes()) {
            for (level in listOf(StatusLevel.WARNING, StatusLevel.PROBLEM)) {
                val ratio = AppColors.contrast(AppColors.marker(palette), AppColors.statusColor(palette, level))
                assertTrue("$name: marcador sobre $level = $ratio", ratio >= GRAPHIC)
            }
        }
    }

    /** CA2. */
    @Test
    fun everyLevelHasColorAndLabel() {
        assertEquals(5, StatusLevel.entries.size)
        val labels = StatusLevel.entries.map { it.label }
        assertTrue(labels.all { it.isNotBlank() })
        assertEquals(labels.size, labels.toSet().size)
        for ((name, palette) in palettes()) {
            for (level in StatusLevel.entries) {
                val color = AppColors.statusColor(palette, level)
                assertEquals("$name $level opaco", 0xFFL, (color shr 24) and 0xFF)
            }
            assertEquals(palette.primary, AppColors.statusColor(palette, StatusLevel.INFO))
            val levels = listOf(StatusLevel.OK, StatusLevel.WARNING) + listOf(StatusLevel.PROBLEM, StatusLevel.UNKNOWN)
            val colors = levels.map { AppColors.statusColor(palette, it) }
            assertEquals("$name: colores de estado distintos", colors.size, colors.toSet().size)
        }
    }

    private fun palettes(): List<Pair<String, Palette>> = listOf("Dark" to AppColors.Dark, "Light" to AppColors.Light)

    private companion object {
        const val AA = 4.5
        const val GRAPHIC = 3.0
    }
}
