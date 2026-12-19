package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * «Viajes» (#9): el mes con «‹» y «›» (sin pasar del mes en curso), su resumen, la lista de días y, al tocar uno, sus
 * viajes. Cada mes y cada día se piden una vez por visita. Sin capturas (QT9-1 = a).
 */
@Composable
internal fun TripsScreen(
    data: VehicleDataViewModel,
    callbacks: DataCallbacks,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val month by data.month.collectAsStateWithLifecycle()
    val monthTrips by data.monthTrips.collectAsStateWithLifecycle()
    val selectedDay by data.selectedDay.collectAsStateWithLifecycle()
    val dayTrips by data.dayTrips.collectAsStateWithLifecycle()
    val loading = monthTrips == Load.Loading || dayTrips == Load.Loading
    val current = YearMonth.now(ZoneId.of("Europe/Madrid"))
    val previousLabel = stringResource(R.string.trips_prev)
    val nextLabel = stringResource(R.string.trips_next)

    ScreenColumn(modifier) {
        BackToOverview(onBack)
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
            Load.NoData -> StatusText(stringResource(R.string.trips_no_data))
            is Load.Failed -> LoadFailure(state, data::refreshMonth, callbacks)
            is Load.Loaded -> {
                val trips = state.value
                TripsFormat.summary(trips.summary).forEach { Text("${it.label}: ${it.value}") }
                if (trips.days.isEmpty()) {
                    StatusText(stringResource(R.string.trips_none))
                } else {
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
                Text(stringResource(R.string.home_fetched, clockTime(state.fetchedAtMillis, ZoneId.systemDefault())))
                OutlinedWideButton(R.string.home_refresh, enabled = !loading, onClick = data::refreshMonth)
            }
        }

        val day = selectedDay
        if (day != null) {
            BlockTitle(stringResource(R.string.trips_day_title, TripsFormat.dayLabel(day)))
            when (val state = dayTrips) {
                Load.Idle, Load.Loading -> LoadingRow(stringResource(R.string.trips_loading))
                Load.NoData -> StatusText(stringResource(R.string.trips_no_data))
                is Load.Failed -> LoadFailure(state, { data.openDay(day) }, callbacks)
                is Load.Loaded -> {
                    TripsFormat.summary(state.value.summary).forEach { Text("${it.label}: ${it.value}") }
                    if (state.value.trips.isEmpty()) StatusText(stringResource(R.string.trips_day_empty))
                    state.value.trips.forEach { InfoBlockView(TripsFormat.trip(it)) }
                }
            }
        }
    }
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
