package io.github.techtsantana.kiaconnect.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.theme.LocalLayoutSpec
import io.github.techtsantana.kiaconnect.ui.theme.WidthClass

/**
 * El almacén no se puede leer (#8): `SessionState.Unreadable` o un perfil ilegible. «Reintentar» vuelve a resolver la
 * ruta sin peticiones; «Cerrar sesión» (con confirmación) es la salida.
 */
@Composable
fun UnreadableScreen(busy: Boolean, onRetry: () -> Unit, onLogout: () -> Unit, modifier: Modifier = Modifier) {
    var confirmLogout by remember { mutableStateOf(false) }
    ScreenColumn(modifier) {
        ScreenTitle(stringResource(R.string.unreadable_title))
        Text(stringResource(R.string.unreadable_body))
        if (busy) BusyIndicator()
        Button(onClick = onRetry, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.retry))
        }
        OutlinedButton(
            onClick = { confirmLogout = true },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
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

/**
 * Columna con scroll, margen y separación comunes a las pantallas (#8). Desde #27, con la escala de [LocalLayoutSpec]:
 * margen lateral según el ancho, contenido centrado y como mucho `maxContentWidthDp` de ancho, y separación de 16 dp en
 * móvil (24 dp en el resto).
 */
@Composable
internal fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val spec = LocalLayoutSpec.current
    val gap = if (spec.widthClass == WidthClass.COMPACT) 16.dp else 24.dp
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = spec.maxContentWidthDp.dp)
                .fillMaxWidth()
                .padding(horizontal = spec.screenPaddingDp.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            content()
        }
    }
}

/** Título de pantalla, marcado como encabezado para TalkBack. */
@Composable
internal fun ScreenTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() },
    )
}

/** Estado o error que TalkBack anuncia al aparecer. Con [isError], en el color de error (y con texto propio). */
@Composable
internal fun StatusText(text: String, isError: Boolean = false) {
    Text(
        text = text,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Indicador de progreso con descripción para TalkBack. */
@Composable
internal fun BusyIndicator() {
    val description = stringResource(R.string.loading)
    CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = description })
}

/** Confirmación de «Cerrar sesión»: avisa de que también se borra el perfil de firma. */
@Composable
internal fun LogoutConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.logout_confirm_title)) },
        text = { Text(stringResource(R.string.logout_confirm_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.logout)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
