package io.github.techtsantana.kiaconnect.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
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
import io.github.techtsantana.kiaconnect.ui.StatusText
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import io.github.techtsantana.kiaconnect.ui.theme.statusColor
import java.time.ZoneId

/** Lo que una pantalla de datos ofrece tras un error de cuenta (las acciones de `DataAction`). */
internal class DataCallbacks(val onLogin: () -> Unit, val onImportProfile: () -> Unit, val onLogout: () -> Unit)

/**
 * La ruta `Home` (#9): Inicio del vehículo elegido (ficha mínima, sin VIN) y sus secciones, que se recorren con la barra
 * inferior (#21). Llegar aquí no hace peticiones; cada sección de datos hace la suya al abrirse por primera vez en la
 * visita (VehicleDataViewModel). Sin transiciones animadas entre secciones (S1 de #21, UiRulesTest): la ventana segura
 * cambia en la misma composición que el contenido.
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
    when (section) {
        HomeSection.OVERVIEW -> DashboardScreen(vehicle, data, onOpenSection, callbacks, modifier)
        HomeSection.STATUS -> StatusScreen(data, callbacks, { onOpenSection(HomeSection.OVERVIEW) }, modifier)
        HomeSection.LOCATION -> LocationScreen(data, callbacks, modifier)
        HomeSection.TRIPS -> TripsScreen(data, callbacks, onOpenSection, modifier)
        HomeSection.STATS -> StatsScreen(data, callbacks, onOpenSection, modifier)
        HomeSection.RAW -> RawJsonScreen(data, { onOpenSection(HomeSection.SETTINGS) }, modifier)
        HomeSection.UNUSED_FIELDS -> UnusedFieldsScreen(data, { onOpenSection(HomeSection.SETTINGS) }, modifier)
        HomeSection.HISTORY -> HistoryScreen(data, { onOpenSection(HomeSection.OVERVIEW) }, modifier)
        HomeSection.LICENSES -> LicensesScreen({ onOpenSection(HomeSection.SETTINGS) }, modifier)
        HomeSection.SETTINGS -> SettingsScreen(
            data = data,
            busy = busy,
            onOpenSection = onOpenSection,
            onChangeVehicle = onChangeVehicle,
            onUpdateProfile = onUpdateProfile,
            onForgetPassword = onForgetPassword,
            onLogout = onLogout,
            modifier = modifier,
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

/**
 * «Volver al inicio» o «Volver a Ajustes», arriba de una sub-sección (además del botón Atrás del sistema). Las raíces de
 * pestaña no lo llevan: la barra inferior ya lleva a ellas.
 */
@Composable
internal fun BackTo(@StringRes label: Int, onBack: () -> Unit) {
    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(label))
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

/** Texto secundario (#29): ayudas, avisos y «Leído por la app», en pequeño y en `onSurfaceVariant`. */
@Composable
internal fun SecondaryText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun LoadingRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BusyIndicator()
        StatusText(text)
    }
}

/**
 * El error de una lectura y la acción que ofrece, en una tarjeta con la franja y el icono de problema (#29); el texto
 * lo dice también. «Cerrar sesión» pide confirmación.
 */
@Composable
internal fun LoadFailure(failed: Load.Failed, onRetry: () -> Unit, callbacks: DataCallbacks) {
    var confirmLogout by remember { mutableStateOf(false) }
    GlassCard(modifier = Modifier.fillMaxWidth(), accent = statusColor(StatusLevel.PROBLEM)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_level_problem),
                contentDescription = null,
                tint = statusColor(StatusLevel.PROBLEM),
                modifier = Modifier.size(24.dp),
            )
            StatusText(failed.message, isError = true)
        }
        when (failed.action) {
            DataAction.RETRY -> WideButton(R.string.retry, onClick = onRetry)
            DataAction.LOGIN -> WideButton(R.string.home_login, onClick = callbacks.onLogin)
            DataAction.IMPORT_PROFILE -> WideButton(R.string.login_import_profile, onClick = callbacks.onImportProfile)
            DataAction.LOGOUT -> WideButton(R.string.logout) { confirmLogout = true }
            DataAction.NONE -> Unit
        }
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
