package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.ui.HomeSection
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import java.time.ZoneId

/**
 * Inicio (`HomeSection.OVERVIEW`, #21): el panel del coche. Llegar aquí no pide nada a Kia: con el estado sin leer en la
 * visita, todo sale «sin lectura» y «Leer estado» hace la misma petición que abrir «Estado» (QT21-1). Solo usa el estado
 * del coche, nunca la ubicación, los viajes ni el JSON de Kia (UiRulesTest.overviewShowsOnlyStatus): admite capturas.
 */
@Composable
internal fun DashboardScreen(
    vehicle: Vehicle,
    data: VehicleDataViewModel,
    onOpenSection: (HomeSection) -> Unit,
    callbacks: DataCallbacks,
    modifier: Modifier = Modifier,
) {
    val status by data.status.collectAsStateWithLifecycle()
    val force by data.force.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val widthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    val fontScale = LocalDensity.current.fontScale
    val current = status
    val loaded = (current as? Load.Loaded<StatusView>)?.value?.status

    ScreenColumn(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_car),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            ScreenTitle(vehicle.nickname ?: vehicle.vehicleName ?: stringResource(R.string.vehicles_no_name))
        }
        BudgetLine(data)

        when (current) {
            Load.Idle -> {
                Text(stringResource(R.string.home_not_read))
                IconWideButton(R.string.home_read_status, R.drawable.ic_refresh, onClick = data::refreshStatus)
                Text(stringResource(R.string.home_read_cost), style = MaterialTheme.typography.bodySmall)
            }
            Load.Loading -> LoadingRow(stringResource(R.string.status_loading))
            Load.NoData -> StatusText(stringResource(R.string.status_no_data))
            is Load.Failed -> LoadFailure(current, data::refreshStatus, callbacks)
            is Load.Loaded -> {
                val now = System.currentTimeMillis()
                Text(stringResource(R.string.status_data_time, StatusFormat.dataTime(current.value.status.updatedAt, now, zone)))
                OutlinedIconWideButton(
                    R.string.home_refresh,
                    R.drawable.ic_refresh,
                    enabled = force != ForceState.Running,
                    onClick = data::refreshStatus,
                )
            }
        }

        val perRow = DashboardFormat.headlinesPerRow(widthDp, fontScale)
        for (row in DashboardFormat.headlines(loaded).chunked(perRow)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { HeadlineView(it, Modifier.weight(1f)) }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        CarDiagramView(CarDiagram.states(loaded))

        val columns = DashboardFormat.cardColumns(widthDp, fontScale)
        for (row in DashboardFormat.cards(loaded, vehicle.engineType).chunked(columns)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { card ->
                    DashboardCardView(card, onClick = { onOpenSection(HomeSection.STATUS) }, modifier = Modifier.weight(1f))
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        OutlinedWideButton(R.string.home_all_data) { onOpenSection(HomeSection.STATUS) }
    }
}
