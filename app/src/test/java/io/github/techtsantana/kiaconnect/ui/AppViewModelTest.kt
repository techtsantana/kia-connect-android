package io.github.techtsantana.kiaconnect.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.techtsantana.kiaconnect.core.auth.ProfileStatus
import io.github.techtsantana.kiaconnect.core.auth.SessionState
import io.github.techtsantana.kiaconnect.core.read.SelectedVehicleCodec
import io.github.techtsantana.kiaconnect.ui.home.VehicleDataViewModel
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** CA2, CA3, CA21 y CA24 de #8, y CA20-CA23 de #9: AppViewModel con FakeAppGateway. */
class AppViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val gateway = FakeAppGateway()

    @Test
    fun routesWithoutNetwork() {
        val selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val cases = listOf(
            Triple(SessionState.Unreadable, ProfileStatus.VALID, null) to AppRoute.Unreadable,
            Triple(SessionState.SignedOut, ProfileStatus.VALID, null) to AppRoute.Login(LoginReason.SIGN_IN),
            Triple(SessionState.SignedOut, ProfileStatus.MISSING, null) to AppRoute.ImportProfile(ImportReason.FIRST_RUN),
            Triple(SessionState.SignedOut, ProfileStatus.INVALID, null) to AppRoute.ImportProfile(ImportReason.INVALID),
            Triple(SessionState.SignedOut, ProfileStatus.UNREADABLE, null) to AppRoute.Unreadable,
            Triple(SessionState.SignedIn, ProfileStatus.VALID, selected) to AppRoute.Home(selected),
            Triple(SessionState.SignedIn, ProfileStatus.VALID, null) to AppRoute.SelectVehicle,
        )
        for ((given, expected) in cases) {
            val fake = FakeAppGateway().apply {
                sessionState = given.first
                profile = given.second
                this.selected = given.third
            }

            val vm = AppViewModel(fake)
            vm.refresh()

            assertEquals(given.toString(), expected, vm.screen.value.route)
            assertEquals(0, fake.count("vehicles"))
            assertEquals(0, fake.count("login"))
        }
    }

    @Test
    fun unreadableOffersLogout() {
        gateway.sessionState = SessionState.Unreadable
        val vm = AppViewModel(gateway)
        assertEquals(AppRoute.Unreadable, vm.screen.value.route)

        vm.logout()

        assertEquals(1, gateway.count("logout"))
        assertEquals(AppRoute.ImportProfile(ImportReason.FIRST_RUN), vm.screen.value.route)
        assertNull(vm.notice.value)
        assertFalse(vm.busy.value)
    }

    @Test
    fun logoutFailureStaysUnreadable() {
        gateway.sessionState = SessionState.Unreadable
        gateway.logoutResult = false
        val vm = AppViewModel(gateway)

        vm.logout()

        assertEquals(1, gateway.count("logout"))
        assertEquals(AppRoute.Unreadable, vm.screen.value.route)
        assertEquals(AppNotice.LOGOUT_FAILED, vm.notice.value)
    }

    @Test
    fun logoutClearsScreenStore() {
        gateway.sessionState = SessionState.SignedIn
        val vm = AppViewModel(gateway)
        val before = vm.screen.value
        assertEquals(AppRoute.SelectVehicle, before.route)
        val probe = RouteScopesTest.probeIn(before.owner)

        vm.logout()

        assertTrue(probe.cleared)
        assertNotSame(before.owner, vm.screen.value.owner)
        assertEquals(AppRoute.ImportProfile(ImportReason.FIRST_RUN), vm.screen.value.route)
    }

    @Test
    fun changeVehicleClearsScreenStore() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        val home = vm.screen.value
        assertTrue(home.route is AppRoute.Home)
        val probe = RouteScopesTest.probeIn(home.owner)

        vm.changeVehicle()

        assertTrue(probe.cleared)
        assertEquals(AppRoute.SelectVehicle, vm.screen.value.route)
        assertNotSame(home.owner, vm.screen.value.owner)
    }

    @Test
    fun refreshSameRouteKeepsStore() {
        gateway.sessionState = SessionState.SignedIn
        val vm = AppViewModel(gateway)
        val before = vm.screen.value
        val probe = RouteScopesTest.probeIn(before.owner)

        vm.refresh()
        vm.onLoggedIn()

        assertSame(before, vm.screen.value)
        assertSame(probe, RouteScopesTest.probeIn(vm.screen.value.owner))
        assertFalse(probe.cleared)
    }

    @Test
    fun homeHoldsMinimalVehicle() {
        gateway.sessionState = SessionState.SignedIn
        val vm = AppViewModel(gateway)
        val full = FakeAppGateway.vehicle()

        vm.onVehicleChosen(full)

        val route = vm.screen.value.route as AppRoute.Home
        assertNull(route.vehicle.vin)
        assertTrue(route.vehicle.raw.isEmpty())
        assertEquals(full.vehicleId, route.vehicle.vehicleId)
        assertNull(vm.notice.value)

        vm.onVehicleChosen(full, saved = false)
        assertEquals(AppNotice.SELECTION_NOT_SAVED, vm.notice.value)
        vm.dismissNotice()
        assertNull(vm.notice.value)
    }

    /** CA21 de #9 (QT9-1 = a): login, importación y las secciones RAW, LOCATION, TRIPS y STATS de Home. */
    @Test
    fun secureWindowByRouteAndSection() {
        val seen = mutableMapOf<String, Boolean>()
        fun record(vm: AppViewModel) {
            val screen = vm.screen.value
            seen[screen.route.toString()] = screen.secureWindow
            val expected = screen.route is AppRoute.Login || screen.route is AppRoute.ImportProfile
            assertEquals(screen.route.toString(), expected, screen.secureWindow)
        }

        val gate = CompletableDeferred<Unit>()
        val loading = FakeAppGateway().apply { sessionGate = gate }
        val loadingVm = AppViewModel(loading)
        assertEquals(AppRoute.Loading, loadingVm.screen.value.route)
        record(loadingVm)
        gate.complete(Unit)

        for (profile in ProfileStatus.entries) {
            record(AppViewModel(FakeAppGateway().apply { this.profile = profile }))
        }
        record(AppViewModel(FakeAppGateway().apply { sessionState = SessionState.Unreadable }))
        record(AppViewModel(FakeAppGateway().apply { sessionState = SessionState.SignedIn }))
        val home = AppViewModel(
            FakeAppGateway().apply {
                sessionState = SessionState.SignedIn
                selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
            },
        )
        record(home)
        home.openProfileImport()
        record(home)
        home.onNeedsLogin(LoginReason.NEEDS_PASSWORD)
        record(home)

        assertEquals(9, seen.size)
        assertEquals(5, seen.values.count { it })

        val sections = AppViewModel(
            FakeAppGateway().apply {
                sessionState = SessionState.SignedIn
                selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
            },
        )
        val secure = setOf(HomeSection.RAW, HomeSection.LOCATION, HomeSection.TRIPS, HomeSection.STATS) +
            setOf(HomeSection.UNUSED_FIELDS, HomeSection.HISTORY)
        for (section in HomeSection.entries) {
            sections.openSection(section)
            assertEquals(section, sections.screen.value.section)
            assertEquals(section.name, section in secure, sections.screen.value.secureWindow)
        }
        sections.openSection(HomeSection.OVERVIEW)
        assertFalse(sections.screen.value.secureWindow)
    }

    /** CA20 de #9: cambiar de sección conserva el dueño de la ruta y su VehicleDataViewModel; fuera de Home, nada. */
    @Test
    fun sectionsKeepRouteOwner() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        val home = vm.screen.value
        val route = home.route as AppRoute.Home
        val data = dataIn(home.owner, route)
        val probe = RouteScopesTest.probeIn(home.owner)

        vm.openSection(HomeSection.STATUS)
        vm.openSection(HomeSection.RAW)

        val now = vm.screen.value
        assertEquals(HomeSection.RAW, now.section)
        assertSame(home.owner, now.owner)
        assertEquals(home.owner.generation, now.owner.generation)
        assertSame(data, dataIn(now.owner, route))
        assertFalse(probe.cleared)
        assertTrue(now.toString().contains("section=RAW"))

        val list = AppViewModel(FakeAppGateway().apply { sessionState = SessionState.SignedIn })
        val before = list.screen.value
        assertEquals(AppRoute.SelectVehicle, before.route)
        list.openSection(HomeSection.STATUS)
        assertSame(before, list.screen.value)
        assertEquals(HomeSection.OVERVIEW, list.screen.value.section)
    }

    /** CA20 de #9: al salir de Home y volver, la sección es OVERVIEW con un dueño nuevo. */
    @Test
    fun leavingHomeResetsSection() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        vm.openSection(HomeSection.LOCATION)
        val visit = vm.screen.value
        val probe = RouteScopesTest.probeIn(visit.owner)

        vm.openProfileImport()
        assertTrue(probe.cleared)
        assertEquals(HomeSection.OVERVIEW, vm.screen.value.section)
        assertTrue(vm.back())

        val again = vm.screen.value
        assertTrue(again.route is AppRoute.Home)
        assertEquals(HomeSection.OVERVIEW, again.section)
        assertFalse(again.secureWindow)
        assertNotSame(visit.owner, again.owner)
    }

    /** CA22 de #9. */
    @Test
    fun backFromSectionGoesToOverview() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        val owner = vm.screen.value.owner
        vm.openSection(HomeSection.TRIPS)

        assertTrue(vm.back())
        assertEquals(HomeSection.OVERVIEW, vm.screen.value.section)
        assertFalse(vm.screen.value.secureWindow)
        assertSame(owner, vm.screen.value.owner)
        assertFalse(vm.back())
    }

    /** CA9 de #21: la pestaña de cada sección. */
    @Test
    fun homeTabOfEverySection() {
        val expected = mapOf(
            HomeSection.OVERVIEW to HomeTab.HOME,
            HomeSection.STATUS to HomeTab.HOME,
            HomeSection.LOCATION to HomeTab.LOCATION,
            HomeSection.TRIPS to HomeTab.TRIPS,
            HomeSection.STATS to HomeTab.TRIPS,
            HomeSection.SETTINGS to HomeTab.SETTINGS,
            HomeSection.RAW to HomeTab.SETTINGS,
            HomeSection.LICENSES to HomeTab.SETTINGS,
            HomeSection.UNUSED_FIELDS to HomeTab.SETTINGS,
            HomeSection.HISTORY to HomeTab.HOME,
        )
        assertEquals(HomeSection.entries.toSet(), expected.keys)
        for ((section, tab) in expected) assertEquals(section.name, tab, HomeTab.of(section))
    }

    /** CA9 de #21: la raíz de cada pestaña es una sección de esa pestaña, y no se repite. */
    @Test
    fun tabRootsAreTabSections() {
        for (tab in HomeTab.entries) assertEquals(tab.name, tab, HomeTab.of(tab.root))
        assertEquals(HomeTab.entries.size, HomeTab.entries.map { it.root }.toSet().size)
        assertEquals(HomeSection.OVERVIEW, HomeTab.HOME.root)
    }

    /** CA9 de #21: Atrás desde «Datos en crudo» va a «Ajustes» (sin FLAG_SECURE y con el mismo dueño), y de ahí a Inicio. */
    @Test
    fun backFromRawGoesToSettings() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        val owner = vm.screen.value.owner
        vm.openSection(HomeSection.RAW)
        assertTrue(vm.screen.value.secureWindow)

        assertTrue(vm.back())
        assertEquals(HomeSection.SETTINGS, vm.screen.value.section)
        assertFalse(vm.screen.value.secureWindow)
        assertSame(owner, vm.screen.value.owner)

        assertTrue(vm.back())
        assertEquals(HomeSection.OVERVIEW, vm.screen.value.section)
        assertFalse(vm.back())
    }

    /** CA4 de #10: Atrás desde «Acerca de y licencias» va a «Ajustes»; admite capturas y conserva el dueño. */
    @Test
    fun backFromLicensesGoesToSettings() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        val owner = vm.screen.value.owner
        vm.openSection(HomeSection.LICENSES)
        assertEquals(HomeSection.LICENSES, vm.screen.value.section)
        assertFalse(vm.screen.value.secureWindow)

        assertTrue(vm.back())
        assertEquals(HomeSection.SETTINGS, vm.screen.value.section)
        assertSame(owner, vm.screen.value.owner)

        assertTrue(vm.back())
        assertEquals(HomeSection.OVERVIEW, vm.screen.value.section)
        assertFalse(vm.back())
    }

    /** CA24 de #38: Atrás desde «Evolución» va a Inicio, y la ventana segura se quita. */
    @Test
    fun backFromHistoryGoesToOverview() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        vm.openSection(HomeSection.HISTORY)
        assertTrue(vm.screen.value.secureWindow)

        assertTrue(vm.back())
        assertEquals(HomeSection.OVERVIEW, vm.screen.value.section)
        assertFalse(vm.screen.value.secureWindow)
    }

    /** CA11 de #36: Atrás desde «Campos sin interpretar» va a «Ajustes», que admite capturas, con el mismo dueño. */
    @Test
    fun backFromUnusedFieldsGoesToSettings() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        val owner = vm.screen.value.owner
        vm.openSection(HomeSection.UNUSED_FIELDS)
        assertTrue(vm.screen.value.secureWindow)

        assertTrue(vm.back())
        assertEquals(HomeSection.SETTINGS, vm.screen.value.section)
        assertFalse(vm.screen.value.secureWindow)
        assertSame(owner, vm.screen.value.owner)

        assertTrue(vm.back())
        assertEquals(HomeSection.OVERVIEW, vm.screen.value.section)
    }

    /** CA9 de #21: Atrás desde «Estadísticas» (sub-sección de «Viajes») va a Inicio. */
    @Test
    fun backFromStatsGoesToOverview() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        val owner = vm.screen.value.owner
        vm.openSection(HomeSection.STATS)
        assertTrue(vm.screen.value.secureWindow)

        assertTrue(vm.back())
        assertEquals(HomeSection.OVERVIEW, vm.screen.value.section)
        assertFalse(vm.screen.value.secureWindow)
        assertSame(owner, vm.screen.value.owner)
    }

    /** CA23 de #9 (M1 de #8): si no se puede olvidar la selección, se navega igual y se avisa. */
    @Test
    fun changeVehicleWarnsIfNotForgotten() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        gateway.forgetSelectedResult = false
        val vm = AppViewModel(gateway)

        vm.changeVehicle()

        assertEquals(AppRoute.SelectVehicle, vm.screen.value.route)
        assertEquals(AppNotice.SELECTION_NOT_FORGOTTEN, vm.notice.value)
        assertEquals(0, gateway.count("vehicles"))
    }

    private fun dataIn(owner: RouteStoreOwner, route: AppRoute.Home): VehicleDataViewModel =
        ViewModelProvider.create(
            owner,
            viewModelFactory { initializer { VehicleDataViewModel(gateway, route.vehicle) } },
        )[VehicleDataViewModel::class]

    @Test
    fun changeVehicleForgetsSelection() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)

        vm.changeVehicle()

        assertEquals(1, gateway.count("forgetSelectedVehicle"))
        assertNull(gateway.selected)
        assertEquals(0, gateway.count("vehicles"))
        assertNull(vm.notice.value)
    }

    @Test
    fun forgetPasswordNotice() {
        gateway.sessionState = SessionState.SignedIn
        val vm = AppViewModel(gateway)

        vm.forgetPassword()
        assertEquals(AppNotice.PASSWORD_FORGOTTEN, vm.notice.value)

        gateway.forgetPasswordResult = false
        vm.forgetPassword()
        assertEquals(AppNotice.PASSWORD_FORGET_FAILED, vm.notice.value)
        assertEquals(2, gateway.count("forgetPassword"))
    }

    @Test
    fun backFromUpdateImport() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        val home = vm.screen.value.route

        vm.openProfileImport()
        assertEquals(AppRoute.ImportProfile(ImportReason.UPDATE), vm.screen.value.route)
        assertTrue(vm.back())
        assertEquals(home, vm.screen.value.route)

        assertFalse(vm.back())

        val firstRun = AppViewModel(FakeAppGateway())
        assertEquals(AppRoute.ImportProfile(ImportReason.FIRST_RUN), firstRun.screen.value.route)
        assertFalse(firstRun.back())
    }

    /** S-i1: «Cambiar de vehículo» que termina en mitad de «Cerrar sesión» no abre la lista ni crea su ViewModel. */
    @Test
    fun changeVehicleDuringLogoutDoesNotNavigate() {
        gateway.sessionState = SessionState.SignedIn
        gateway.selected = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
        val vm = AppViewModel(gateway)
        val forgetGate = CompletableDeferred<Unit>()
        val logoutGate = CompletableDeferred<Unit>()
        gateway.forgetSelectedGate = forgetGate
        gateway.logoutGate = logoutGate

        vm.changeVehicle()
        vm.logout()
        val closing = vm.screen.value
        assertEquals(AppRoute.Loading, closing.route)

        forgetGate.complete(Unit)
        assertSame(closing, vm.screen.value)
        vm.onNeedsLogin(LoginReason.SIGN_IN)
        vm.openProfileImport()
        assertSame(closing, vm.screen.value)

        logoutGate.complete(Unit)
        assertEquals(AppRoute.ImportProfile(ImportReason.FIRST_RUN), vm.screen.value.route)
        assertEquals(0, gateway.count("vehicles"))
    }
}
