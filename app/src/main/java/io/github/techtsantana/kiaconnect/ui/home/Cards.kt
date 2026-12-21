package io.github.techtsantana.kiaconnect.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import io.github.techtsantana.kiaconnect.ui.theme.statusColor

// Piezas comunes de las tarjetas (#21). Cada nivel va siempre con su icono y su texto, nunca solo con color; los
// iconos que acompañan a un texto que ya lo dice no llevan descripción propia.

/** Icono y texto del nivel, en su color. */
@Composable
internal fun LevelBadge(level: StatusLevel) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            painter = painterResource(levelIcon(level)),
            contentDescription = null,
            tint = statusColor(level),
            modifier = Modifier.size(18.dp),
        )
        Text(level.label, color = statusColor(level), style = MaterialTheme.typography.labelLarge)
    }
}

/** Una tarjeta de Inicio: icono del bloque, título, nivel y resumen. Tocarla abre el detalle («Estado»). */
@Composable
internal fun DashboardCardView(card: DashboardCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val clickLabel = stringResource(R.string.card_open_detail)
    val shape = CardDefaults.shape
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = shape,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    painter = painterResource(cardIcon(card)),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    card.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
            }
            LevelBadge(card.level)
            Text(card.summary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Una cifra grande: icono, etiqueta, valor y, en combustible, una barra con el valor al lado (no es la única señal). */
@Composable
internal fun HeadlineView(headline: Headline, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    painter = painterResource(headlineIcon(headline)),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(headline.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(headline.value, style = MaterialTheme.typography.displaySmall)
            val fraction = headline.fraction
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    color = statusColor(headline.level),
                    trackColor = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (headline.level == StatusLevel.WARNING || headline.level == StatusLevel.PROBLEM) LevelBadge(headline.level)
        }
    }
}

/** Un bloque de «Estado» (o de viajes) en una tarjeta: icono del tipo, título y filas; los avisos, con icono. */
@Composable
internal fun InfoBlockCard(block: InfoBlock, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val kind = block.kind
                if (kind != null) {
                    Icon(
                        painter = painterResource(kindIcon(kind)),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                BlockTitle(block.title)
            }
            block.rows.forEach { row ->
                if (row.warning) {
                    val color = statusColor(StatusLevel.WARNING)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_warning),
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(18.dp),
                        )
                        Text("${row.label}: ${row.value}", color = color)
                    }
                } else {
                    Text("${row.label}: ${row.value}", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** Botón ancho con icono (el icono no lleva descripción: el texto ya lo dice). */
@Composable
internal fun IconWideButton(@StringRes label: Int, @DrawableRes icon: Int, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(label))
    }
}

/** Como [IconWideButton], con borde. */
@Composable
internal fun OutlinedIconWideButton(@StringRes label: Int, @DrawableRes icon: Int, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(label))
    }
}

@DrawableRes
private fun levelIcon(level: StatusLevel): Int = when (level) {
    StatusLevel.OK -> R.drawable.ic_level_ok
    StatusLevel.WARNING -> R.drawable.ic_warning
    StatusLevel.PROBLEM -> R.drawable.ic_level_problem
    StatusLevel.INFO -> R.drawable.ic_level_info
    StatusLevel.UNKNOWN -> R.drawable.ic_level_unknown
}

@DrawableRes
private fun kindIcon(kind: BlockKind): Int = when (kind) {
    BlockKind.ENERGY -> R.drawable.ic_fuel
    BlockKind.LOCKS -> R.drawable.ic_lock
    BlockKind.LIGHTS -> R.drawable.ic_lights
    BlockKind.TIRES -> R.drawable.ic_tire
    BlockKind.BATTERY_12V -> R.drawable.ic_battery
    BlockKind.CLIMATE -> R.drawable.ic_climate
    BlockKind.WARNINGS -> R.drawable.ic_warning
    BlockKind.UNAVAILABLE -> R.drawable.ic_level_info
}

/** Cierres con aviso o problema: el candado abierto. */
@DrawableRes
private fun cardIcon(card: DashboardCard): Int =
    if (card.kind == BlockKind.LOCKS && (card.level == StatusLevel.WARNING || card.level == StatusLevel.PROBLEM)) {
        R.drawable.ic_lock_open
    } else {
        kindIcon(card.kind)
    }

@DrawableRes
private fun headlineIcon(headline: Headline): Int = when (headline.label) {
    DashboardFormat.LABEL_FUEL -> R.drawable.ic_fuel
    DashboardFormat.LABEL_RANGE -> R.drawable.ic_range
    else -> R.drawable.ic_odometer
}
