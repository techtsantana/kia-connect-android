package io.github.techtsantana.kiaconnect.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.home.HomeNavigationBar
import io.github.techtsantana.kiaconnect.ui.home.VehicleDataViewModel
import io.github.techtsantana.kiaconnect.ui.home.VehicleHomeScreen
import io.github.techtsantana.kiaconnect.ui.login.LoginScreen
import io.github.techtsantana.kiaconnect.ui.login.LoginViewModel
import io.github.techtsantana.kiaconnect.ui.profile.ProfileImportScreen
import io.github.techtsantana.kiaconnect.ui.profile.ProfileImportViewModel
import io.github.techtsantana.kiaconnect.ui.vehicles.VehicleSelectionScreen
import io.github.techtsantana.kiaconnect.ui.theme.AppLayout
import io.github.techtsantana.kiaconnect.ui.theme.LocalLayoutSpec
import io.github.techtsantana.kiaconnect.ui.theme.appBackground
import io.github.techtsantana.kiaconnect.ui.vehicles.VehiclesViewModel

/**
 * Raíz de la UI (#8). `AppViewModel` vive en el store de la Activity (la única creación sin dueño explícito); cada
 * ViewModel de pantalla se crea en el dueño de la visita a su ruta (`Screen.owner`, S1), que se vacía al salir de ella.
 * La ventana sin capturas se decide en `AppViewModel` (por ruta y, en `Home`, por sección) y se aplica aquí, en un solo
 * efecto (S6). Cambiar de sección de `Home` no cambia de ruta: el `VehicleDataViewModel` de la visita se conserva (#9).
 * El cambio de sección no se anima (S1 de #21): la marca se aplica en la misma composición que pinta la sección nueva.
 */
@Composable
fun KiaConnectRoot(gateway: AppGateway) {
    val app: AppViewModel = viewModel(factory = viewModelFactory { initializer { AppViewModel(gateway) } })
    val screen by app.screen.collectAsStateWithLifecycle()
    val busy by app.busy.collectAsStateWithLifecycle()
    val notice by app.notice.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val noticeMessage = notice?.let { stringResource(noticeText(it)) }

    SecureWindowEffect(enabled = screen.secureWindow)

    val route = screen.route
    val backHandled = (route is AppRoute.ImportProfile && route.reason == ImportReason.UPDATE) ||
        (route is AppRoute.Home && screen.section != HomeSection.OVERVIEW)
    BackHandler(enabled = backHandled) { app.back() }

    LaunchedEffect(noticeMessage) {
        val message = noticeMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        app.dismissNotice()
    }

    // La barra inferior solo en `Home` (#21): la snackbar queda encima y el Scaffold reparte los márgenes del sistema.
    // Desde #27: fondo en degradado y escala por el ancho disponible (LocalLayoutSpec). SecureWindowEffect queda arriba,
    // fuera de esta envoltura (S2 de #27).
    AppFrame {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            // #29: con el fondo transparente, `contentColorFor` no encuentra pareja; el color de contenido va explícito.
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (route is AppRoute.Home) HomeNavigationBar(HomeTab.of(screen.section)) { app.openSection(it.root) }
            },
        ) { padding ->
            val content = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
            // Una composición nueva por visita: los campos y diálogos de una visita no pasan a la siguiente.
            key(screen.owner.generation) {
                when (route) {
                    AppRoute.Loading -> Box(modifier = content.fillMaxSize(), contentAlignment = Alignment.Center) {
                        BusyIndicator()
                    }
                    AppRoute.Unreadable -> UnreadableScreen(
                        busy = busy,
                        onRetry = app::refresh,
                        onLogout = app::logout,
                        modifier = content,
                    )
                    is AppRoute.ImportProfile -> {
                        val vm: ProfileImportViewModel = viewModel(viewModelStoreOwner = screen.owner, factory = viewModelFactory { initializer { ProfileImportViewModel(gateway) } })
                        ProfileImportScreen(
                            viewModel = vm,
                            reason = route.reason,
                            onImported = app::onProfileImported,
                            onBack = { app.back() },
                            modifier = content,
                        )
                    }
                    is AppRoute.Login -> {
                        val vm: LoginViewModel = viewModel(viewModelStoreOwner = screen.owner, factory = viewModelFactory { initializer { LoginViewModel(gateway) } })
                        LoginScreen(
                            viewModel = vm,
                            reason = route.reason,
                            onLoggedIn = app::onLoggedIn,
                            onImportProfile = app::openProfileImport,
                            onLogout = app::logout,
                            modifier = content,
                        )
                    }
                    AppRoute.SelectVehicle -> {
                        val vm: VehiclesViewModel = viewModel(viewModelStoreOwner = screen.owner, factory = viewModelFactory { initializer { VehiclesViewModel(gateway) } })
                        VehicleSelectionScreen(
                            viewModel = vm,
                            onChosen = app::onVehicleChosen,
                            onLogin = { app.onNeedsLogin(LoginReason.NEEDS_PASSWORD) },
                            onImportProfile = app::openProfileImport,
                            onLogout = app::logout,
                            modifier = content,
                        )
                    }
                    is AppRoute.Home -> {
                        val vm: VehicleDataViewModel = viewModel(viewModelStoreOwner = screen.owner, factory = viewModelFactory { initializer { VehicleDataViewModel(gateway, route.vehicle) } })
                        LaunchedEffect(screen.section) { vm.onSectionOpened(screen.section) }
                        VehicleHomeScreen(
                            vehicle = route.vehicle,
                            section = screen.section,
                            data = vm,
                            busy = busy,
                            onOpenSection = app::openSection,
                            onChangeVehicle = app::changeVehicle,
                            onUpdateProfile = app::openProfileImport,
                            onForgetPassword = app::forgetPassword,
                            onLogin = { app.onNeedsLogin(LoginReason.NEEDS_PASSWORD) },
                            onLogout = app::logout,
                            modifier = content,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fondo en degradado y escala de la ventana (#27): [LocalLayoutSpec] sale del ancho disponible de verdad (no del de la
 * pantalla) y de la escala de letra. No toca la ventana segura: SecureWindowEffect se aplica antes, fuera de aquí (S2).
 */
@Composable
private fun AppFrame(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().appBackground()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val fontScale = LocalDensity.current.fontScale
            val widthDp = maxWidth.value
            val spec = remember(widthDp, fontScale) { AppLayout.spec(widthDp, fontScale) }
            CompositionLocalProvider(LocalLayoutSpec provides spec, content = content)
        }
    }
}

@StringRes
private fun noticeText(notice: AppNotice): Int = when (notice) {
    AppNotice.PASSWORD_FORGOTTEN -> R.string.notice_password_forgotten
    AppNotice.PASSWORD_FORGET_FAILED -> R.string.notice_password_forget_failed
    AppNotice.LOGOUT_FAILED -> R.string.notice_logout_failed
    AppNotice.SELECTION_NOT_SAVED -> R.string.notice_selection_not_saved
    AppNotice.SELECTION_NOT_FORGOTTEN -> R.string.notice_selection_not_forgotten
}
