package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.ui.theme.AppColors
import io.github.techtsantana.kiaconnect.ui.theme.LocalPalette
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel

/**
 * La silueta cenital de Inicio (#21), en un `Canvas` sin hijos accesibles: TalkBack lee [CarDiagram.description], y la
 * misma descripción (sin la primera frase) va debajo como texto visible. Correcto = relleno suave; aviso y problema =
 * relleno opaco, trazo grueso y un punto marcador (no solo color); sin lectura = trazo discontinuo.
 */
@Composable
internal fun CarDiagramView(states: Map<CarPart, PartState>, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val description = CarDiagram.description(states)
    val legend = description.removePrefix(CarDiagram.INTRO).trim()
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(
            modifier = Modifier
                .widthIn(max = 200.dp)
                .fillMaxWidth()
                .aspectRatio(0.5f)
                .semantics { contentDescription = description },
        ) {
            val bodyColor = Color(palette.surfaceHigh)
            val bodyStroke = Color(palette.onSurfaceVariant)
            val marker = Color(AppColors.marker(palette))
            drawPart(CarDiagram.body, bodyColor, Fill)
            drawPart(CarDiagram.body, bodyStroke, Stroke(width = 2.dp.toPx()))
            for ((part, shape) in CarDiagram.shapes) {
                val state = states[part] ?: continue
                val color = Color(AppColors.statusColor(palette, state.level))
                when (state.level) {
                    StatusLevel.OK, StatusLevel.INFO -> {
                        drawPart(shape, color.copy(alpha = 0.35f), Fill)
                        drawPart(shape, color, Stroke(width = 1.5.dp.toPx()))
                    }
                    StatusLevel.WARNING, StatusLevel.PROBLEM -> {
                        drawPart(shape, color, Fill)
                        drawPart(shape, marker, Stroke(width = 3.dp.toPx()))
                        drawCircle(marker, radius = 3.dp.toPx(), center = center(shape))
                    }
                    StatusLevel.UNKNOWN -> {
                        val dash = 4.dp.toPx()
                        drawPart(
                            shape,
                            color,
                            Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
                        )
                    }
                }
            }
        }
        Text(legend, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun DrawScope.drawPart(shape: PartShape, color: Color, style: DrawStyle) {
    val w = size.width
    val h = size.height
    drawRoundRect(
        color = color,
        topLeft = Offset(shape.left * w, shape.top * h),
        size = Size((shape.right - shape.left) * w, (shape.bottom - shape.top) * h),
        cornerRadius = CornerRadius(shape.corner * w),
        style = style,
    )
}

private fun DrawScope.center(shape: PartShape): Offset =
    Offset((shape.left + shape.right) / 2f * size.width, (shape.top + shape.bottom) / 2f * size.height)
