package io.github.techtsantana.kiaconnect.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.readings.HistoryView
import io.github.techtsantana.kiaconnect.core.readings.SavingMode
import io.github.techtsantana.kiaconnect.ui.HomeSection
import io.github.techtsantana.kiaconnect.ui.LogoutConfirmDialog
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard
import io.github.techtsantana.kiaconnect.ui.theme.bandColor
import kotlin.math.roundToInt

/**
 * «Ajustes» (#9): peticiones usadas hoy, bloqueo, lecturas forzadas y el tope diario (de 50 a 150 en saltos de 10),
 * que se guarda al soltar el control. Desde #21 es la raíz de su pestaña y lleva también la cuenta (cambiar de vehículo,
 * perfil, contraseña y cerrar sesión, con confirmación), «Datos en crudo» y «Campos sin interpretar» (#36). Desde #29, en tarjetas (peticiones con
 * su barra por escalón, vista del coche si hace falta, la ficha del coche de #36 y cuenta). Lectura local, sin peticiones a
 * Kia. Admite capturas, también de la ficha; del historial de lecturas (#38) solo enseña cuántos días hay.
 */
@Composable
internal fun SettingsScreen(
    data: VehicleDataViewModel,
    busy: Boolean,
    onOpenSection: (HomeSection) -> Unit,
    onChangeVehicle: () -> Unit,
    onUpdateProfile: () -> Unit,
    onForgetPassword: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val budget by data.budget.collectAsStateWithLifecycle()
    val notice by data.notice.collectAsStateWithLifecycle()
    val visitUsed by data.visitUsed.collectAsStateWithLifecycle()
    val saved by data.savedSeries.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmChange by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var car3dOff by remember { mutableStateOf(CarSceneGuard.isPending(context)) }

    ScreenColumn(modifier) {
        ScreenTitle(stringResource(R.string.settings_title))

        // 1. Peticiones de hoy (#29): la barra va en el color de su escalón y la línea de arriba lo dice con texto.
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            BlockTitle(stringResource(R.string.settings_requests_title))
            BudgetLine(data)
            val status = budget
            if (status != null) {
                val now = System.currentTimeMillis()
                LinearProgressIndicator(
                    progress = { BudgetFormat.remainingFraction(status, now) },
                    color = bandColor(BudgetFormat.remainingBand(status, now)),
                    trackColor = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                )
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
            SecondaryText(stringResource(R.string.settings_limit_help))
            SecondaryText(stringResource(R.string.settings_costs))
        }
        val message = notice
        if (message != null) {
            StatusText(message, isError = true)
            TextButton(onClick = data::dismissNotice) { Text(stringResource(R.string.force_close)) }
        }

        OutlinedIconWideButton(R.string.home_raw, R.drawable.ic_raw) { onOpenSection(HomeSection.RAW) }
        OutlinedWideButton(R.string.unused_title) { onOpenSection(HomeSection.UNUSED_FIELDS) }

        // 2. Vista del coche: solo si la marca de arranque del coche en 3D quedó puesta (#27): borrarla no pide nada a Kia.
        if (car3dOff) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                BlockTitle(stringResource(R.string.settings_car_title))
                Text(stringResource(R.string.settings_car3d_off))
                OutlinedIconWideButton(R.string.settings_car3d_retry, R.drawable.ic_car) {
                    CarSceneGuard.clear(context)
                    car3dOff = false
                }
            }
        }

        SavedReadingsCard(data, saved, onOpen = { onOpenSection(HomeSection.HISTORY) })

        // 3. Ficha del coche (#36): de lo guardado al elegirlo, sin peticiones.
        InfoBlockCard(VehicleDetailsFormat.block(data.vehicle.details))

        // 4. Cuenta.
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            BlockTitle(stringResource(R.string.home_account))
            OutlinedIconWideButton(R.string.home_change_vehicle, R.drawable.ic_swap, enabled = !busy) {
                // «Cambiar de vehículo» borra el historial (#38): se pregunta si lo hay, o si no se puede saber.
                if (hasSaved(saved)) confirmChange = true else onChangeVehicle()
            }
            OutlinedWideButton(R.string.home_update_profile, enabled = !busy, onClick = onUpdateProfile)
            OutlinedWideButton(R.string.home_forget_password, enabled = !busy, onClick = onForgetPassword)
            TextButton(onClick = { confirmLogout = true }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_logout), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.logout))
            }
        }

        // Versión, no afiliación y licencias (#10): sin peticiones.
        OutlinedWideButton(R.string.settings_licenses) { onOpenSection(HomeSection.LICENSES) }
    }
    if (confirmLogout) {
        LogoutConfirmDialog(
            onConfirm = {
                confirmLogout = false
                onLogout()
            },
            onDismiss = { confirmLogout = false },
        )
    }
    if (confirmChange) {
        ConfirmDialog(
            title = R.string.saved_change_title,
            text = R.string.saved_change_body,
            confirm = R.string.home_change_vehicle,
            onConfirm = {
                confirmChange = false
                onChangeVehicle()
            },
            onDismiss = { confirmChange = false },
        )
    }
}

/** Interruptor, número de días, «Ver evolución» y «Borrar historial» (#38). Sin valores ni fechas: Ajustes admite capturas. */
@Composable
private fun SavedReadingsCard(data: VehicleDataViewModel, saved: HistoryView?, onOpen: () -> Unit) {
    var askTurnOff by remember { mutableStateOf(false) }
    var askErase by remember { mutableStateOf(false) }
    if (saved == null) return

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        BlockTitle(stringResource(R.string.saved_settings_title))
        when (saved) {
            HistoryView.Unreadable -> Text(stringResource(R.string.saved_unreadable))
            HistoryView.NotErased -> {
                Text(stringResource(R.string.saved_not_erased))
                OutlinedWideButton(R.string.saved_retry_erase, onClick = data::eraseSaved)
            }
            is HistoryView.Available -> {
                val on = saved.mode == SavingMode.ON
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = on,
                            role = Role.Switch,
                            onValueChange = { wanted ->
                                when {
                                    wanted -> data.turnOnSaving()
                                    hasSaved(saved) -> askTurnOff = true
                                    else -> data.turnOffSaving(erase = false)
                                }
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.saved_switch), modifier = Modifier.weight(1f))
                    Switch(checked = on, onCheckedChange = null)
                }
                Text(HistoryFormat.savedDays(saved.readings.size))
                SecondaryText(stringResource(R.string.saved_what))
                SecondaryText(stringResource(R.string.saved_expiry))
            }
        }
        if (hasSaved(saved)) {
            if (saved is HistoryView.Available) OutlinedIconWideButton(R.string.saved_open, R.drawable.ic_chart, onClick = onOpen)
            OutlinedWideButton(R.string.saved_erase) { askErase = true }
        }
    }

    if (askTurnOff) {
        AlertDialog(
            onDismissRequest = { askTurnOff = false },
            title = { Text(stringResource(R.string.saved_off_title)) },
            text = { Text(stringResource(R.string.saved_off_body)) },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        askTurnOff = false
                        data.turnOffSaving(erase = false)
                    }) { Text(stringResource(R.string.saved_off_keep)) }
                    TextButton(onClick = {
                        askTurnOff = false
                        data.turnOffSaving(erase = true)
                    }) { Text(stringResource(R.string.saved_off_erase)) }
                    TextButton(onClick = { askTurnOff = false }) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
    }
    if (askErase) {
        ConfirmDialog(
            title = R.string.saved_erase_title,
            text = R.string.saved_erase_body,
            confirm = R.string.saved_erase,
            onConfirm = {
                askErase = false
                data.eraseSaved()
            },
            onDismiss = { askErase = false },
        )
    }
}

@Composable
private fun ConfirmDialog(
    @StringRes title: Int,
    @StringRes text: Int,
    @StringRes confirm: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Hay lecturas propias en disco (también las caducadas aún sin borrar), o no se puede saber. */
private fun hasSaved(saved: HistoryView?): Boolean = when (saved) {
    null, HistoryView.Unreadable -> true
    HistoryView.NotErased -> false
    is HistoryView.Available -> saved.readings.isNotEmpty() || saved.expiring > 0
}

/** Al múltiplo de 10 más cercano, dentro de 50..150. */
private fun snap(value: Float): Int = ((value / STEP).roundToInt() * STEP.toInt()).coerceIn(MIN_LIMIT.toInt(), MAX_LIMIT.toInt())

private const val MIN_LIMIT = 50f
private const val MAX_LIMIT = 150f
private const val STEP = 10f

/** 11 posiciones: 50, 60… 150. */
private const val STEPS = 9
