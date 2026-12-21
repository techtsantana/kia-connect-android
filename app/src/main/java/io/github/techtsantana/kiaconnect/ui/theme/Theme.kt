package io.github.techtsantana.kiaconnect.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** La paleta en uso (#21), para los colores de estado y la silueta. */
val LocalPalette = staticCompositionLocalOf { AppColors.Dark }

/**
 * Tema Material 3 de la app (#21): paleta propia fija ([AppColors]), oscura o clara según el ajuste del sistema
 * (QT21-2), sin colores dinámicos y sin guardar ninguna preferencia. Tipografía por defecto de Material 3.
 */
@Composable
fun KiaConnectTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) AppColors.Dark else AppColors.Light
    val scheme = if (dark) darkScheme(palette) else lightScheme(palette)
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** El color de [level] en la paleta en uso. */
@Composable
@ReadOnlyComposable
fun statusColor(level: StatusLevel): Color = Color(AppColors.statusColor(LocalPalette.current, level))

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
