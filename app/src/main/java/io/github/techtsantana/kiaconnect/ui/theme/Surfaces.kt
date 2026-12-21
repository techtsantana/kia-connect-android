package io.github.techtsantana.kiaconnect.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Fondo de la app (#27): degradado vertical propio de cada tema, opaco. */
@Composable
fun Modifier.appBackground(): Modifier {
    val palette = LocalPalette.current
    return background(Brush.verticalGradient(listOf(Color(palette.backgroundTop), Color(palette.backgroundBottom))))
}

/**
 * Tarjeta «de cristal» (#27): `surface` translúcida sobre el degradado, **sin desenfoque** (igual en todas las versiones
 * de Android), esquinas de 20 dp y borde en degradado. [accent] pinta una franja de 4 dp a la izquierda: nunca es la
 * única señal (la tarjeta lleva su icono y su texto). Con [onClick], se toca como un botón y mide al menos 48 dp. Sin
 * animación.
 */
@Composable
internal fun GlassCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val spec = LocalLayoutSpec.current
    val shape = RoundedCornerShape(CORNER_DP.dp)
    val border = BorderStroke(
        1.dp,
        Brush.verticalGradient(listOf(Color(palette.glassBorderTop), Color(palette.glassBorderBottom))),
    )
    val clickable = if (onClick != null) {
        Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = palette.glassAlpha),
            // #29: el fondo translúcido no está en el esquema; sin esto el texto heredaba el negro de fuera.
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = shape,
        border = border,
        modifier = modifier.then(clickable),
    ) {
        if (accent == null) {
            Column(modifier = Modifier.fillMaxWidth().padding(spec.cardPaddingDp.dp), verticalArrangement = SPACING, content = content)
        } else {
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(
                    modifier = Modifier
                        .width(ACCENT_DP.dp)
                        .fillMaxHeight()
                        .background(accent),
                )
                Column(
                    modifier = Modifier.weight(1f).padding(spec.cardPaddingDp.dp),
                    verticalArrangement = SPACING,
                    content = content,
                )
            }
        }
    }
}

private val SPACING = Arrangement.spacedBy(8.dp)
private const val CORNER_DP = 20
private const val ACCENT_DP = 4
