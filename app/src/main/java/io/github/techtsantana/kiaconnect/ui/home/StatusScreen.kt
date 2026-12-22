package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import java.time.ZoneId

/**
 * «Estado» (#9): hora del dato, fuente, «Leído por la app», los siete bloques (más «Marcha y alimentación», #36, y
 * «No disponible en este coche», #20, si tienen filas), en tarjetas (#21), «Actualizar» y «Forzar lectura» (solo con el estado ya leído en la visita
 * y si el coche es CCS2). Admite capturas: no lleva la posición (QT9-1 = a).
 */
@Composable
internal fun StatusScreen(
    data: VehicleDataViewModel,
    callbacks: DataCallbacks,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status by data.status.collectAsStateWithLifecycle()
    val force by data.force.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val support = data.vehicle.ccs2ProtocolSupport
    val forceSupported = support != null && support != 0

    ScreenColumn(modifier) {
        BackTo(R.string.home_back_overview, onBack)
        ScreenTitle(stringResource(R.string.status_title))
        when (val current = status) {
            Load.Idle, Load.Loading -> LoadingRow(stringResource(R.string.status_loading))
            Load.NoData -> StatusText(stringResource(R.string.status_no_data))
            is Load.Failed -> LoadFailure(current, data::refreshStatus, callbacks)
            is Load.Loaded -> {
                val view = current.value
                val now = System.currentTimeMillis()
                Text(stringResource(R.string.status_data_time, StatusFormat.dataTime(view.status.updatedAt, now, zone)))
                Text(stringResource(R.string.home_fetched, clockTime(current.fetchedAtMillis, zone)))
                Text(StatusFormat.source(view.source))
                BudgetLine(data)
                WideButton(R.string.home_refresh, enabled = force != ForceState.Running, onClick = data::refreshStatus)
                if (forceSupported) {
                    OutlinedWideButton(
                        R.string.status_force,
                        enabled = force == ForceState.Idle || force is ForceState.Failed,
                        onClick = data::requestForceRefresh,
                    )
                } else {
                    Text(stringResource(R.string.status_force_unsupported))
                }
                StatusFormat.blocks(view.status, data.vehicle.engineType).forEach { InfoBlockCard(it) }
            }
        }
    }

    ForceRefreshDialog(state = force, onConfirm = data::confirmForceRefresh, onDismiss = data::dismissForce)
}
