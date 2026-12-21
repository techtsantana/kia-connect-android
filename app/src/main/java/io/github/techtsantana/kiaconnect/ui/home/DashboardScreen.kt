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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.ui.HomeSection
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import io.github.techtsantana.kiaconnect.ui.theme.AppLayout
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard
import io.github.techtsantana.kiaconnect.ui.theme.LocalLayoutSpec
import java.time.ZoneId

/**
 * Inicio (`HomeSection.OVERVIEW`, #21; rediseño de #27): el panel del coche. Llegar aquí no pide nada a Kia: con el
 * estado sin leer en la visita, todo sale «sin lectura» y «Leer estado» hace la misma petición que abrir «Estado»
 * (QT21-1). Solo usa el estado del coche, nunca la ubicación, los viajes ni el JSON de Kia
 * (UiRulesTest.overviewShowsOnlyStatus): admite capturas. Es la única pantalla con animaciones (#27), y respetan
 * «Quitar animaciones». La escala sale de `LocalLayoutSpec` (ancho disponible), no de la configuración de la pantalla.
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
    val spec = LocalLayoutSpec.current
    val motion = rememberMotionEnabled()
    val current = status
    val loaded = (current as? Load.Loaded<StatusView>)?.value?.status

    ScreenColumn(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_car),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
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

        val gauges = DashboardFormat.gauges(loaded)
        val perRow = AppLayout.gaugesPerRow(spec, gauges.size)
        val diameter = AppLayout.gaugeDiameterDp(spec, perRow).dp
        for (row in gauges.chunked(perRow)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp, Alignment.CenterHorizontally),
            ) {
                row.forEach { GaugeRing(it, diameter, animate = motion) }
            }
        }

        val odometer = DashboardFormat.odometer(loaded)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_odometer),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                Text(odometer.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(odometer.value, style = MaterialTheme.typography.titleLarge)
            }
        }

        CarView(CarDiagram.states(loaded), readingKey = (current as? Load.Loaded<StatusView>)?.fetchedAtMillis, animate = motion)

        val columns = AppLayout.cardColumns(spec)
        for (row in DashboardFormat.cards(loaded, vehicle.engineType).chunked(columns)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp),
            ) {
                row.forEach { card ->
                    DashboardCardView(card, onClick = { onOpenSection(HomeSection.STATUS) }, modifier = Modifier.weight(1f))
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        OutlinedWideButton(R.string.home_all_data) { onOpenSection(HomeSection.STATUS) }
    }
}
