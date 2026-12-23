package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.readings.HistoryView
import io.github.techtsantana.kiaconnect.core.readings.SavingMode
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard
import java.time.Instant
import java.time.ZoneId

/**
 * «Evolución» (#38): el último dato guardado, con su antigüedad, y las gráficas de lo guardado en el móvil. No pide nada a
 * Kia. Los kilómetros de cada día revelan hábitos, así que va con la ventana segura (AppViewModel.SECURE_SECTIONS) y sin
 * selección ni botón de copiar o compartir.
 */
@Composable
internal fun HistoryScreen(data: VehicleDataViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val saved by data.savedSeries.collectAsStateWithLifecycle()

    ScreenColumn(modifier) {
        BackTo(R.string.home_back_overview, onBack)
        ScreenTitle(stringResource(R.string.saved_title))
        when (val view = saved) {
            null -> LoadingRow(stringResource(R.string.saved_loading))
            HistoryView.Unreadable -> EmptyState(stringResource(R.string.saved_unreadable))
            HistoryView.NotErased -> {
                EmptyState(stringResource(R.string.saved_not_erased))
                OutlinedWideButton(R.string.saved_retry_erase, onClick = data::eraseSaved)
            }
            is HistoryView.Available -> SavedSeries(view)
        }
    }
}

@Composable
private fun SavedSeries(view: HistoryView.Available) {
    val zone = remember { ZoneId.systemDefault() }
    var window by remember { mutableStateOf(HistoryWindow.DAYS) }
    val now = System.currentTimeMillis()

    HistoryFormat.expiring(view.expiring)?.let { EmptyState(it) }
    val last = HistoryFormat.last(view, now, zone)
    if (last == null) {
        EmptyState(stringResource(if (view.mode == SavingMode.ON) R.string.saved_empty_on else R.string.saved_empty_off))
        return
    }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        BlockTitle(last.title)
        Text(last.age, style = MaterialTheme.typography.titleMedium)
        SecondaryText(stringResource(R.string.saved_last_date, last.at))
        SecondaryText(HistoryFormat.NOT_CURRENT)
        last.rows.forEach { Text("${it.label}: ${it.value}") }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = window == HistoryWindow.DAYS,
            onClick = { window = HistoryWindow.DAYS },
            label = { Text(stringResource(R.string.saved_days)) },
            modifier = Modifier.heightIn(min = 48.dp),
        )
        FilterChip(
            selected = window == HistoryWindow.MONTHS,
            onClick = { window = HistoryWindow.MONTHS },
            label = { Text(stringResource(R.string.saved_months)) },
            modifier = Modifier.heightIn(min = 48.dp),
        )
    }
    SecondaryText(stringResource(R.string.saved_gaps))
    SecondaryText(stringResource(R.string.saved_bars))

    val today = remember(view) { Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zone).toLocalDate() }
    val charts = remember(view, window, today) { HistoryFormat.charts(view.readings, window, today) }
    val kilometers = HistoryFormat.kilometersNote(view.readings, window, today)
    if (charts.isEmpty() && kilometers == null) EmptyState(stringResource(R.string.saved_no_chart))
    charts.forEach { BarChart(it) }
    kilometers?.let { EmptyState(it) }
}
