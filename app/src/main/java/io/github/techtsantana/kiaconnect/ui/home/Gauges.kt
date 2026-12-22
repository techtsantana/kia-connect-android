package io.github.techtsantana.kiaconnect.ui.home

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.ui.theme.AppLayout
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import io.github.techtsantana.kiaconnect.ui.theme.bandColor
import io.github.techtsantana.kiaconnect.ui.theme.heroTextSize
import io.github.techtsantana.kiaconnect.ui.theme.statusColor

/**
 * Un anillo de Inicio (#27): arco de 270° con el porcentaje de [gauge] y la etiqueta en el centro (la autonomía es una
 * cifra propia desde #29). Sin lectura, la pista va discontinua. Debajo, una insignia ([DashboardFormat.gaugeBadge]):
 * con problema, el nivel; con escalón (#29), el escalón con su icono y su texto en el color del arco, también con aviso
 * (la tarjeta del aviso de combustible ya lo dice); con aviso y sin escalón, el nivel. El color nunca es la única señal.
 * La columna mide lo que el diámetro: la insignia parte línea. Con [animate], el arco se llena y la cifra cuenta una vez, en 700 ms; si no, se pinta directamente el valor
 * final. TalkBack lee siempre el valor final ([DashboardFormat.gaugeDescription]). Solo lo llama `DashboardScreen.kt`.
 */
@Composable
internal fun GaugeRing(gauge: Gauge, diameter: Dp, animate: Boolean, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(gauge.target, gauge.level, animate) {
        if (animate && gauge.target != null) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = DURATION_MS, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(1f)
        }
    }
    val level = gauge.level
    // #29: el arco va en el color de su escalón; un problema del coche manda siempre.
    val band = gauge.band
    val progressColor = when {
        level == StatusLevel.PROBLEM -> statusColor(StatusLevel.PROBLEM)
        band != null -> bandColor(band)
        else -> statusColor(level)
    }
    val trackColor = MaterialTheme.colorScheme.surfaceContainer
    val unknownColor = statusColor(StatusLevel.UNKNOWN)
    val description = DashboardFormat.gaugeDescription(gauge)

    Column(
        // Ancho fijado al diámetro (#29, segunda ronda): una insignia larga parte línea y no ensancha la columna, así los
        // dos anillos quedan redondos e iguales.
        modifier = modifier.width(diameter).clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.size(diameter), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = STROKE_DP.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(inset, inset)
                if (gauge.fraction == null) {
                    val dash = 6.dp.toPx()
                    drawArc(
                        color = unknownColor,
                        startAngle = START_DEG,
                        sweepAngle = SWEEP_DEG,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke / 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
                    )
                } else {
                    drawArc(
                        color = trackColor,
                        startAngle = START_DEG,
                        sweepAngle = SWEEP_DEG,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    val sweep = SWEEP_DEG * gauge.fraction * progress.value
                    if (sweep > 0f) {
                        drawArc(
                            color = progressColor,
                            startAngle = START_DEG,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = (STROKE_DP + 10).dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // El texto invisible con el valor final fija el ancho: la cifra que cuenta no hace bailar el anillo.
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        gauge.value,
                        style = MaterialTheme.typography.displaySmall,
                        fontSize = heroTextSize(),
                        maxLines = 1,
                        modifier = Modifier.alpha(0f),
                    )
                    Text(
                        DashboardFormat.gaugeValueAt(gauge, progress.value),
                        style = MaterialTheme.typography.displaySmall,
                        fontSize = heroTextSize(),
                        maxLines = 1,
                    )
                }
                Text(gauge.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                gauge.secondary?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        val bandText = gauge.bandText
        when (DashboardFormat.gaugeBadge(gauge)) {
            GaugeBadge.LEVEL -> LevelBadge(level)
            GaugeBadge.BAND -> if (band != null && bandText != null) BandBadge(band, bandText)
            GaugeBadge.NONE -> Unit
        }
    }
}

/** «Quitar animaciones» del sistema (escala de duración 0) apaga las animaciones de Inicio. */
@Composable
internal fun rememberMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        AppLayout.motionEnabled(scale)
    }
}

private const val DURATION_MS = 700
private const val STROKE_DP = 10
private const val START_DEG = 135f
private const val SWEEP_DEG = 270f
