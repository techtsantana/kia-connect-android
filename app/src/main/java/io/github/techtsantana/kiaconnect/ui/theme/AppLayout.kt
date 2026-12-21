package io.github.techtsantana.kiaconnect.ui.theme

import kotlin.math.floor

/** Clase de ancho de la ventana (#27), con los cortes de Material 3: 600 y 840 dp. */
enum class WidthClass { COMPACT, MEDIUM, EXPANDED }

/** Todo en dp. `contentWidthDp` = min(ancho − 2 × screenPaddingDp, maxContentWidthDp). */
data class LayoutSpec(
    val widthClass: WidthClass,
    val screenPaddingDp: Float,
    val gapDp: Float,
    val cardPaddingDp: Float,
    val maxContentWidthDp: Float,
    val contentWidthDp: Float,
    val fontScale: Float,
)

/**
 * Escala de la interfaz (#27): márgenes, separaciones, ancho máximo y columnas a partir del **ancho disponible** (no el
 * de la pantalla) y de la escala de letra. Las columnas son continuas: caben tantas como el ancho permite con el
 * mínimo de cada elemento multiplicado por la escala de letra. Kotlin puro: se prueba en JVM.
 */
object AppLayout {
    const val MEDIUM_MIN_DP = 600f
    const val EXPANDED_MIN_DP = 840f
    const val HERO_FONT_CAP = 1.3f
    const val CARD_MIN_DP = 150f
    const val GAUGE_MIN_DP = 132f
    const val GAUGE_MAX_DP = 184f
    const val CAR_MAX_WIDTH_DP = 520f

    /** Ancho / alto de la vista del coche. */
    const val CAR_ASPECT = 1.6f

    fun widthClass(windowWidthDp: Float): WidthClass = when {
        windowWidthDp >= EXPANDED_MIN_DP -> WidthClass.EXPANDED
        windowWidthDp >= MEDIUM_MIN_DP -> WidthClass.MEDIUM
        else -> WidthClass.COMPACT
    }

    /** COMPACT 16/12/16/600, MEDIUM 24/16/20/720, EXPANDED 32/16/24/840 (padding/gap/cardPadding/maxContent). */
    fun spec(windowWidthDp: Float, fontScale: Float): LayoutSpec {
        val widthClass = widthClass(windowWidthDp)
        val (padding, gap, cardPadding, maxContent) = when (widthClass) {
            WidthClass.COMPACT -> listOf(16f, 12f, 16f, 600f)
            WidthClass.MEDIUM -> listOf(24f, 16f, 20f, 720f)
            WidthClass.EXPANDED -> listOf(32f, 16f, 24f, 840f)
        }
        val content = minOf(windowWidthDp - 2 * padding, maxContent).coerceAtLeast(0f)
        return LayoutSpec(widthClass, padding, gap, cardPadding, maxContent, content, fontScale)
    }

    /** floor((content + gap) / (minItemDp × max(1, fontScale) + gap)), en 1..max. */
    fun columns(spec: LayoutSpec, minItemDp: Float, max: Int): Int {
        val item = minItemDp * maxOf(1f, spec.fontScale) + spec.gapDp
        val fit = floor((spec.contentWidthDp + spec.gapDp) / item).toInt()
        return fit.coerceIn(1, maxOf(1, max))
    }

    fun cardColumns(spec: LayoutSpec): Int =
        columns(spec, CARD_MIN_DP, if (spec.widthClass == WidthClass.EXPANDED) 3 else 2)

    fun gaugesPerRow(spec: LayoutSpec, count: Int): Int = columns(spec, GAUGE_MIN_DP, count)

    /** ((content − gap × (perRow − 1)) / perRow) en GAUGE_MIN_DP..GAUGE_MAX_DP, y nunca más que content. */
    fun gaugeDiameterDp(spec: LayoutSpec, perRow: Int): Float {
        val n = maxOf(1, perRow)
        val share = (spec.contentWidthDp - spec.gapDp * (n - 1)) / n
        return minOf(share.coerceIn(GAUGE_MIN_DP, GAUGE_MAX_DP), spec.contentWidthDp)
    }

    fun carWidthDp(spec: LayoutSpec): Float = minOf(spec.contentWidthDp, CAR_MAX_WIDTH_DP)

    /** Escala de las cifras de los anillos: la del sistema, con tope en [HERO_FONT_CAP]. */
    fun heroScale(fontScale: Float): Float = minOf(fontScale, HERO_FONT_CAP)

    /** «Quitar animaciones» del sistema deja la escala de duración en 0. */
    fun motionEnabled(animatorDurationScale: Float): Boolean = animatorDurationScale > 0f
}
