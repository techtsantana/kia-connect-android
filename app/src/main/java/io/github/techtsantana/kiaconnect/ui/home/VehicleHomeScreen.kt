package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.ui.LogoutConfirmDialog
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle

/**
 * Inicio provisional hasta #9 (#8): muestra el vehículo elegido (versión mínima, sin VIN) y no hace peticiones.
 */
@Composable
fun VehicleHomeScreen(
    vehicle: Vehicle,
    busy: Boolean,
    onChangeVehicle: () -> Unit,
    onUpdateProfile: () -> Unit,
    onForgetPassword: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmLogout by remember { mutableStateOf(false) }
    ScreenColumn(modifier) {
        ScreenTitle(vehicle.nickname ?: vehicle.vehicleName ?: stringResource(R.string.vehicles_no_name))
        Text(stringResource(R.string.home_no_data))
        Button(onClick = onChangeVehicle, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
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
