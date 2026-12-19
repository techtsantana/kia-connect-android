package io.github.techtsantana.kiaconnect.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.ui.BusyIndicator
import io.github.techtsantana.kiaconnect.ui.HomeSection
import io.github.techtsantana.kiaconnect.ui.LogoutConfirmDialog
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import java.time.ZoneId

/** Lo que una pantalla de datos ofrece tras un error de cuenta (las acciones de `DataAction`). */
internal class DataCallbacks(val onLogin: () -> Unit, val onImportProfile: () -> Unit, val onLogout: () -> Unit)

/**
 * La ruta `Home` (#9): «Resumen» del vehículo elegido (ficha mínima, sin VIN) y sus secciones. Llegar aquí no hace
 * peticiones; cada sección de datos hace la suya al abrirse por primera vez en la visita (VehicleDataViewModel).
 */
@Composable
fun VehicleHomeScreen(
    vehicle: Vehicle,
    section: HomeSection,
    data: VehicleDataViewModel,
    busy: Boolean,
    onOpenSection: (HomeSection) -> Unit,
    onChangeVehicle: () -> Unit,
    onUpdateProfile: () -> Unit,
    onForgetPassword: () -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val callbacks = remember(onLogin, onUpdateProfile, onLogout) { DataCallbacks(onLogin, onUpdateProfile, onLogout) }
    val back = { onOpenSection(HomeSection.OVERVIEW) }
    when (section) {
        HomeSection.OVERVIEW -> Overview(
            vehicle = vehicle,
            data = data,
            busy = busy,
            onOpenSection = onOpenSection,
            onChangeVehicle = onChangeVehicle,
            onUpdateProfile = onUpdateProfile,
            onForgetPassword = onForgetPassword,
            onLogout = onLogout,
            modifier = modifier,
        )
        HomeSection.STATUS -> StatusScreen(data, callbacks, back, modifier)
        HomeSection.LOCATION -> LocationScreen(data, callbacks, back, modifier)
        HomeSection.TRIPS -> TripsScreen(data, callbacks, back, modifier)
        HomeSection.STATS -> StatsScreen(data, callbacks, back, modifier)
        HomeSection.RAW -> RawJsonScreen(data, back, modifier)
        HomeSection.SETTINGS -> SettingsScreen(data, back, modifier)
    }
}

@Composable
private fun Overview(
    vehicle: Vehicle,
    data: VehicleDataViewModel,
    busy: Boolean,
    onOpenSection: (HomeSection) -> Unit,
    onChangeVehicle: () -> Unit,
    onUpdateProfile: () -> Unit,
    onForgetPassword: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmLogout by remember { mutableStateOf(false) }
    ScreenColumn(modifier) {
        ScreenTitle(vehicle.nickname ?: vehicle.vehicleName ?: stringResource(R.string.vehicles_no_name))
        BudgetLine(data)
        SectionButton(R.string.home_status) { onOpenSection(HomeSection.STATUS) }
        SectionButton(R.string.home_location) { onOpenSection(HomeSection.LOCATION) }
        SectionButton(R.string.home_trips) { onOpenSection(HomeSection.TRIPS) }
        SectionButton(R.string.home_stats) { onOpenSection(HomeSection.STATS) }
        SectionButton(R.string.home_raw) { onOpenSection(HomeSection.RAW) }
        SectionButton(R.string.home_settings) { onOpenSection(HomeSection.SETTINGS) }

        BlockTitle(stringResource(R.string.home_account))
        OutlinedButton(onClick = onChangeVehicle, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.home_change_vehicle))
        }
        OutlinedButton(onClick = onUpdateProfile, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.home_update_profile))
        }
        OutlinedButton(onClick = onForgetPassword, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.home_forget_password))
        }
        TextButton(onClick = { confirmLogout = true }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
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

/** «Quedan N peticiones hoy (de L)», el bloqueo de Kia o que el contador no se puede leer. Lectura local. */
@Composable
internal fun BudgetLine(data: VehicleDataViewModel) {
    val budget by data.budget.collectAsStateWithLifecycle()
    val readable by data.budgetReadable.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val status = budget
    when {
        status != null -> StatusText(BudgetFormat.line(status, System.currentTimeMillis(), zone))
        !readable -> StatusText(BudgetFormat.UNREADABLE, isError = true)
        else -> StatusText(stringResource(R.string.home_budget_loading))
    }
}

@Composable
private fun SectionButton(@StringRes label: Int, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(label))
    }
}

/** «Volver al resumen», arriba de cada sección (además del botón Atrás del sistema). */
@Composable
internal fun BackToOverview(onBack: () -> Unit) {
    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.home_back_overview))
    }
}

@Composable
internal fun WideButton(@StringRes label: Int, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(label))
    }
}

@Composable
internal fun OutlinedWideButton(@StringRes label: Int, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(label))
    }
}

/** Título de bloque, marcado como encabezado para TalkBack. */
@Composable
internal fun BlockTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

/** Un bloque «etiqueta: valor»; los avisos, en el color de error. */
@Composable
internal fun InfoBlockView(block: InfoBlock) {
    BlockTitle(block.title)
    block.rows.forEach { row ->
        Text(
            text = "${row.label}: ${row.value}",
            color = if (row.warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun LoadingRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BusyIndicator()
        StatusText(text)
    }
}

/** El error de una lectura y la acción que ofrece; «Cerrar sesión» pide confirmación. */
@Composable
internal fun LoadFailure(failed: Load.Failed, onRetry: () -> Unit, callbacks: DataCallbacks) {
    var confirmLogout by remember { mutableStateOf(false) }
    StatusText(failed.message, isError = true)
    when (failed.action) {
        DataAction.RETRY -> WideButton(R.string.retry, onClick = onRetry)
        DataAction.LOGIN -> WideButton(R.string.home_login, onClick = callbacks.onLogin)
        DataAction.IMPORT_PROFILE -> WideButton(R.string.login_import_profile, onClick = callbacks.onImportProfile)
        DataAction.LOGOUT -> WideButton(R.string.logout) { confirmLogout = true }
        DataAction.NONE -> Unit
    }
    if (confirmLogout) {
        LogoutConfirmDialog(
            onConfirm = {
                confirmLogout = false
                callbacks.onLogout()
            },
            onDismiss = { confirmLogout = false },
        )
    }
}
