package io.github.techtsantana.kiaconnect.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA1 y CA2 de #21: contraste WCAG de las dos paletas y etiqueta de cada nivel; CA2-CA4 de #29: contenido y escalones. */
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

    /** CA6 de #27: texto y estado sobre los dos extremos del degradado, y el degradado opaco. */
    @Test
    fun backgroundStopsMeetAA() {
        for ((name, palette) in palettes()) {
            for ((stop, bg) in mapOf("backgroundTop" to palette.backgroundTop, "backgroundBottom" to palette.backgroundBottom)) {
                assertEquals("$name: $stop opaco", 0xFFL, (bg shr 24) and 0xFF)
                for ((text, fg) in texts(palette)) {
                    val ratio = AppColors.contrast(fg, bg)
                    assertTrue("$name: $text sobre $stop = $ratio", ratio >= AA)
                }
            }
        }
    }

    /** CA6 de #27: texto y estado sobre el cristal (surface con glassAlpha) encima de cada extremo del degradado. */
    @Test
    fun glassTextMeetsAA() {
        for ((name, palette) in palettes()) {
            assertTrue("$name: glassAlpha", palette.glassAlpha in 0.5f..1f)
            for ((stop, bg) in mapOf("backgroundTop" to palette.backgroundTop, "backgroundBottom" to palette.backgroundBottom)) {
                val glass = AppColors.composite(palette.surface, palette.glassAlpha, bg)
                for ((text, fg) in texts(palette)) {
                    val ratio = AppColors.contrast(fg, glass)
                    assertTrue("$name: $text sobre cristal en $stop = $ratio", ratio >= AA)
                }
            }
        }
    }

    @Test
    fun compositeEdges() {
        assertEquals(0xFF123456L, AppColors.composite(0xFF123456, 1f, 0xFFFFFFFF))
        assertEquals(0xFFFFFFFFL, AppColors.composite(0xFF123456, 0f, 0xFFFFFFFF))
        assertEquals(0xFF808080L, AppColors.composite(0xFFFFFFFF, 0.5f, 0xFF000000))
        // El alfa propio de fg no cuenta: solo el pedido.
        assertEquals(0xFF000000L, AppColors.composite(0x00FFFFFF, 0f, 0xFF000000))
        assertEquals(0xFFFFFFFFL, AppColors.composite(0x00FFFFFF, 1f, 0xFF000000))
    }

    @Test
    fun toLinearKnownValues() {
        val white = AppColors.toLinear(0xFFFFFFFF)
        for (i in 0..3) assertEquals(1f, white[i], 0.0001f)
        val black = AppColors.toLinear(0x00000000)
        for (i in 0..3) assertEquals(0f, black[i], 0.0001f)
        val mid = AppColors.toLinear(0x80808080)
        assertEquals(0.2158f, mid[0], 0.001f)
        assertEquals(0.2158f, mid[2], 0.001f)
        assertEquals(128f / 255f, mid[3], 0.0001f)
        val red = AppColors.toLinear(0xFFFF0000)
        assertEquals(1f, red[0], 0.0001f)
        assertEquals(0f, red[1], 0.0001f)
        assertEquals(4, red.size)
    }

    /** Marcadores del coche en 3D: círculo en `surface` con borde del color del nivel, ≥ 3:1 (WCAG 1.4.11). */
    @Test
    fun markerChipMeetsGraphicContrast() {
        for ((name, palette) in palettes()) {
            for (level in listOf(StatusLevel.WARNING, StatusLevel.PROBLEM)) {
                val ratio = AppColors.contrast(AppColors.statusColor(palette, level), palette.surface)
                assertTrue("$name: borde de $level sobre surface = $ratio", ratio >= GRAPHIC)
            }
            assertTrue("$name: carGhostAlpha", palette.carGhostAlpha in 0.1f..0.6f)
            for (opaque in listOf(palette.carPaint, palette.carTire) + listOf(palette.carRim)) {
                assertEquals("$name: color del coche opaco", 0xFFL, (opaque shr 24) and 0xFF)
            }
            assertTrue("$name: cristal translúcido", ((palette.carGlass shr 24) and 0xFF) in 0x40L..0xE0L)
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

    /** CA2 de #29: el color de contenido por defecto es `onSurface`, no el negro de Compose. */
    @Test
    fun contentColorIsOnSurface() {
        for ((name, palette) in palettes()) {
            assertEquals(name, palette.onSurface, AppColors.contentColor(palette))
            assertTrue("$name: onSurface no es negro", palette.onSurface != 0xFF000000)
        }
    }

    /** CA3 de #29: los 8 colores de texto (con `caution`) sobre los 9 fondos reales de cada tema, ≥ 4,5:1. */
    @Test
    fun allTextBackgroundsMeetAA() {
        for ((name, palette) in palettes()) {
            val backgrounds = AppColors.textBackgrounds(palette)
            assertEquals("$name: fondos", 9, backgrounds.size)
            for ((background, bg) in backgrounds) assertEquals("$name: $background opaco", 0xFFL, (bg shr 24) and 0xFF)
            val texts = texts(palette) + mapOf("caution" to palette.caution)
            assertEquals(8, texts.size)
            for ((text, fg) in texts) {
                for ((background, bg) in backgrounds) {
                    val ratio = AppColors.contrast(fg, bg)
                    assertTrue("$name: $text sobre $background = $ratio", ratio >= AA)
                }
            }
        }
    }

    /** CA3 de #29: el color de cada escalón, como texto de su insignia, sobre todos los fondos. */
    @Test
    fun bandColorsMeetAA() {
        for ((name, palette) in palettes()) {
            for (band in LevelBand.entries) {
                val fg = AppColors.bandColor(palette, band)
                assertEquals("$name $band opaco", 0xFFL, (fg shr 24) and 0xFF)
                for ((background, bg) in AppColors.textBackgrounds(palette)) {
                    val ratio = AppColors.contrast(fg, bg)
                    assertTrue("$name: $band sobre $background = $ratio", ratio >= AA)
                }
            }
        }
    }

    /** CA4 de #29: el arco de cada escalón frente a la pista del anillo (`surfaceHigh`), ≥ 3:1 (WCAG 1.4.11). */
    @Test
    fun bandArcsMeetGraphicContrast() {
        for ((name, palette) in palettes()) {
            for (band in LevelBand.entries) {
                val ratio = AppColors.contrast(AppColors.bandColor(palette, band), palette.surfaceHigh)
                assertTrue("$name: arco $band sobre la pista = $ratio", ratio >= GRAPHIC)
            }
        }
    }

    /** CA4 de #29: cuatro colores distintos, del rojo al verde, en cada paleta. */
    @Test
    fun bandsAreDistinct() {
        assertEquals(4, LevelBand.entries.size)
        for ((name, palette) in palettes()) {
            val colors = LevelBand.entries.map { AppColors.bandColor(palette, it) }
            assertEquals("$name: colores de escalón distintos", colors.size, colors.toSet().size)
            assertEquals(palette.problem, AppColors.bandColor(palette, LevelBand.CRITICAL))
            assertEquals(palette.caution, AppColors.bandColor(palette, LevelBand.LOW))
            assertEquals(palette.warning, AppColors.bandColor(palette, LevelBand.MEDIUM))
            assertEquals(palette.ok, AppColors.bandColor(palette, LevelBand.HIGH))
        }
    }

    @Test
    fun barAlphaInRange() {
        for ((name, palette) in palettes()) assertTrue("$name: barAlpha", palette.barAlpha in 0.85f..1f)
    }

    /** CA8 de #30: pintura blanca, la misma en los dos temas, con margen para no quemarse. */
    @Test
    fun carPaintIsWhiteWithHeadroom() {
        assertEquals(AppColors.Dark.carPaint, AppColors.Light.carPaint)
        for ((name, palette) in palettes()) {
            val paint = palette.carPaint
            assertEquals("$name: opaca", 0xFFL, (paint shr 24) and 0xFF)
            val linear = AppColors.toLinear(paint)
            val luminance = 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2]
            assertTrue("$name: luminancia $luminance", luminance in 0.70..0.80)
            val r = (paint shr 16) and 0xFF
            val g = (paint shr 8) and 0xFF
            val b = paint and 0xFF
            assertTrue("$name: croma", kotlin.math.abs(r - g) <= 8 && kotlin.math.abs(g - b) <= 8)
        }
    }

    /** CA8 de #30. */
    @Test
    fun carStatusTintInRange() {
        for ((name, palette) in palettes()) assertTrue("$name: carStatusTint", palette.carStatusTint in 0.2f..0.6f)
    }

    /** CA19 de #30: óvalo de suelo sutil en el tema oscuro y ninguno en el claro. */
    @Test
    fun carFloorOnlyDark() {
        val dark = AppColors.Dark
        val alpha = (dark.carFloor shr 24) and 0xFF
        assertTrue("Dark: alfa $alpha", alpha in 0x1AL..0x40L)
        for ((stop, bg) in mapOf("backgroundTop" to dark.backgroundTop, "backgroundBottom" to dark.backgroundBottom)) {
            val ratio = AppColors.contrast(AppColors.composite(dark.carFloor, alpha / 255f, bg), bg)
            assertTrue("Dark: suelo sobre $stop = $ratio", ratio in 1.15..1.6)
        }
        assertEquals("Light: sin óvalo", 0L, (AppColors.Light.carFloor shr 24) and 0xFF)
    }

    /** CA22 de #30: las ventanillas con estado se pintan como el cristal del modelo. */
    @Test
    fun carGlassMatchesModel() {
        for ((name, palette) in palettes()) assertEquals(name, 0xC71C2126L, palette.carGlass)
    }

    private fun palettes(): List<Pair<String, Palette>> = listOf("Dark" to AppColors.Dark, "Light" to AppColors.Light)

    private fun texts(palette: Palette): Map<String, Long> =
        mapOf("onSurface" to palette.onSurface, "onSurfaceVariant" to palette.onSurfaceVariant) +
            mapOf("primary" to palette.primary, "ok" to palette.ok) +
            mapOf("warning" to palette.warning, "problem" to palette.problem) + mapOf("unknown" to palette.unknown)

    private companion object {
        const val AA = 4.5
        const val GRAPHIC = 3.0
    }
}
