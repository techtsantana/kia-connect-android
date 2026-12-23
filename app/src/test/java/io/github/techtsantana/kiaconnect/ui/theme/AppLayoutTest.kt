package io.github.techtsantana.kiaconnect.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA1-CA4 de #27: escala por ancho disponible y escala de letra. */
class AppLayoutTest {

    /** CA1. */
    @Test
    fun compactPhone() {
        val spec = AppLayout.spec(360f, 1f)
        assertEquals(WidthClass.COMPACT, spec.widthClass)
        assertEquals(16f, spec.screenPaddingDp, 0f)
        assertEquals(328f, spec.contentWidthDp, 0f)
        assertEquals(2, AppLayout.cardColumns(spec))
        val perRow = AppLayout.gaugesPerRow(spec, 2)
        assertEquals(2, perRow)
        assertEquals(158f, AppLayout.gaugeDiameterDp(spec, perRow), 0.001f)
        assertEquals(328f, AppLayout.carWidthDp(spec), 0f)
        assertEquals(205f, AppLayout.carWidthDp(spec) / AppLayout.CAR_ASPECT, 0.001f)

        val wide = AppLayout.spec(411f, 1f)
        assertEquals(2, AppLayout.cardColumns(wide))
        assertEquals(2, AppLayout.gaugesPerRow(wide, 2))
        assertEquals(183.5f, AppLayout.gaugeDiameterDp(wide, 2), 0.001f)

        assertEquals(1, AppLayout.cardColumns(AppLayout.spec(320f, 1f)))
    }

    /** CA2. */
    @Test
    fun fontScaleReducesColumns() {
        assertEquals(1, AppLayout.cardColumns(AppLayout.spec(411f, 1.3f)))
        assertEquals(2, AppLayout.cardColumns(AppLayout.spec(411f, 1.15f)))
        val huge = AppLayout.spec(411f, 2f)
        assertEquals(1, AppLayout.cardColumns(huge))
        assertEquals(1, AppLayout.gaugesPerRow(huge, 2))
        assertEquals(AppLayout.GAUGE_MAX_DP, AppLayout.gaugeDiameterDp(huge, 1), 0f)
    }

    /** CA5 de #43: un eléctrico tiene un solo anillo; ocupa su fila y no pasa del tope. */
    @Test
    fun singleGauge() {
        for (width in listOf(320f, 360f, 411f, 700f, 1000f)) {
            val spec = AppLayout.spec(width, 1f)
            assertEquals(1, AppLayout.gaugesPerRow(spec, 1))
            assertTrue(AppLayout.gaugeDiameterDp(spec, 1) <= AppLayout.GAUGE_MAX_DP)
        }
        assertEquals(AppLayout.GAUGE_MAX_DP, AppLayout.gaugeDiameterDp(AppLayout.spec(360f, 1f), 1), 0f)
    }

    /** CA3. */
    @Test
    fun expandedCapsWidth() {
        val medium = AppLayout.spec(700f, 1f)
        assertEquals(WidthClass.MEDIUM, medium.widthClass)
        assertEquals(2, AppLayout.cardColumns(medium))

        val expanded = AppLayout.spec(1000f, 1f)
        assertEquals(WidthClass.EXPANDED, expanded.widthClass)
        assertEquals(840f, expanded.contentWidthDp, 0f)
        assertEquals(3, AppLayout.cardColumns(expanded))
        assertEquals(520f, AppLayout.carWidthDp(expanded), 0f)

        assertEquals(WidthClass.COMPACT, AppLayout.widthClass(599.9f))
        assertEquals(WidthClass.MEDIUM, AppLayout.widthClass(600f))
        assertEquals(WidthClass.EXPANDED, AppLayout.widthClass(840f))
    }

    /** CA4. */
    @Test
    fun heroScaleCapped() {
        assertEquals(1.3f, AppLayout.heroScale(2f), 0f)
        assertEquals(0.85f, AppLayout.heroScale(0.85f), 0f)
        assertEquals(1.3f, AppLayout.heroScale(1.3f), 0f)
    }

    @Test
    fun motionFollowsSystem() {
        assertFalse(AppLayout.motionEnabled(0f))
        assertTrue(AppLayout.motionEnabled(0.5f))
        assertTrue(AppLayout.motionEnabled(1f))
    }

    /** El diámetro nunca pasa del ancho del contenido, ni con una ventana diminuta. */
    @Test
    fun gaugeNeverWiderThanContent() {
        val tiny = AppLayout.spec(140f, 1f)
        assertEquals(1, AppLayout.gaugesPerRow(tiny, 2))
        assertTrue(AppLayout.gaugeDiameterDp(tiny, 1) <= tiny.contentWidthDp)
        assertEquals(1, AppLayout.columns(AppLayout.spec(10f, 1f), 150f, 3))
    }
}
