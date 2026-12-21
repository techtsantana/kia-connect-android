package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import io.github.techtsantana.kiaconnect.ui.theme.statusColor

/**
 * Gráfica de barras propia (#21), en un `Canvas` sin librerías: solo pinta [data], que sale de [ChartFormat] con lo ya
 * leído en la visita. Barras en `primary`; una barra sin lectura, un trazo discontinuo en el color de «Sin lectura».
 * Eje Y con 0 y [BarChartData.axisMax]; la unidad va en texto sobre la gráfica. Eje X con la primera etiqueta, la última
 * y una de cada 5 (con letra grande, solo la primera y la última). TalkBack lee el resumen en el `Canvas`; el mismo
 * resumen va debajo como texto visible, sin repetirse para TalkBack.
 */
@Composable
internal fun BarChart(data: BarChartData, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val barColor = MaterialTheme.colorScheme.primary
    val axisColor = MaterialTheme.colorScheme.outline
    val unknownColor = statusColor(StatusLevel.UNKNOWN)
    val largeText = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    val axisTop = number(data.axisMax)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BlockTitle(data.title)
            Text(data.unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .semantics { contentDescription = data.summary },
            ) {
                val bars = data.bars
                if (bars.isEmpty()) return@Canvas
                val topLabel = measurer.measure(axisTop, labelStyle)
                val zeroLabel = measurer.measure("0", labelStyle)
                val gutter = maxOf(topLabel.size.width, zeroLabel.size.width) + 4.dp.toPx()
                val xLabelHeight = zeroLabel.size.height.toFloat()
                val plotTop = topLabel.size.height / 2f
                val plotBottom = size.height - xLabelHeight - 4.dp.toPx()
                val plotLeft = gutter
                val plotWidth = size.width - plotLeft
                val plotHeight = plotBottom - plotTop
                if (plotWidth <= 0f || plotHeight <= 0f) return@Canvas

                drawText(topLabel, topLeft = Offset(gutter - 4.dp.toPx() - topLabel.size.width, 0f))
                val zeroTop = plotBottom - zeroLabel.size.height / 2f
                drawText(zeroLabel, topLeft = Offset(gutter - 4.dp.toPx() - zeroLabel.size.width, zeroTop))
                drawLine(
                    axisColor.copy(alpha = 0.5f),
                    start = Offset(plotLeft, plotTop),
                    end = Offset(size.width, plotTop),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
                drawLine(axisColor, Offset(plotLeft, plotBottom), Offset(size.width, plotBottom), strokeWidth = 1.dp.toPx())

                val slot = plotWidth / bars.size
                val barWidth = slot * BAR_FILL
                var lastLabelEnd = Float.NEGATIVE_INFINITY
                bars.forEachIndexed { index, bar ->
                    val left = plotLeft + index * slot + (slot - barWidth) / 2f
                    val value = bar.value
                    if (value == null) {
                        val x = left + barWidth / 2f
                        val dash = 4.dp.toPx()
                        drawLine(
                            unknownColor,
                            start = Offset(x, plotBottom),
                            end = Offset(x, plotBottom - plotHeight * UNKNOWN_HEIGHT),
                            strokeWidth = minOf(barWidth, 2.dp.toPx()),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
                        )
                    } else if (value > 0.0) {
                        val barHeight = (value / data.axisMax).coerceIn(0.0, 1.0).toFloat() * plotHeight
                        drawRect(barColor, topLeft = Offset(left, plotBottom - barHeight), size = Size(barWidth, barHeight))
                    }

                    val last = index == bars.lastIndex
                    val wanted = index == 0 || last || (!largeText && (index + 1) % X_LABEL_STEP == 0)
                    if (wanted) {
                        val label = measurer.measure(bar.label, labelStyle)
                        // Sin coerceIn: lanza si la etiqueta es más ancha que el hueco.
                        val centered = left + barWidth / 2f - label.size.width / 2f
                        val x = maxOf(plotLeft, minOf(centered, size.width - label.size.width))
                        if (x > lastLabelEnd + 2.dp.toPx()) {
                            drawText(label, topLeft = Offset(x, plotBottom + 4.dp.toPx()))
                            lastLabelEnd = x + label.size.width
                        }
                    }
                }
            }
            Text(
                data.summary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

private const val BAR_FILL = 0.7f
private const val UNKNOWN_HEIGHT = 0.25f
private const val X_LABEL_STEP = 5
private const val LARGE_FONT_SCALE = 1.5f
