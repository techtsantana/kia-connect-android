package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard

// Tarjetas de «Viajes» y «Estadísticas» (#37). No van en Cards.kt: ese fichero es de Inicio, que admite capturas.

/**
 * Un mes frente al anterior. Cada fila se lee entera con TalkBack. Sin verde ni rojo: conducir más no es bueno ni malo.
 */
@Composable
internal fun MonthComparisonCard(comparison: MonthComparison) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        BlockTitle(comparison.title)
        comparison.rows.forEach { row ->
            Column(
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(row.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${comparison.currentLabel}: ${row.current}")
                Text("${comparison.previousLabel}: ${row.previous}")
                Text(row.change, style = MaterialTheme.typography.titleMedium)
            }
        }
        SecondaryText(comparison.note)
    }
}

/** El reparto del consumo: el texto lo dice todo y la barra solo lo acompaña (TalkBack no la lee). */
@Composable
internal fun ConsumptionShareCard(share: ConsumptionShare) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        BlockTitle(stringResource(R.string.stats_share_title))
        share.message?.let { Text(it) }
        if (share.parts.isNotEmpty()) SecondaryText(stringResource(R.string.stats_share_scope))
        share.parts.forEach { part ->
            Text(if (part.percent == null) "${part.label}: ${part.value}" else "${part.label}: ${part.percent} · ${part.value}")
            val fraction = part.fraction
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                )
            }
        }
        if (share.hasZeroPart) SecondaryText(stringResource(R.string.stats_share_zero))
        share.regenerated?.let { SecondaryText(it) }
        share.mismatch?.let { SecondaryText(it) }
    }
}
