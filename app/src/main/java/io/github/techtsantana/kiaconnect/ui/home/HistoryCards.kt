package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.readings.SavingMode
import io.github.techtsantana.kiaconnect.ui.StatusText
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard

/**
 * Lo que enseña Inicio de lo guardado en el móvil (#38): la pregunta mientras no haya respuesta y, después, solo que hay un
 * dato y de hace cuánto. La respuesta se borra con la entrada del historial, así que se vuelve a preguntar al cambiar de
 * coche, al entrar con otro usuario y tras cerrar sesión. Inicio admite capturas y aquí no llega ningún valor
 * (UiRulesTest.overviewShowsOnlyStatus): los valores están en «Evolución», con la ventana segura. Apagado o ilegible, nada.
 * Con el estado leído ([statusLoaded]), solo el botón.
 */
@Composable
internal fun SavedCards(data: VehicleDataViewModel, statusLoaded: Boolean, onOpen: () -> Unit) {
    val mode by data.savingMode.collectAsStateWithLifecycle()
    val savedAt by data.lastSavedAt.collectAsStateWithLifecycle()
    if (mode == SavingMode.UNDECIDED) AskCard(data)

    val at = savedAt ?: return
    if (statusLoaded) {
        OutlinedIconWideButton(R.string.saved_open, R.drawable.ic_chart, onClick = onOpen)
        return
    }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_level_info),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Text(DashboardFormat.savedNotice(at, System.currentTimeMillis()))
        }
        OutlinedIconWideButton(R.string.saved_open, R.drawable.ic_chart, onClick = onOpen)
    }
}

/** No se guarda nada hasta contestar, y la respuesta vale desde la siguiente lectura. */
@Composable
private fun AskCard(data: VehicleDataViewModel) {
    val notice by data.notice.collectAsStateWithLifecycle()
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        BlockTitle(stringResource(R.string.saved_ask_title))
        Text(stringResource(R.string.saved_ask_what))
        SecondaryText(stringResource(R.string.saved_what))
        SecondaryText(stringResource(R.string.saved_expiry))
        SecondaryText(stringResource(R.string.saved_ask_control))
        notice?.let { StatusText(it, isError = true) }
        WideButton(R.string.saved_ask_yes, onClick = data::turnOnSaving)
        OutlinedWideButton(R.string.saved_ask_no) { data.turnOffSaving(erase = false) }
    }
}
