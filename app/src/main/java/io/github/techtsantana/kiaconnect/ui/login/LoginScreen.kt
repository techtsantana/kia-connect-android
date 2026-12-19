package io.github.techtsantana.kiaconnect.ui.login

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.BusyIndicator
import io.github.techtsantana.kiaconnect.ui.LoginReason
import io.github.techtsantana.kiaconnect.ui.LogoutConfirmDialog
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText

/**
 * Login (#8). Los campos viven en `remember { TextFieldState() }`, nunca en estado restaurable: al girar el móvil se
 * pierde lo escrito (coste aceptado) y al salir de la pantalla se vacían. La contraseña va en un campo seguro (no deja
 * copiar ni cortar). Mientras el login está en marcha solo se ofrece «Cerrar sesión», no «Cancelar» (S12).
 */
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    reason: LoginReason,
    onLoggedIn: () -> Unit,
    onImportProfile: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val username = remember { TextFieldState() }
    val password = remember { TextFieldState() }
    var confirmLogout by remember { mutableStateOf(false) }
    var stillRunning by remember { mutableStateOf(false) }
    val phase = state.phase
    val submitting = phase == LoginPhase.Submitting

    DisposableEffect(Unit) {
        onDispose {
            username.clearText()
            password.clearText()
        }
    }
    LaunchedEffect(phase) {
        if (phase == LoginPhase.Done) {
            password.clearText()
            onLoggedIn()
        }
    }
    BackHandler(enabled = submitting) { stillRunning = true }

    ScreenColumn(modifier.imePadding()) {
        ScreenTitle(
            stringResource(if (reason == LoginReason.NEEDS_PASSWORD) R.string.login_title_password else R.string.login_title),
        )
        if (reason == LoginReason.NEEDS_PASSWORD) Text(stringResource(R.string.login_needs_password))

        OutlinedTextField(
            state = username,
            enabled = !submitting,
            label = { Text(stringResource(R.string.login_username)) },
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentType = ContentType.Username },
        )
        OutlinedSecureTextField(
            state = password,
            enabled = !submitting,
            label = { Text(stringResource(R.string.login_password)) },
            isError = phase is LoginPhase.Failed,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = state.rememberPassword,
                    enabled = !submitting,
                    role = Role.Checkbox,
                    onValueChange = viewModel::setRememberPassword,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(checked = state.rememberPassword, onCheckedChange = null, enabled = !submitting)
            Text(stringResource(R.string.login_remember))
        }
        Text(stringResource(R.string.login_remember_hint), style = MaterialTheme.typography.bodySmall)

        when (phase) {
            LoginPhase.Submitting -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BusyIndicator()
                    StatusText(stringResource(R.string.login_submitting))
                }
                OutlinedButton(
                    onClick = { confirmLogout = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.logout))
                }
            }
            LoginPhase.ConsentRequired -> {
                StatusText(stringResource(R.string.login_consent), isError = true)
                TextButton(onClick = viewModel::dismissError) { Text(stringResource(R.string.login_understood)) }
            }
            is LoginPhase.Failed -> {
                StatusText(phase.message, isError = true)
                if (phase.offerTruncate) {
                    OutlinedButton(
                        onClick = {
                            viewModel.submit(username.text.toString(), password.text.toString(), truncateTo20 = true)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.login_truncate))
                    }
                }
                when (phase.action) {
                    LoginAction.IMPORT_PROFILE -> OutlinedButton(
                        onClick = onImportProfile,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.login_import_profile))
                    }
                    LoginAction.LOGOUT -> OutlinedButton(
                        onClick = { confirmLogout = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.logout))
                    }
                    LoginAction.NONE -> Unit
                }
            }
            LoginPhase.Idle, LoginPhase.Done -> Unit
        }

        if (!submitting) {
            Button(
                onClick = { viewModel.submit(username.text.toString(), password.text.toString()) },
                enabled = username.text.isNotBlank() && password.text.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.login_submit))
            }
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
    if (stillRunning) {
        AlertDialog(
            onDismissRequest = { stillRunning = false },
            title = { Text(stringResource(R.string.login_running_title)) },
            text = { Text(stringResource(R.string.login_running_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        stillRunning = false
                        confirmLogout = true
                    },
                ) {
                    Text(stringResource(R.string.logout))
                }
            },
            dismissButton = {
                TextButton(onClick = { stillRunning = false }) { Text(stringResource(R.string.login_keep_waiting)) }
            },
        )
    }
}
