package io.github.techtsantana.kiaconnect.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.BusyIndicator
import io.github.techtsantana.kiaconnect.ui.ImportReason
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tipos que ofrece «Abrir fichero…»: muchos gestores marcan un `.json` como texto o como binario. */
private val PROFILE_MIME_TYPES = arrayOf("application/json", "text/plain", "application/octet-stream")

/**
 * Importar el perfil de firma (#8). Sin campo de texto: el teclado no ve el JSON. «Abrir fichero…» (recomendado) usa
 * el selector del sistema, sin permisos nuevos; «Pegar» lee el portapapeles solo al pulsarlo y después lo borra (S2).
 */
@Composable
fun ProfileImportScreen(
    viewModel: ProfileImportViewModel,
    reason: ImportReason,
    onImported: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val clearRequested by viewModel.clipboardClearRequested.collectAsStateWithLifecycle()
    val clipboardNotice by viewModel.clipboardNotice.collectAsStateWithLifecycle()
    val busy = phase == ImportPhase.Importing

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val read = withContext(Dispatchers.IO) { readUri(context.contentResolver, uri) }
                when (read) {
                    null -> viewModel.onSourceProblem(SourceProblem.UNREADABLE)
                    TextRead.TooLarge -> viewModel.onSourceProblem(SourceProblem.TOO_LARGE)
                    TextRead.NotText -> viewModel.onSourceProblem(SourceProblem.NOT_TEXT)
                    is TextRead.Ok -> viewModel.importFromFile(read.text)
                }
            }
        }
    }

    LaunchedEffect(clearRequested) {
        if (clearRequested) viewModel.onClipboardCleared(clearClipboard(context))
    }

    ScreenColumn(modifier) {
        ScreenTitle(stringResource(R.string.import_title))
        Text(
            stringResource(
                when (reason) {
                    ImportReason.FIRST_RUN -> R.string.import_body_first_run
                    ImportReason.INVALID -> R.string.import_body_invalid
                    ImportReason.UPDATE -> R.string.import_body_update
                },
            ),
        )
        Text(stringResource(R.string.import_recommend_file))
        Text(stringResource(R.string.import_clipboard_warning), style = MaterialTheme.typography.bodySmall)

        when (val current = phase) {
            ImportPhase.Importing -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BusyIndicator()
                StatusText(stringResource(R.string.import_importing))
            }
            is ImportPhase.Failed -> StatusText(current.message, isError = true)
            ImportPhase.Done -> StatusText(stringResource(R.string.import_done))
            ImportPhase.Idle -> Unit
        }
        clipboardNotice?.let { notice ->
            StatusText(
                stringResource(
                    when (notice) {
                        ClipboardNotice.CLEARED -> R.string.import_clipboard_cleared
                        ClipboardNotice.CLEAR_IT_YOURSELF -> R.string.import_clipboard_clear_yourself
                    },
                ),
            )
        }

        if (phase == ImportPhase.Done) {
            Button(onClick = onImported, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.import_continue))
            }
        } else {
            Button(
                onClick = { openFile.launch(PROFILE_MIME_TYPES) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.import_open_file))
            }
            OutlinedButton(
                onClick = { viewModel.importFromClipboard(clipboardText(context)) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.import_paste))
            }
        }
        if (reason == ImportReason.UPDATE && phase != ImportPhase.Done) {
            TextButton(onClick = onBack, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.back))
            }
        }
    }
}
