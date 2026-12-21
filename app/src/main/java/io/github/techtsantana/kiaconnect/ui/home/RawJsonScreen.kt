package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import io.github.techtsantana.kiaconnect.ui.theme.LocalLayoutSpec
import java.time.ZoneId

/**
 * «Datos en crudo» (#9): lo leído en esta visita, siempre redactado (QT9-2: sin conmutador). Solo recibe texto ya
 * redactado por VehicleDataViewModel. Sin selección ni botón de copiar. Se pinta por líneas en una LazyColumn, sin
 * ajuste de línea y con desplazamiento horizontal. Sin capturas (QT9-1 = a).
 */
@Composable
internal fun RawJsonScreen(data: VehicleDataViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val entries by data.rawEntries.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val blocks = remember(entries) { entries.map { it.text.lines() } }
    val spec = LocalLayoutSpec.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spec.screenPaddingDp.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { BackTo(R.string.home_back_settings, onBack) }
        item { ScreenTitle(stringResource(R.string.raw_title)) }
        item { StatusText(stringResource(R.string.raw_header)) }
        if (entries.isEmpty()) item { Text(stringResource(R.string.raw_empty)) }
        entries.forEachIndexed { index, entry ->
            item(key = "title-$index") {
                BlockTitle(stringResource(R.string.raw_block, entry.title, clockTime(entry.fetchedAtMillis, zone)))
            }
            val lines = blocks[index]
            items(count = lines.size, key = { line -> "line-$index-$line" }) { line ->
                Text(
                    text = lines[line],
                    softWrap = false,
                    maxLines = 1,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )
            }
        }
    }
}
