package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.read.ReadError
import io.github.techtsantana.kiaconnect.ui.BusyIndicator
import io.github.techtsantana.kiaconnect.ui.StatusText
import java.time.ZoneId

/**
 * Diálogo de «Forzar lectura» (#9, pendiente de #7): lo que cuesta, el cupo, lo que queda y el dato de 12 V con su
 * antigüedad. «Forzar» solo se activa si la comprobación previa no encuentra motivo de rechazo; si lo encuentra, se
 * muestra el mismo mensaje que daría el lector.
 */
@Composable
internal fun ForceRefreshDialog(state: ForceState, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    when (state) {
        ForceState.Idle -> Unit
        is ForceState.Confirming -> ConfirmDialog(state.preview, onConfirm, onDismiss)
        ForceState.Running -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.force_title)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BusyIndicator()
                    StatusText(stringResource(R.string.force_running))
                }
            },
            confirmButton = {},
        )
        is ForceState.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.force_failed_title)) },
            text = { StatusText(state.message, isError = true) },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.force_close)) } },
        )
    }
}

@Composable
private fun ConfirmDialog(preview: ForcePreview, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val now = System.currentTimeMillis()
    val battery = preview.batteryPercent?.let { percent ->
        val updatedAt = preview.batteryUpdatedAt
        if (updatedAt == null) {
            "$percent %, ${StatusFormat.UNKNOWN_TIME.lowercase(SPANISH)}"
        } else {
            val millis = updatedAt.toEpochMilli()
            "$percent %, dato de ${StatusFormat.age(millis, now)} (${dateTime(millis, zone)})"
        }
    } ?: StatusFormat.NO_READING
    val denial = preview.denial
    val reason = when {
        preview.unsupported -> ReadError.Unsupported.userMessage
        denial != null -> ReadError.ForceDenied(denial, null).userMessage
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.force_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.force_cost))
                Text(stringResource(R.string.force_battery, battery))
                val forcedToday = preview.forcedToday
                val remaining = preview.remaining
                if (forcedToday != null && remaining != null) {
                    Text(stringResource(R.string.force_quota, forcedToday))
                    preview.nextAllowedAtMillis?.let { Text(stringResource(R.string.force_next, dateTime(it, zone))) }
                    Text(stringResource(R.string.force_remaining, remaining))
                } else {
                    Text(stringResource(R.string.force_budget_unknown))
                }
                if (reason != null) StatusText(reason, isError = true)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = preview.canForce) { Text(stringResource(R.string.force_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
