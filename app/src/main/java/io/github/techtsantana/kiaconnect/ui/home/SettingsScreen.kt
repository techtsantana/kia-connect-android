package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import kotlin.math.roundToInt

/**
 * «Ajustes» (#9): peticiones usadas hoy, bloqueo, lecturas forzadas y el tope diario (de 50 a 150 en saltos de 10),
 * que se guarda al soltar el control. Lectura local, sin peticiones a Kia. Admite capturas.
 */
@Composable
internal fun SettingsScreen(data: VehicleDataViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val budget by data.budget.collectAsStateWithLifecycle()
    val notice by data.notice.collectAsStateWithLifecycle()
    val visitUsed by data.visitUsed.collectAsStateWithLifecycle()

    ScreenColumn(modifier) {
        BackToOverview(onBack)
        ScreenTitle(stringResource(R.string.settings_title))
        BudgetLine(data)
        val status = budget
        if (status != null) {
            Text(stringResource(R.string.settings_used, status.used, status.dailyLimit))
        }
        BudgetFormat.visitLine(visitUsed)?.let { Text(it) }
        if (status != null) {
            Text(stringResource(R.string.settings_forced, status.forcedToday))
            var limit by remember(status.dailyLimit) { mutableFloatStateOf(status.dailyLimit.toFloat()) }
            val label = stringResource(R.string.settings_limit, snap(limit))
            Text(label)
            Slider(
                value = limit,
                onValueChange = { limit = it },
                valueRange = MIN_LIMIT..MAX_LIMIT,
                steps = STEPS,
                onValueChangeFinished = { data.setDailyLimit(snap(limit)) },
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
        Text(stringResource(R.string.settings_limit_help))
        Text(stringResource(R.string.settings_costs))
        val message = notice
        if (message != null) {
            StatusText(message, isError = true)
            TextButton(onClick = data::dismissNotice) { Text(stringResource(R.string.force_close)) }
        }
    }
}

/** Al múltiplo de 10 más cercano, dentro de 50..150. */
private fun snap(value: Float): Int = ((value / STEP).roundToInt() * STEP.toInt()).coerceIn(MIN_LIMIT.toInt(), MAX_LIMIT.toInt())

private const val MIN_LIMIT = 50f
private const val MAX_LIMIT = 150f
private const val STEP = 10f

/** 11 posiciones: 50, 60… 150. */
private const val STEPS = 9
