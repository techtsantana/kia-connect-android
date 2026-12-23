package io.github.techtsantana.kiaconnect.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.ui.StatusText
import io.github.techtsantana.kiaconnect.ui.theme.AppLayout
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard
import io.github.techtsantana.kiaconnect.ui.theme.LevelBand
import io.github.techtsantana.kiaconnect.ui.theme.LocalLayoutSpec
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import io.github.techtsantana.kiaconnect.ui.theme.bandColor
import io.github.techtsantana.kiaconnect.ui.theme.statusColor

// Piezas comunes de las tarjetas (#21; de cristal desde #27). Cada nivel va siempre con su icono y su texto, nunca solo con color; los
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

/** Icono y texto de un escalón (#29), en su color: el color nunca va solo. */
@Composable
internal fun BandBadge(band: LevelBand, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            painter = painterResource(bandIcon(band)),
            contentDescription = null,
            tint = bandColor(band),
            modifier = Modifier.size(18.dp),
        )
        Text(text, color = bandColor(band), style = MaterialTheme.typography.labelLarge)
    }
}

/** Estado vacío en una tarjeta (#29): icono de información y el texto, que TalkBack anuncia al aparecer. */
@Composable
internal fun EmptyState(text: String) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_level_info),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            StatusText(text)
        }
    }
}

/**
 * Las cifras de Inicio (#29): autonomía y odómetro, en fila (o en columna si la escala da una sola columna de
 * tarjetas). Cada cifra se lee entera con TalkBack, con su escalón si lo tiene.
 */
@Composable
internal fun FigureCard(figures: List<Headline>, engine: EngineType) {
    val oneColumn = AppLayout.cardColumns(LocalLayoutSpec.current) == 1
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        if (oneColumn) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                figures.forEach { Figure(it, engine, Modifier.fillMaxWidth()) }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                figures.forEach { Figure(it, engine, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Figure(figure: Headline, engine: EngineType, modifier: Modifier) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                painter = painterResource(if (figure.label == DashboardFormat.LABEL_ODOMETER) R.drawable.ic_odometer else rangeIcon(engine)),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(figure.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(figure.value, style = MaterialTheme.typography.titleLarge)
        val band = figure.band
        val bandText = figure.bandText
        if (band != null && bandText != null) BandBadge(band, bandText)
    }
}

/**
 * Una tarjeta de Inicio: icono del bloque, título, nivel y resumen, con la franja del nivel. Tocarla abre «Estado».
 * Con escalón (#29, la 12 V sin avisos del coche), la franja y la insignia son las del escalón; con aviso o problema,
 * siempre las del nivel.
 */
@Composable
internal fun DashboardCardView(card: DashboardCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val warned = card.level == StatusLevel.WARNING || card.level == StatusLevel.PROBLEM
    val band = card.band?.takeIf { !warned && card.bandText != null }
    GlassCard(
        modifier = modifier,
        accent = if (band != null) bandColor(band) else statusColor(card.level),
        onClick = onClick,
        onClickLabel = stringResource(R.string.card_open_detail),
    ) {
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
        val bandText = card.bandText
        if (band != null && bandText != null) BandBadge(band, bandText) else LevelBadge(card.level)
        Text(card.summary, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Un bloque de «Estado» (o de viajes) en una tarjeta de cristal: icono del tipo, título y filas; los avisos, con icono. */
@Composable
internal fun InfoBlockCard(block: InfoBlock, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier.fillMaxWidth()) {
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
private fun bandIcon(band: LevelBand): Int = when (band) {
    LevelBand.HIGH -> R.drawable.ic_level_ok
    LevelBand.MEDIUM -> R.drawable.ic_level_info
    LevelBand.LOW -> R.drawable.ic_warning
    LevelBand.CRITICAL -> R.drawable.ic_level_problem
}

/** El icono de la autonomía y de su aviso (#43): la batería en un eléctrico; el surtidor en el resto. */
@DrawableRes
internal fun rangeIcon(engine: EngineType): Int = if (engine == EngineType.EV) R.drawable.ic_battery else R.drawable.ic_fuel

@DrawableRes
private fun kindIcon(kind: BlockKind): Int = when (kind) {
    BlockKind.ENERGY -> R.drawable.ic_fuel
    BlockKind.RANGE -> R.drawable.ic_odometer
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
