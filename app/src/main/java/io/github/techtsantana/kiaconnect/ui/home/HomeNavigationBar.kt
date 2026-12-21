package io.github.techtsantana.kiaconnect.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.HomeTab
import io.github.techtsantana.kiaconnect.ui.theme.LocalPalette

/**
 * Barra inferior de `Home` (#21): cuatro pestañas sobre `HomeSection`, sin rutas nuevas. Tocar la pestaña ya elegida
 * estando en una sub-sección («Estado», «Estadísticas», «Datos en crudo») lleva a su raíz. Solo llama [onSelect]: la
 * sección (y con ella la ventana segura) la cambia `AppViewModel.openSection`.
 */
@Composable
internal fun HomeNavigationBar(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    // Translúcida sobre el degradado (#27), con su color de contenido explícito (#29).
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = LocalPalette.current.barAlpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        for (tab in HomeTab.entries) {
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = { Icon(painterResource(tabIcon(tab)), contentDescription = null) },
                label = { Text(stringResource(tabLabel(tab)), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                alwaysShowLabel = true,
            )
        }
    }
}

@DrawableRes
private fun tabIcon(tab: HomeTab): Int = when (tab) {
    HomeTab.HOME -> R.drawable.ic_nav_home
    HomeTab.LOCATION -> R.drawable.ic_nav_location
    HomeTab.TRIPS -> R.drawable.ic_nav_trips
    HomeTab.SETTINGS -> R.drawable.ic_nav_settings
}

@StringRes
private fun tabLabel(tab: HomeTab): Int = when (tab) {
    HomeTab.HOME -> R.string.nav_home
    HomeTab.LOCATION -> R.string.nav_location
    HomeTab.TRIPS -> R.string.nav_trips
    HomeTab.SETTINGS -> R.string.nav_settings
}
