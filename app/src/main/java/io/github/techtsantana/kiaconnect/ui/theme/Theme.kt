package io.github.techtsantana.kiaconnect.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.techtsantana.kiaconnect.R

/** La paleta en uso (#21), para los colores de estado y la silueta. */
val LocalPalette = staticCompositionLocalOf { AppColors.Dark }

/** Escala de la ventana en uso (#27): la calcula `KiaConnectRoot` con el ancho disponible y la escala de letra. */
val LocalLayoutSpec = compositionLocalOf { AppLayout.spec(360f, 1f) }

/** Outfit variable (#27, OFL-1.1, en `res/font`): títulos y cifras. El cuerpo sigue en la fuente del sistema. */
val AppFontFamily = FontFamily(
    outfit(FontWeight.Normal, 400),
    outfit(FontWeight.Medium, 500),
    outfit(FontWeight.SemiBold, 600),
    outfit(FontWeight.Bold, 700),
)

private fun outfit(weight: FontWeight, value: Int) = Font(
    R.font.outfit_variable,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(value)),
)

/**
 * Escala tipográfica propia (#27): nada por debajo de 12 sp, títulos y cifras en Outfit, cuerpo y etiquetas en la
 * fuente del sistema. Es el único sitio con tamaños en `sp` (UiRulesTest.typographyOnlyInTheme).
 */
val AppTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(fontFamily = AppFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = AppFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = AppFontFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp, lineHeight = 16.sp),
)

/**
 * Tema Material 3 de la app (#21): paleta propia fija ([AppColors]), oscura o clara según el ajuste del sistema
 * (QT21-2), sin colores dinámicos y sin guardar ninguna preferencia. Tipografía propia desde #27 ([AppTypography]).
 */
@Composable
fun KiaConnectTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) AppColors.Dark else AppColors.Light
    val scheme = if (dark) darkScheme(palette) else lightScheme(palette)
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography) {
            // #29: red de seguridad. Sobre un fondo que no está en el esquema (transparente o de cristal), el texto sin
            // color propio heredaba el negro por defecto de Compose; ahora hereda `onSurface`.
            CompositionLocalProvider(LocalContentColor provides Color(AppColors.contentColor(palette)), content = content)
        }
    }
}

/** El color de [level] en la paleta en uso. */
@Composable
@ReadOnlyComposable
fun statusColor(level: StatusLevel): Color = Color(AppColors.statusColor(LocalPalette.current, level))

/** El color del escalón [band] en la paleta en uso (#29). Siempre acompañado de su texto. */
@Composable
@ReadOnlyComposable
fun bandColor(band: LevelBand): Color = Color(AppColors.bandColor(LocalPalette.current, band))

/**
 * Tamaño de las cifras de los anillos (#27): 30 dp con la escala de letra del sistema hasta [AppLayout.HERO_FONT_CAP].
 * TalkBack lee la cifra entera aunque el tope la deje más pequeña de lo pedido.
 */
@Composable
@ReadOnlyComposable
fun heroTextSize(): TextUnit = with(LocalDensity.current) { (HERO_DP.dp * AppLayout.heroScale(fontScale)).toSp() }

private const val HERO_DP = 30

private fun darkScheme(p: Palette): ColorScheme = darkColorScheme(
    primary = Color(p.primary),
    onPrimary = Color(p.onPrimary),
    background = Color(p.background),
    onBackground = Color(p.onSurface),
    surface = Color(p.surface),
    onSurface = Color(p.onSurface),
    surfaceVariant = Color(p.surfaceHigh),
    onSurfaceVariant = Color(p.onSurfaceVariant),
    surfaceContainer = Color(p.surfaceHigh),
    outline = Color(p.outline),
    error = Color(p.problem),
)

private fun lightScheme(p: Palette): ColorScheme = lightColorScheme(
    primary = Color(p.primary),
    onPrimary = Color(p.onPrimary),
    background = Color(p.background),
    onBackground = Color(p.onSurface),
    surface = Color(p.surface),
    onSurface = Color(p.onSurface),
    surfaceVariant = Color(p.surfaceHigh),
    onSurfaceVariant = Color(p.onSurfaceVariant),
    surfaceContainer = Color(p.surfaceHigh),
    outline = Color(p.outline),
    error = Color(p.problem),
)
