package io.github.techtsantana.kiaconnect.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.ScreenTitle
import io.github.techtsantana.kiaconnect.ui.theme.GlassCard
import io.github.techtsantana.kiaconnect.ui.theme.LocalLayoutSpec

/**
 * «Acerca de y licencias» (#10): versión, aviso de no afiliación y los textos de licencia de [LicenseCatalog], uno abierto
 * a la vez. Lee cada texto de `assets/` solo al abrirlo; no pide nada a Kia ni muestra datos del coche (admite capturas).
 * Los textos llevan direcciones web: se pintan sin selección ni enlaces (UiRulesTest.noBrowser).
 */
@Composable
internal fun LicensesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    var opened by remember { mutableStateOf<LicenseEntry?>(null) }
    val paragraphs = remember(context, opened) {
        opened?.let { entry ->
            val text = context.assets.open(LicenseCatalog.path(entry)).use { it.readBytes().toString(Charsets.UTF_8) }
            LicenseCatalog.paragraphs(text)
        }.orEmpty()
    }
    val spec = LocalLayoutSpec.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spec.screenPaddingDp.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { BackTo(R.string.home_back_settings, onBack) }
        item { ScreenTitle(stringResource(R.string.licenses_title)) }
        item { Text(stringResource(R.string.licenses_version, version)) }
        item { Text(stringResource(R.string.licenses_disclaimer)) }
        for (entry in LicenseCatalog.entries) {
            val isOpen = entry == opened
            item(key = entry.component) {
                LicenseRow(entry, isOpen) { opened = if (isOpen) null else entry }
            }
            if (isOpen) {
                items(count = paragraphs.size, key = { "${entry.component}-$it" }) { index ->
                    Text(text = paragraphs[index], style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Componente, licencia y el botón que abre o cierra su texto. TalkBack lee también de qué componente es el botón. */
@Composable
private fun LicenseRow(entry: LicenseEntry, isOpen: Boolean, onToggle: () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        BlockTitle(entry.component)
        SecondaryText(entry.license)
        val label = stringResource(if (isOpen) R.string.licenses_hide else R.string.licenses_show)
        val description = "$label: ${entry.component}"
        TextButton(
            onClick = onToggle,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description },
        ) {
            Text(label)
        }
    }
}
