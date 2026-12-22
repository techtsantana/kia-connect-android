package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.theme.AppLayout
import io.github.techtsantana.kiaconnect.ui.theme.LocalLayoutSpec
import io.github.techtsantana.kiaconnect.ui.theme.LocalPalette
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import io.github.techtsantana.kiaconnect.ui.theme.statusColor
import kotlinx.coroutines.launch

/**
 * El coche de Inicio (#27): en 3D ([CarScene]) si el móvil puede, y si no la silueta 2D de #21 ([CarDiagramView]). En
 * 3D, cada pieza con aviso o problema brilla y lleva encima un marcador con su icono, anclado al punto de la pieza con
 * la misma cámara; con una lectura hecha, las piezas sin dato salen en gris y en la leyenda, y antes de la primera el
 * coche se ve con su color normal (#30; el rótulo lo pone `DashboardScreen.kt`). En el tema oscuro lleva debajo un óvalo de
 * suelo algo más claro que el fondo, para que se vea la sombra. Se gira arrastrando en horizontal y el
 * doble toque vuelve a la vista inicial. TalkBack lee la descripción y ofrece tres acciones que solo cambian el giro.
 * Con [animate], el coche entra girando una vez cuando llega una lectura nueva mientras se ve Inicio ([readingKey] cambia
 * respecto a la de la entrada); entrar en Inicio, o volver a la pestaña, no lo hace girar. Solo lo llama `DashboardScreen.kt`.
 */
@Composable
internal fun CarView(
    states: Map<CarPart, PartState>,
    readingKey: Long?,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val support = rememberCarViewMode()
    var failed by remember { mutableStateOf(false) }
    if (failed || support == CarViewMode.DIAGRAM_2D) {
        CarDiagramView(states, modifier)
        return
    }

    val palette = LocalPalette.current
    val spec = LocalLayoutSpec.current
    val scope = rememberCoroutineScope()
    val initial = CarSceneModel.initialYaw(states)
    val yaw = remember { Animatable(initial) }
    // La lectura que ya estaba al entrar no gira; solo una que llegue después.
    var shownReading by remember { mutableStateOf(readingKey) }
    LaunchedEffect(states, readingKey) {
        val spin = CarSceneModel.shouldSpin(shownReading, readingKey, animate)
        shownReading = readingKey
        if (spin) {
            yaw.snapTo(initial + ENTRY_TURN)
            yaw.animateTo(initial, tween(durationMillis = ENTRY_MS, easing = FastOutSlowInEasing))
        } else {
            yaw.snapTo(initial)
        }
    }
    val looks = remember(states, palette, readingKey) { CarSceneModel.looks(states, palette, hasReading = readingKey != null) }
    val camera = OrbitCamera(CarSceneModel.normalizeYaw(yaw.value))
    val description = CarDiagram.description(states, CarDiagram.INTRO_3D)
    val legend = description.removePrefix(CarDiagram.INTRO_3D).trim()
    val rotateLeft = stringResource(R.string.car_rotate_left)
    val rotateRight = stringResource(R.string.car_rotate_right)
    val reset = stringResource(R.string.car_reset_view)

    fun turnTo(target: Float) {
        scope.launch { yaw.snapTo(target) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .width(AppLayout.carWidthDp(spec).dp)
                .aspectRatio(AppLayout.CAR_ASPECT)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val delta = dragAmount.toDp().value * CarSceneModel.DEG_PER_DP
                        scope.launch { yaw.snapTo(yaw.value - delta) }
                    }
                }
                .pointerInput(initial) {
                    detectTapGestures(onDoubleTap = { turnTo(initial) })
                }
                .clearAndSetSemantics {
                    contentDescription = description
                    customActions = listOf(
                        CustomAccessibilityAction(rotateLeft) { turnTo(yaw.value - ACTION_TURN); true },
                        CustomAccessibilityAction(rotateRight) { turnTo(yaw.value + ACTION_TURN); true },
                        CustomAccessibilityAction(reset) { turnTo(initial); true },
                    )
                },
        ) {
            val boxWidth = maxWidth
            val boxHeight = maxHeight
            val aspect = if (boxHeight.value > 0f) boxWidth.value / boxHeight.value else AppLayout.CAR_ASPECT
            if ((palette.carFloor ushr 24) != 0L) CarFloor(palette.carFloor, aspect)
            CarScene(looks, camera, palette, onFailed = { failed = true }, modifier = Modifier.fillMaxSize())
            for ((part, look) in looks) {
                val marker = look.marker ?: continue
                val (point, normal) = CarSceneModel.anchors[part] ?: continue
                val projected = CarSceneModel.project(point, normal, camera, aspect)
                if (!projected.facing) continue
                val level = if (marker == MarkerKind.PROBLEM) StatusLevel.PROBLEM else StatusLevel.WARNING
                val color = statusColor(level)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset(boxWidth * projected.x - MARKER_DP.dp / 2, boxHeight * projected.y - MARKER_DP.dp / 2)
                        .size(MARKER_DP.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .border(2.dp, color, CircleShape),
                ) {
                    Icon(
                        painter = painterResource(if (level == StatusLevel.PROBLEM) R.drawable.ic_level_problem else R.drawable.ic_warning),
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (legend.isNotEmpty()) {
            Text(
                legend,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Text(
            stringResource(R.string.car_drag_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** Óvalo de suelo (#30), detrás del coche. No se mueve al girar: ver [CarSceneModel.floorEllipse]. */
@Composable
private fun CarFloor(color: Long, aspect: Float) {
    val ellipse = remember(aspect) { CarSceneModel.floorEllipse(aspect) }
    val center = Color(color)
    Canvas(Modifier.fillMaxSize()) {
        val middle = Offset(ellipse.cx * size.width, ellipse.cy * size.height)
        val radius = ellipse.rx * size.width
        if (radius <= 0f) return@Canvas
        // Un degradado circular aplanado hasta la altura del óvalo.
        scale(scaleX = 1f, scaleY = ellipse.ry * size.height / radius, pivot = middle) {
            drawCircle(
                brush = Brush.radialGradient(listOf(center, center.copy(alpha = 0f)), center = middle, radius = radius),
                radius = radius,
                center = middle,
            )
        }
    }
}

private const val ENTRY_TURN = 40f
private const val ENTRY_MS = 900
private const val ACTION_TURN = 45f
private const val MARKER_DP = 28
