package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.ui.HomeSection
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * «Viajes» (#9): el mes con «‹» y «›» (sin pasar del mes en curso), su resumen, la lista de días y, al tocar uno, sus
 * viajes. Cada mes y cada día se piden una vez por visita. Sin capturas (QT9-1 = a). Raíz de la pestaña «Viajes» (#21).
 * Las medias, la comparación con el mes anterior (1 petición, solo al tocar su botón) y el viaje más largo son de #37.
 * Las gráficas (#21) solo dibujan lo ya leído; la lista de días sigue siendo la vía accesible y la que pide cada día.
 */
@Composable
internal fun TripsScreen(
    data: VehicleDataViewModel,
    callbacks: DataCallbacks,
    onOpenSection: (HomeSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val month by data.month.collectAsStateWithLifecycle()
    val monthTrips by data.monthTrips.collectAsStateWithLifecycle()
    val selectedDay by data.selectedDay.collectAsStateWithLifecycle()
    val dayTrips by data.dayTrips.collectAsStateWithLifecycle()
    val previousMonth by data.previousMonth.collectAsStateWithLifecycle()
    val openedDays by data.openedDays.collectAsStateWithLifecycle()
    val loading = monthTrips == Load.Loading || dayTrips == Load.Loading || previousMonth == Load.Loading
    val current = YearMonth.now(ZoneId.of("Europe/Madrid"))
    val previousLabel = stringResource(R.string.trips_prev)
    val nextLabel = stringResource(R.string.trips_next)

    ScreenColumn(modifier) {
        TripsStatsSwitch(HomeSection.TRIPS, onOpenSection)
        ScreenTitle(stringResource(R.string.trips_title))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = { data.showMonth(month.minusMonths(1)) },
                enabled = !loading,
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = previousLabel },
            ) { Text("‹") }
            Text(month.format(MONTH_FORMAT), style = MaterialTheme.typography.titleMedium)
            TextButton(
                onClick = { data.showMonth(month.plusMonths(1)) },
                enabled = !loading && month.isBefore(current),
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = nextLabel },
            ) { Text("›") }
        }

        when (val state = monthTrips) {
            Load.Idle, Load.Loading -> LoadingRow(stringResource(R.string.trips_loading))
            Load.NoData -> EmptyState(stringResource(R.string.trips_no_data))
            is Load.Failed -> LoadFailure(state, data::refreshMonth, callbacks)
            is Load.Loaded -> {
                val trips = state.value
                SummaryCard(stringResource(R.string.trips_month_summary), TripsFormat.summary(trips.summary))
                TripsSummaryFormat.averages(trips, state.fetchedAtMillis)?.let { averages ->
                    InfoBlockCard(averages)
                    Comparison(data, state, callbacks, enabled = !loading)
                }
                if (trips.days.isEmpty()) {
                    EmptyState(stringResource(R.string.trips_none))
                } else {
                    ChartFormat.tripsPerDay(trips)?.let { BarChart(it) } ?: StatusText(stringResource(R.string.chart_empty))
                    TripsSummaryFormat.longestTrip(trips, openedDays.days, state.fetchedAtMillis)?.let { InfoBlockCard(it) }
                    BlockTitle(stringResource(R.string.trips_days))
                    trips.days.forEach { entry ->
                        val day = TripsFormat.dayOf(entry.day, month)
                        val count = entry.tripCount?.toString() ?: StatusFormat.NO_READING
                        if (day == null) {
                            Text(stringResource(R.string.trips_day_unknown, entry.day?.take(MAX_DAY_TEXT) ?: StatusFormat.NO_READING))
                        } else {
                            OutlinedTextButton(
                                text = stringResource(R.string.trips_day_count, TripsFormat.dayLabel(day), count),
                                enabled = !loading,
                                onClick = { data.openDay(day) },
                            )
                        }
                    }
                }
                SecondaryText(stringResource(R.string.home_fetched, clockTime(state.fetchedAtMillis, ZoneId.systemDefault())))
                OutlinedWideButton(R.string.home_refresh, enabled = !loading, onClick = data::refreshMonth)
            }
        }

        val day = selectedDay
        if (day != null) {
            BlockTitle(stringResource(R.string.trips_day_title, TripsFormat.dayLabel(day)))
            when (val state = dayTrips) {
                Load.Idle, Load.Loading -> LoadingRow(stringResource(R.string.trips_loading))
                Load.NoData -> EmptyState(stringResource(R.string.trips_no_data))
                is Load.Failed -> LoadFailure(state, { data.openDay(day) }, callbacks)
                is Load.Loaded -> {
                    SummaryCard(stringResource(R.string.trips_day_summary), TripsFormat.summary(state.value.summary))
                    if (state.value.trips.isEmpty()) {
                        EmptyState(stringResource(R.string.trips_day_empty))
                    } else {
                        ChartFormat.distancePerTrip(state.value)?.let { BarChart(it) }
                            ?: StatusText(stringResource(R.string.chart_empty))
                    }
                    state.value.trips.forEach { InfoBlockCard(TripsFormat.trip(it)) }
                }
            }
        }
    }
}

/** «Viajes | Estadísticas», arriba de las dos secciones de la pestaña «Viajes» (#21). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripsStatsSwitch(selected: HomeSection, onOpenSection: (HomeSection) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = selected == HomeSection.TRIPS,
            onClick = { onOpenSection(HomeSection.TRIPS) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            modifier = Modifier.heightIn(min = 48.dp),
            label = { Text(stringResource(R.string.home_trips), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
        SegmentedButton(
            selected = selected == HomeSection.STATS,
            onClick = { onOpenSection(HomeSection.STATS) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            modifier = Modifier.heightIn(min = 48.dp),
            icon = { Icon(painterResource(R.drawable.ic_chart), contentDescription = null, modifier = Modifier.size(18.dp)) },
            label = { Text(stringResource(R.string.home_stats), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
    }
}

/** El botón de comparar con su coste y, tras tocarlo, la comparación (#37). Al abrir la pantalla no se pide nada. */
@Composable
private fun Comparison(
    data: VehicleDataViewModel,
    month: Load.Loaded<MonthTrips>,
    callbacks: DataCallbacks,
    enabled: Boolean,
) {
    val previous by data.previousMonth.collectAsStateWithLifecycle()
    val alreadyRead by data.previousMonthRead.collectAsStateWithLifecycle()
    val none = TripsSummaryFormat.noPrevious(month.value.month.minusMonths(1))
    when (val state = previous) {
        Load.Idle -> {
            OutlinedWideButton(R.string.trips_compare, enabled = enabled, onClick = data::compareWithPreviousMonth)
            SecondaryText(stringResource(if (alreadyRead) R.string.trips_compare_free else R.string.home_read_cost))
        }
        Load.Loading -> LoadingRow(stringResource(R.string.trips_compare_loading))
        Load.NoData -> EmptyState(none)
        is Load.Failed -> LoadFailure(state, data::compareWithPreviousMonth, callbacks)
        is Load.Loaded -> {
            val comparison =
                TripsSummaryFormat.compare(month.value, month.fetchedAtMillis, state.value, state.fetchedAtMillis)
            if (comparison == null) EmptyState(none) else MonthComparisonCard(comparison)
        }
    }
}

/** Los totales de un mes o un día en una tarjeta; sin totales, nada. */
@Composable
private fun SummaryCard(title: String, rows: List<InfoRow>) {
    if (rows.isNotEmpty()) InfoBlockCard(InfoBlock(title, rows))
}

@Composable
private fun OutlinedTextButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp),
    ) { Text(text) }
}

private const val MAX_DAY_TEXT = 16
private val MONTH_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", SPANISH)
