package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import io.github.techtsantana.kiaconnect.ui.theme.AppLayout
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard
import io.github.techtsantana.kiaconnect.ui.theme.LocalLayoutSpec
import io.github.techtsantana.kiaconnect.ui.theme.statusColor
import io.github.techtsantana.kiaconnect.ui.vehicles.engineLabel
import java.time.ZoneId

/**
 * Inicio (`HomeSection.OVERVIEW`, #21; rediseño de #27): el panel del coche. Llegar aquí no pide nada a Kia: con el
 * estado sin leer en la visita, todo sale «sin lectura» y «Leer estado» hace la misma petición que abrir «Estado»
 * (QT21-1). Solo usa el estado del coche, nunca la ubicación, los viajes ni el JSON de Kia
 * (UiRulesTest.overviewShowsOnlyStatus): admite capturas. Es la única pantalla con animaciones (#27), y respetan
 * «Quitar animaciones». De lo guardado en el móvil (#38) solo dice que lo hay y de hace cuánto: anillos, cifras, tarjetas y
 * coche siguen sin lectura hasta leer el estado. La escala sale de `LocalLayoutSpec` (ancho disponible), no de la configuración de la pantalla.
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
        // Encabezado (#29): nombre y tipo de motor de la ficha mínima (sin VIN).
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_car),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Column {
                ScreenTitle(vehicle.nickname ?: vehicle.vehicleName ?: stringResource(R.string.vehicles_no_name))
                Text(
                    stringResource(engineLabel(vehicle.engineType)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        BudgetLine(data)

        when (current) {
            Load.Idle -> {
                Text(stringResource(R.string.home_not_read))
                IconWideButton(R.string.home_read_status, R.drawable.ic_refresh, onClick = data::refreshStatus)
                Text(
                    stringResource(R.string.home_read_cost),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Load.Loading -> LoadingRow(stringResource(R.string.status_loading))
            Load.NoData -> EmptyState(stringResource(R.string.status_no_data))
            is Load.Failed -> LoadFailure(current, data::refreshStatus, callbacks)
            is Load.Loaded -> {
                val freshness = DashboardFormat.freshness(current.value.status.updatedAt, System.currentTimeMillis(), zone)
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
                        Text(
                            stringResource(R.string.home_freshness_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(freshness.age, style = MaterialTheme.typography.titleMedium)
                        freshness.at?.let {
                            Text(
                                stringResource(R.string.home_freshness_at, it),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    OutlinedIconWideButton(
                        R.string.home_refresh,
                        R.drawable.ic_refresh,
                        enabled = force != ForceState.Running,
                        onClick = data::refreshStatus,
                    )
                }
            }
        }

        SavedCards(data, statusLoaded = loaded != null, onOpen = { onOpenSection(HomeSection.HISTORY) })

        // Aviso de combustible bajo (#29): resume lo que ya dicen el anillo y la autonomía; no añade datos.
        DashboardFormat.fuelAlert(loaded)?.let { alert ->
            GlassCard(modifier = Modifier.fillMaxWidth(), accent = statusColor(alert.level)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fuel),
                        contentDescription = null,
                        tint = statusColor(alert.level),
                        modifier = Modifier.size(24.dp),
                    )
                    BlockTitle(alert.title)
                }
                LevelBadge(alert.level)
                Text(alert.text, style = MaterialTheme.typography.bodyMedium)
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

        // «Autonomía | Odómetro» (#29, Q5): la autonomía sale del anillo como cifra propia.
        FigureCard(DashboardFormat.figures(loaded))

        DashboardFormat.carNotice(current)?.let { EmptyState(it) }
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
