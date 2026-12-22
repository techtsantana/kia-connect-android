package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.ui.HomeSection
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import java.time.ZoneId

/**
 * «Estadísticas» (#9): «Últimos 30 días» (se pide al abrir) y «Desde siempre» (al tocarlo), cada periodo una vez por
 * visita. Sin capturas (QT9-1 = a). Segmento de la pestaña «Viajes» (#21). Arriba, el consumo medio
 * del estado, si ya está leído, y el reparto del consumo (#37); después, las gráficas por día (#21) o, en «Desde siempre»,
 * por mes. Todo con lo ya leído.
 */
@Composable
internal fun StatsScreen(
    data: VehicleDataViewModel,
    callbacks: DataCallbacks,
    onOpenSection: (HomeSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val period by data.historyPeriod.collectAsStateWithLifecycle()
    val history by data.history.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val loading = history == Load.Loading

    ScreenColumn(modifier) {
        TripsStatsSwitch(HomeSection.STATS, onOpenSection)
        ScreenTitle(stringResource(R.string.stats_title))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = period == DrivingPeriod.LAST_30_DAYS,
                onClick = { data.showHistory(DrivingPeriod.LAST_30_DAYS) },
                enabled = !loading,
                label = { Text(stringResource(R.string.stats_last_30)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = period == DrivingPeriod.ALL_TIME,
                onClick = { data.showHistory(DrivingPeriod.ALL_TIME) },
                enabled = !loading,
                label = { Text(stringResource(R.string.stats_all_time)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        FuelEconomyCard(data, zone)
        when (val state = history) {
            Load.Idle, Load.Loading -> LoadingRow(stringResource(R.string.stats_loading))
            Load.NoData -> EmptyState(stringResource(R.string.stats_no_data))
            is Load.Failed -> LoadFailure(state, data::refreshHistory, callbacks)
            is Load.Loaded -> {
                val blocks = TripsFormat.history(state.value)
                if (blocks.isEmpty()) {
                    EmptyState(stringResource(R.string.stats_none))
                } else {
                    ConsumptionShareCard(ConsumptionFormat.share(state.value))
                    val charts = listOfNotNull(
                        ChartFormat.consumptionPerDay(state.value),
                        ChartFormat.distancePerDay(state.value),
                        ChartFormat.consumptionPerMonth(state.value),
                        ChartFormat.distancePerMonth(state.value),
                    )
                    if (charts.isEmpty()) StatusText(stringResource(R.string.chart_empty))
                    charts.forEach { BarChart(it) }
                }
                blocks.forEach { InfoBlockCard(it) }
                SecondaryText(stringResource(R.string.home_fetched, clockTime(state.fetchedAtMillis, zone)))
                OutlinedWideButton(R.string.home_refresh, onClick = data::refreshHistory)
            }
        }
    }
}

/**
 * Los consumos medios del estado (#37), solo si ya está leído en la visita: aquí no se pide nada. No sale en un eléctrico.
 * Va fuera del `when` de las estadísticas para que se vea aunque Kia no las dé.
 */
@Composable
private fun FuelEconomyCard(data: VehicleDataViewModel, zone: ZoneId) {
    if (data.vehicle.engineType == EngineType.EV) return
    val status by data.status.collectAsStateWithLifecycle()
    val read = (status as? Load.Loaded<StatusView>)?.value?.status
    val title = stringResource(R.string.stats_fuel_title)
    if (read == null) {
        InfoBlockCard(InfoBlock(title, emptyList(), BlockKind.ENERGY, stringResource(R.string.stats_fuel_unread)))
        return
    }
    val rows = StatusFormat.economy(read).ifEmpty { listOf(InfoRow("Consumo medio", StatusFormat.NOT_SENT)) }
    val time = StatusFormat.dataTime(read.updatedAt, System.currentTimeMillis(), zone)
    InfoBlockCard(InfoBlock(title, rows, BlockKind.ENERGY, stringResource(R.string.stats_fuel_note, time)))
}
