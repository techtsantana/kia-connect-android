package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import io.github.techtsantana.kiaconnect.ui.theme.LocalLayoutSpec

/**
 * «Campos sin interpretar» (#36): los nombres de los campos del estado que ha mandado el coche y la app no usa, sin
 * valores. Sale del estado ya leído en la visita: no pide nada a Kia. La lista describe el equipamiento del coche, así
 * que va con la ventana segura (AppViewModel.SECURE_SECTIONS) y sin selección ni botón de copiar o compartir.
 */
@Composable
internal fun UnusedFieldsScreen(data: VehicleDataViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val status by data.status.collectAsStateWithLifecycle()
    val fields = (status as? Load.Loaded)?.value?.status?.unusedFields
    val spec = LocalLayoutSpec.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spec.screenPaddingDp.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { BackTo(R.string.home_back_settings, onBack) }
        item { ScreenTitle(stringResource(R.string.unused_title)) }
        if (fields == null) {
            UnusedFieldsFormat.noListLine(status)?.let { line -> item { StatusText(line) } }
        } else {
            item { StatusText(stringResource(R.string.unused_header)) }
            UnusedFieldsFormat.truncatedLine(fields)?.let { line -> item { StatusText(line) } }
            for (section in UnusedFieldsFormat.sections(fields)) {
                item(key = section.title) { BlockTitle(section.title) }
                section.help?.let { help -> item { SecondaryText(help) } }
                items(count = section.names.size, key = { "${section.title}-$it" }) { index ->
                    Text(section.names[index], style = MaterialTheme.typography.bodyMedium)
                }
            }
            UnusedFieldsFormat.hiddenLine(fields)?.let { line -> item { Text(line) } }
            if (UnusedFieldsFormat.allUsed(fields)) item { Text(stringResource(R.string.unused_none)) }
        }
    }
}
