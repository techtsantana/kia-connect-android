package io.github.techtsantana.kiaconnect.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.auth.ProfileStatus
import io.github.techtsantana.kiaconnect.core.auth.SessionState
import io.github.techtsantana.kiaconnect.core.read.SelectedVehicleCodec
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Pantallas de la app (#8). Ninguna lleva credenciales ni el texto del perfil. */
sealed interface AppRoute {
    data object Loading : AppRoute

    data object Unreadable : AppRoute

    data class ImportProfile(val reason: ImportReason) : AppRoute

    data class Login(val reason: LoginReason) : AppRoute

    data object SelectVehicle : AppRoute

    /** Siempre la versión mínima (SelectedVehicleCodec.minimal): sin VIN ni el JSON de la lista. */
    data class Home(val vehicle: Vehicle) : AppRoute
}

enum class ImportReason { FIRST_RUN, INVALID, UPDATE }

enum class LoginReason { SIGN_IN, NEEDS_PASSWORD }

/**
 * Secciones de la ruta `Home` (#9). No son parte de [AppRoute]: cambiar de sección no cambia de ruta, así que el dueño
 * de la visita (y su `VehicleDataViewModel`, con lo ya leído) se conserva.
 */
enum class HomeSection { OVERVIEW, STATUS, LOCATION, TRIPS, STATS, RAW, SETTINGS, LICENSES, UNUSED_FIELDS, HISTORY }

/**
 * Pestañas de la barra inferior de `Home` (#21). Cada una abre su sección raíz con `openSection`: la barra no cambia de
 * ruta ni decide la ventana segura.
 */
enum class HomeTab(val root: HomeSection) {
    HOME(HomeSection.OVERVIEW),
    LOCATION(HomeSection.LOCATION),
    TRIPS(HomeSection.TRIPS),
    SETTINGS(HomeSection.SETTINGS),
    ;

    companion object {
        /** OVERVIEW, STATUS, HISTORY → HOME; LOCATION → LOCATION; TRIPS, STATS → TRIPS; SETTINGS, RAW, LICENSES, UNUSED_FIELDS → SETTINGS. */
        fun of(section: HomeSection): HomeTab = when (section) {
            HomeSection.OVERVIEW, HomeSection.STATUS, HomeSection.HISTORY -> HOME
            HomeSection.LOCATION -> LOCATION
            HomeSection.TRIPS, HomeSection.STATS -> TRIPS
            HomeSection.SETTINGS, HomeSection.RAW, HomeSection.LICENSES, HomeSection.UNUSED_FIELDS -> SETTINGS
        }
    }
}

/**
 * Lo que pinta KiaConnectRoot: la ruta, el dueño de los ViewModel de esa visita, si la ventana va sin capturas y, en
 * `Home`, la sección.
 */
class Screen(
    val route: AppRoute,
    val owner: RouteStoreOwner,
    val secureWindow: Boolean,
    val section: HomeSection = HomeSection.OVERVIEW,
) {
    override fun toString(): String =
        "Screen(route=$route, generation=${owner.generation}, secureWindow=$secureWindow, section=$section)"
}

enum class AppNotice {
    PASSWORD_FORGOTTEN,
    PASSWORD_FORGET_FAILED,
    LOGOUT_FAILED,
    SELECTION_NOT_SAVED,
    SELECTION_NOT_FORGOTTEN,
}

/**
 * Elige la pantalla (#8). Vive en el store de la Activity: sobrevive al giro del móvil, y con él el dueño de la ruta
 * actual ([RouteScopes]). Resolver la ruta no hace peticiones: solo mira el almacén (`sessionState`, `profileStatus`,
 * `selectedVehicle`), nunca `vehicles()`.
 */
class AppViewModel(private val gateway: AppGateway) : ViewModel() {

    private val routeScopes = RouteScopes()
    private val _screen = MutableStateFlow(screenFor(AppRoute.Loading))
    private val _busy = MutableStateFlow(false)
    private val _notice = MutableStateFlow<AppNotice?>(null)
    private var refreshJob: Job? = null
    private var loggingOut = false

    val screen: StateFlow<Screen> = _screen.asStateFlow()
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    val notice: StateFlow<AppNotice?> = _notice.asStateFlow()

    init {
        refresh()
    }

    /** Resuelve la ruta sin peticiones. Una ruta igual a la actual conserva el dueño (no se repite nada). */
    fun refresh() {
        if (loggingOut) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _busy.value = true
            val route = resolve()
            if (!loggingOut) go(route)
            _busy.value = false
        }
    }

    /** «Actualizar perfil de firma» (o el perfil que un error pide importar de nuevo). */
    fun openProfileImport() {
        go(AppRoute.ImportProfile(ImportReason.UPDATE))
    }

    fun onProfileImported() {
        refresh()
    }

    fun onLoggedIn() {
        refresh()
    }

    fun onNeedsLogin(reason: LoginReason) {
        go(AppRoute.Login(reason))
    }

    /** La ruta solo guarda la versión mínima: el VIN y el JSON de la lista no llegan aquí (S1). */
    fun onVehicleChosen(vehicle: Vehicle, saved: Boolean = true) {
        if (!saved) _notice.value = AppNotice.SELECTION_NOT_SAVED
        go(AppRoute.Home(SelectedVehicleCodec.minimal(vehicle)))
    }

    /**
     * «Cambiar de vehículo»: olvida la selección guardada y vuelve a la lista (que se pedirá de nuevo). Si no se puede
     * olvidar, navega igual y avisa (M1 de #8).
     */
    fun changeVehicle() {
        viewModelScope.launch {
            if (!gateway.forgetSelectedVehicle()) _notice.value = AppNotice.SELECTION_NOT_FORGOTTEN
            go(AppRoute.SelectVehicle)
        }
    }

    /** Abre una sección de `Home` (#9): mismo dueño, `secureWindow` recalculado. Con otra ruta, nada. */
    fun openSection(section: HomeSection) {
        val current = _screen.value
        if (current.route !is AppRoute.Home || current.section == section) return
        _screen.value = Screen(current.route, current.owner, isSecure(current.route, section), section)
    }

    fun forgetPassword() {
        viewModelScope.launch {
            _notice.value = if (gateway.forgetPassword()) AppNotice.PASSWORD_FORGOTTEN else AppNotice.PASSWORD_FORGET_FAILED
        }
    }

    fun dismissNotice() {
        _notice.value = null
    }

    /**
     * «Cerrar sesión»: pasa primero por Loading, que vacía el store de la pantalla en la que se pulsó (S1); después
     * cierra el lector y la sesión. Si el cierre falla, avisa y queda en Unreadable.
     */
    fun logout() {
        if (loggingOut) return
        loggingOut = true
        refreshJob?.cancel()
        go(AppRoute.Loading)
        viewModelScope.launch {
            _busy.value = true
            val ok = gateway.logout()
            loggingOut = false
            if (ok) {
                go(resolve())
            } else {
                _notice.value = AppNotice.LOGOUT_FAILED
                go(AppRoute.Unreadable)
            }
            _busy.value = false
        }
    }

    /**
     * Atrás: en `Home`, a la sección padre (#21): desde las sub-secciones de «Ajustes» ([SETTINGS_CHILDREN]), a «Ajustes»;
     * desde cualquier otra sección, a Inicio. Desde «Actualizar perfil», a la ruta que toque; en el resto, false (sale la
     * Activity).
     */
    fun back(): Boolean {
        val route = _screen.value.route
        val section = _screen.value.section
        if (route is AppRoute.Home && section in SETTINGS_CHILDREN) {
            openSection(HomeSection.SETTINGS)
            return true
        }
        if (route is AppRoute.Home && section != HomeSection.OVERVIEW) {
            openSection(HomeSection.OVERVIEW)
            return true
        }
        if (route is AppRoute.ImportProfile && route.reason == ImportReason.UPDATE) {
            refresh()
            return true
        }
        return false
    }

    override fun onCleared() {
        routeScopes.clearAll()
    }

    private suspend fun resolve(): AppRoute = when (gateway.sessionState()) {
        SessionState.Unreadable -> AppRoute.Unreadable
        SessionState.SignedOut -> when (gateway.profileStatus()) {
            ProfileStatus.VALID -> AppRoute.Login(LoginReason.SIGN_IN)
            ProfileStatus.MISSING -> AppRoute.ImportProfile(ImportReason.FIRST_RUN)
            ProfileStatus.INVALID -> AppRoute.ImportProfile(ImportReason.INVALID)
            ProfileStatus.UNREADABLE -> AppRoute.Unreadable
        }
        SessionState.SignedIn ->
            gateway.selectedVehicle()?.let { AppRoute.Home(SelectedVehicleCodec.minimal(it)) } ?: AppRoute.SelectVehicle
    }

    /**
     * Cambia de ruta. Durante «Cerrar sesión» solo se admiten Loading y Unreadable (S-i1): una operación que termina en
     * mitad del cierre (por ejemplo «Cambiar de vehículo») no puede abrir otra pantalla ni crear sus ViewModel. La ruta
     * resuelta tras el cierre llega con `loggingOut` ya en false.
     */
    private fun go(route: AppRoute) {
        if (loggingOut && route != AppRoute.Loading && route != AppRoute.Unreadable) return
        if (_screen.value.route == route) return
        _screen.value = screenFor(route)
    }

    /** Una ruta nueva empieza siempre en «Inicio». */
    private fun screenFor(route: AppRoute): Screen =
        Screen(route, routeScopes.ownerFor(route), secureWindow = isSecure(route, HomeSection.OVERVIEW))

    private companion object {
        /**
         * QT9-1 = (a), amplía QT8-2: secciones de `Home` con la posición o hábitos de conducción; y los nombres de campo
         * recibidos (#36), que describen el equipamiento del coche. Desde #38, «Evolución»: los kilómetros de cada día.
         */
        val SECURE_SECTIONS = setOf(HomeSection.RAW, HomeSection.LOCATION, HomeSection.TRIPS, HomeSection.STATS) +
            setOf(HomeSection.UNUSED_FIELDS, HomeSection.HISTORY)

        /** «Datos en crudo», «Acerca de y licencias» (#10) y «Campos sin interpretar» (#36). */
        val SETTINGS_CHILDREN = setOf(HomeSection.RAW, HomeSection.LICENSES, HomeSection.UNUSED_FIELDS)

        /**
         * Ventana protegida en login, importación del perfil y las secciones de [SECURE_SECTIONS] (S6 de #8: se
         * decide aquí y se aplica en un solo efecto).
         */
        fun isSecure(route: AppRoute, section: HomeSection): Boolean =
            route is AppRoute.Login || route is AppRoute.ImportProfile ||
                (route is AppRoute.Home && section in SECURE_SECTIONS)
    }
}
