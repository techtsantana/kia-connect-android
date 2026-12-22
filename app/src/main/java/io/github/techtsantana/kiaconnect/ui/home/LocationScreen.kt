package io.github.techtsantana.kiaconnect.ui.home

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.ScreenColumn
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.StatusText
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard
import java.time.ZoneId

/**
 * «Ubicación» (#9): coordenadas con 6 decimales, la hora de aparcamiento y «Abrir en mapas» (`geo:`, sin
 * geocodificación propia), con el aviso de a dónde va la posición. Sin capturas (QT9-1 = a). Único llamador de
 * `openInMaps` (UiRulesTest.mapsLauncherOnlyGeo). Es la raíz de su pestaña (#21): sin botón de volver. Los datos van
 * en una tarjeta (#21); sin mapa embebido.
 */
@Composable
internal fun LocationScreen(
    data: VehicleDataViewModel,
    callbacks: DataCallbacks,
    modifier: Modifier = Modifier,
) {
    val location by data.location.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val zone = remember { ZoneId.systemDefault() }
    var noMaps by remember { mutableStateOf(false) }

    ScreenColumn(modifier) {
        ScreenTitle(stringResource(R.string.location_title))
        when (val current = location) {
            Load.Idle, Load.Loading -> LoadingRow(stringResource(R.string.location_loading))
            Load.NoData -> EmptyState(stringResource(R.string.location_none))
            is Load.Failed -> LoadFailure(current, data::refreshLocation, callbacks)
            is Load.Loaded -> {
                val place = current.value
                val latitude = place.latitude
                val longitude = place.longitude
                val hasPosition = GeoUri.of(latitude, longitude) != null
                val time = place.time?.let { dateTime(it.toEpochMilli(), zone) } ?: StatusFormat.UNKNOWN_TIME
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    if (hasPosition && latitude != null && longitude != null) {
                        Text(stringResource(R.string.location_latitude, degrees(latitude)), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.location_longitude, degrees(longitude)), style = MaterialTheme.typography.bodyLarge)
                    } else {
                        StatusText(stringResource(R.string.location_none))
                    }
                    Text(stringResource(R.string.location_time, time), style = MaterialTheme.typography.bodyMedium)
                    SecondaryText(stringResource(R.string.home_fetched, clockTime(current.fetchedAtMillis, zone)))
                }
                if (hasPosition && activity != null) {
                    IconWideButton(R.string.location_open, R.drawable.ic_map) {
                        noMaps = !openInMaps(activity, latitude, longitude)
                    }
                    SecondaryText(stringResource(R.string.location_warning))
                }
                if (noMaps) StatusText(stringResource(R.string.location_no_maps), isError = true)
                OutlinedWideButton(R.string.home_refresh, onClick = data::refreshLocation)
            }
        }
    }
}

/** Seis decimales con el separador de `es-ES`. */
private fun degrees(value: Double): String = String.format(SPANISH, "%.6f", value)
