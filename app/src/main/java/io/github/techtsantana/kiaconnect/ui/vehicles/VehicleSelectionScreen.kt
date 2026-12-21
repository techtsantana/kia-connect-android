package io.github.techtsantana.kiaconnect.ui.vehicles

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.theme.LocalPalette
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.ui.BusyIndicator
import io.github.techtsantana.kiaconnect.ui.LogoutConfirmDialog
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText

/** Elegir vehículo (#8). La lista se pide al entrar (una petición por visita); cada fila muestra solo el final del VIN. */
@Composable
fun VehicleSelectionScreen(
    viewModel: VehiclesViewModel,
    onChosen: (Vehicle, Boolean) -> Unit,
    onLogin: () -> Unit,
    onImportProfile: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.start() }
    LaunchedEffect(phase) {
        val current = phase
        if (current is VehiclesPhase.Chosen) onChosen(current.vehicle, current.saved)
    }

    ScreenColumn(modifier) {
        ScreenTitle(stringResource(R.string.vehicles_title))
        when (val current = phase) {
            VehiclesPhase.Loading, is VehiclesPhase.Chosen -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BusyIndicator()
                StatusText(stringResource(R.string.vehicles_loading))
            }
            VehiclesPhase.Empty -> StatusText(stringResource(R.string.vehicles_empty))
            is VehiclesPhase.Loaded -> current.items.forEach { item ->
                VehicleRow(item = item, onSelect = { viewModel.select(item.vehicle) })
            }
            is VehiclesPhase.Failed -> {
                StatusText(current.message, isError = true)
                when (current.action) {
                    VehiclesAction.RETRY -> ActionButton(R.string.retry, viewModel::retry)
                    VehiclesAction.LOGIN -> ActionButton(R.string.vehicles_login, onLogin)
                    VehiclesAction.IMPORT_PROFILE -> ActionButton(R.string.login_import_profile, onImportProfile)
                    VehiclesAction.LOGOUT -> ActionButton(R.string.logout) { confirmLogout = true }
                    VehiclesAction.NONE -> Unit
                }
            }
        }
        OutlinedButton(onClick = { confirmLogout = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.logout))
        }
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
}

@Composable
private fun ActionButton(@StringRes label: Int, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(label))
    }
}

/** Fila con semántica fusionada y papel de botón de opción (TalkBack la lee entera). */
@Composable
private fun VehicleRow(item: VehicleItem, onSelect: () -> Unit) {
    // Cristal como GlassCard (#27), pero con su propio relleno: la fila entera es el botón de opción.
    OutlinedCard(
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = LocalPalette.current.glassAlpha),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(selected = false, role = Role.RadioButton, onClick = onSelect)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(selected = false, onClick = null)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title ?: stringResource(R.string.vehicles_no_name), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(engineLabel(item.engineType)))
                if (item.vinTail.isNotEmpty()) Text(stringResource(R.string.vehicles_vin, item.vinTail))
            }
        }
    }
}

/** Texto del tipo de motor; también lo usa el encabezado de Inicio (#29). */
@StringRes
internal fun engineLabel(type: EngineType): Int = when (type) {
    EngineType.ICE -> R.string.engine_ice
    EngineType.HEV -> R.string.engine_hev
    EngineType.PHEV -> R.string.engine_phev
    EngineType.EV -> R.string.engine_ev
    EngineType.UNKNOWN -> R.string.engine_unknown
}
