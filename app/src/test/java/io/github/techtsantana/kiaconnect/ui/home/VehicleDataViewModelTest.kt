package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.MalformedReason
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.ParkLocation
import io.github.techtsantana.kiaconnect.core.api.ServerErrorKind
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.ProfileField
import io.github.techtsantana.kiaconnect.core.auth.ProfileInvalidReason
import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import io.github.techtsantana.kiaconnect.core.budget.ForceDenial
import io.github.techtsantana.kiaconnect.core.read.ReadError
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.core.read.SelectedVehicleCodec
import io.github.techtsantana.kiaconnect.core.readings.HistoryView
import io.github.techtsantana.kiaconnect.core.readings.SavedReading
import io.github.techtsantana.kiaconnect.core.readings.SavingMode
import io.github.techtsantana.kiaconnect.ui.FakeAppGateway
import io.github.techtsantana.kiaconnect.ui.HomeSection
import io.github.techtsantana.kiaconnect.ui.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * CA10-CA19 de #9: VehicleDataViewModel con FakeAppGateway. El estado lleva un VIN sintético y una latitud sintética
 * distinta de 0 solo como literales de este test (las fixtures no cambian).
 */
class VehicleDataViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val gateway = FakeAppGateway()
    private val vehicle = SelectedVehicleCodec.minimal(FakeAppGateway.vehicle())
    private val status: VehicleStatus = parseStatus()
    private val now = status.updatedAt!!.toEpochMilli() + 3 * HOUR
    private val budget = BudgetStatus(LocalDate.of(2020, 1, 1), 10, 100, null, 0, null)
    private val location: ParkLocation = (
        KiaResponseParser.parseParkLocation(Fixtures.read("location_park.json").replace("\"lat\": 0.0", "\"lat\": $LAT"))
            as ApiResult.Success
        ).value
    private val january = YearMonth.of(2020, 1)
    private val december = YearMonth.of(2019, 12)

    private fun newVm(fake: FakeAppGateway = gateway) = VehicleDataViewModel(fake, vehicle, clock = { now })

    private fun programAll(fake: FakeAppGateway = gateway) {
        fake.statusResult = ReadResult.Success(status)
        fake.locationResult = ReadResult.Success(location)
        fake.monthResult = ReadResult.Success(success(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month.json"), january)))
        fake.dayResult = ReadResult.Success(
            success(KiaResponseParser.parseDayTrips(Fixtures.read("tripinfo_day.json"), LocalDate.of(2020, 1, 5))),
        )
        fake.historyResult = ReadResult.Success(
            success(KiaResponseParser.parseDrivingHistory(Fixtures.read("drvhistory_30d.json"), DrivingPeriod.LAST_30_DAYS)),
        )
        fake.budget = budget
    }

    private fun monthOf(month: YearMonth): ReadResult<MonthTrips> =
        ReadResult.Success(success(KiaResponseParser.parseMonthTrips(Fixtures.read("tripinfo_month.json"), month)))

    /** Enero y diciembre, cada uno con su mes (#37). */
    private fun programMonths() {
        programAll()
        for (month in listOf(january, december)) gateway.monthResults[month] = monthOf(month)
    }

    /** CA10. */
    @Test
    fun creationMakesNoRequests() {
        val vm = newVm()
        assertTrue(gateway.calls.isEmpty())

        vm.onSectionOpened(HomeSection.RAW)
        assertTrue(gateway.calls.isEmpty())

        vm.onSectionOpened(HomeSection.OVERVIEW)
        assertEquals(LOCAL_READS, gateway.calls.toList())
        vm.onSectionOpened(HomeSection.SETTINGS)
        assertEquals(LOCAL_READS + LOCAL_READS, gateway.calls.toList())
    }

    /** CA3 de #21: abrir Inicio (también varias veces) solo relee el contador y lo guardado (#38), locales; nada a Kia. */
    @Test
    fun overviewMakesNoReadRequests() {
        programAll()
        val vm = newVm()

        repeat(3) { vm.onSectionOpened(HomeSection.OVERVIEW) }

        assertEquals(0, gateway.count("cachedStatus"))
        assertEquals(LOCAL_READS + LOCAL_READS + LOCAL_READS, gateway.calls.toList())
        assertEquals(Load.Idle, vm.status.value)
    }

    /** CA4 de #10: abrir las licencias no pide nada a Kia ni relee el contador. */
    @Test
    fun licensesMakesNoRequests() {
        programAll()
        val vm = newVm()

        repeat(3) { vm.onSectionOpened(HomeSection.LICENSES) }

        assertEquals(emptyList<String>(), gateway.calls.toList())
        assertEquals(Load.Idle, vm.status.value)
    }

    /** CA11 de #36: «Campos sin interpretar» no pide nada, ni antes ni después de leer el estado. */
    @Test
    fun unusedFieldsMakesNoRequests() {
        programAll()
        val vm = newVm()

        repeat(3) { vm.onSectionOpened(HomeSection.UNUSED_FIELDS) }
        assertEquals(emptyList<String>(), gateway.calls.toList())
        assertEquals(Load.Idle, vm.status.value)

        vm.refreshStatus()
        val before = gateway.calls.toList()
        vm.onSectionOpened(HomeSection.UNUSED_FIELDS)
        assertEquals(before, gateway.calls.toList())
        assertEquals(1, gateway.count("cachedStatus"))
    }

    /**
     * CA4 de #21 (S2): «Leer estado» pulsado dos veces mientras la primera lectura sigue en marcha hace UNA petición, y
     * abrir «Estado» después no repite. La puerta retiene la respuesta: sin ella, el primer toque acabaría en Loaded y el
     * segundo sería un «Actualizar» legítimo. «Actualizar» desde Loaded sí cuesta 1: es un gesto.
     */
    @Test
    fun readStatusFromOverviewLoadsOnce() {
        programAll()
        val gate = CompletableDeferred<ReadResult<VehicleStatus>>()
        gateway.statusGate = gate
        val vm = newVm()
        vm.onSectionOpened(HomeSection.OVERVIEW)
        assertEquals(Load.Idle, vm.status.value)

        vm.refreshStatus()
        vm.refreshStatus()
        assertEquals(Load.Loading, vm.status.value)
        assertEquals(1, gateway.count("cachedStatus"))

        gate.complete(ReadResult.Success(status))
        assertTrue(vm.status.value is Load.Loaded)
        vm.onSectionOpened(HomeSection.STATUS)
        vm.onSectionOpened(HomeSection.OVERVIEW)
        assertEquals(1, gateway.count("cachedStatus"))

        gateway.statusGate = null
        vm.refreshStatus()
        assertEquals(2, gateway.count("cachedStatus"))
    }

    /** CA11: abrir una sección dos veces hace una sola petición, también tras un error. */
    @Test
    fun sectionLoadsOncePerVisit() {
        programAll()
        val vm = newVm()

        for (section in listOf(HomeSection.STATUS, HomeSection.LOCATION, HomeSection.TRIPS, HomeSection.STATS)) {
            vm.onSectionOpened(section)
            vm.onSectionOpened(section)
        }

        // Nunca tres nombres alfanuméricos seguidos: la regla kia-fingerprint-triplet de gitleaks los marcaría.
        for (call in listOf("cachedStatus", "parkLocation") + listOf("monthTrips", "drivingHistory")) {
            assertEquals(call, 1, gateway.count(call))
        }
        assertEquals(listOf(january), gateway.months.toList())
        assertEquals(listOf(DrivingPeriod.LAST_30_DAYS), gateway.periods.toList())
        assertTrue(vm.status.value is Load.Loaded)
        assertTrue(vm.location.value is Load.Loaded)
        assertTrue(vm.monthTrips.value is Load.Loaded)
        assertTrue(vm.history.value is Load.Loaded)
        assertEquals(0, gateway.count("dayTrips"))

        val failing = FakeAppGateway()
        val failed = newVm(failing)
        failed.onSectionOpened(HomeSection.STATUS)
        failed.onSectionOpened(HomeSection.STATUS)
        assertEquals(1, failing.count("cachedStatus"))
        assertEquals(Load.Failed(ReadError.Network.userMessage, DataAction.RETRY), failed.status.value)
    }

    /** CA11: «Actualizar» repite la petición; dos seguidas con la puerta cerrada hacen una. */
    @Test
    fun refreshIsExplicit() {
        programAll()
        val vm = newVm()
        vm.onSectionOpened(HomeSection.STATUS)

        vm.refreshStatus()
        assertEquals(2, gateway.count("cachedStatus"))

        val gate = CompletableDeferred<ReadResult<VehicleStatus>>()
        gateway.statusGate = gate
        vm.refreshStatus()
        vm.refreshStatus()
        assertEquals(3, gateway.count("cachedStatus"))
        assertEquals(Load.Loading, vm.status.value)
        gate.complete(ReadResult.Success(status))
        assertTrue(vm.status.value is Load.Loaded)

        vm.onSectionOpened(HomeSection.LOCATION)
        vm.refreshLocation()
        vm.onSectionOpened(HomeSection.TRIPS)
        vm.refreshMonth()
        vm.onSectionOpened(HomeSection.STATS)
        vm.refreshHistory()
        assertEquals(2, gateway.count("parkLocation"))
        assertEquals(2, gateway.count("monthTrips"))
        assertEquals(2, gateway.count("drivingHistory"))
    }

    /** CA12: lo leído en la visita no se vuelve a pedir; un mes posterior al actual se ignora. */
    @Test
    fun tripsReuseVisitCache() {
        programAll()
        val vm = newVm()
        vm.onSectionOpened(HomeSection.TRIPS)
        assertEquals(january, vm.month.value)

        vm.openDay(LocalDate.of(2020, 1, 5))
        vm.openDay(LocalDate.of(2020, 1, 12))
        vm.openDay(LocalDate.of(2020, 1, 5))
        assertEquals(2, gateway.count("dayTrips"))
        assertEquals(LocalDate.of(2020, 1, 5), vm.selectedDay.value)
        assertTrue(vm.dayTrips.value is Load.Loaded)

        vm.showMonth(YearMonth.of(2019, 12))
        assertNull(vm.selectedDay.value)
        assertEquals(Load.Idle, vm.dayTrips.value)
        vm.showMonth(january)
        vm.showMonth(YearMonth.of(2020, 2))
        assertEquals(january, vm.month.value)
        assertEquals(listOf(january, YearMonth.of(2019, 12)), gateway.months.toList())

        vm.openDay(LocalDate.of(2020, 1, 12))
        assertEquals(2, gateway.count("dayTrips"))

        vm.onSectionOpened(HomeSection.STATS)
        vm.showHistory(DrivingPeriod.ALL_TIME)
        vm.showHistory(DrivingPeriod.LAST_30_DAYS)
        vm.showHistory(DrivingPeriod.ALL_TIME)
        assertEquals(listOf(DrivingPeriod.LAST_30_DAYS, DrivingPeriod.ALL_TIME), gateway.periods.toList())
        assertEquals(DrivingPeriod.ALL_TIME, vm.historyPeriod.value)
    }

    /** CA11 de #37: comparar cuesta 1 petición, solo al tocar; ese mes queda leído para «‹» y para volver a comparar. */
    @Test
    fun compareReadsPreviousMonthOnce() {
        programMonths()
        val vm = newVm()
        vm.compareWithPreviousMonth()
        assertEquals(0, gateway.count("monthTrips"))

        vm.onSectionOpened(HomeSection.TRIPS)
        assertEquals(listOf(january), gateway.months.toList())
        assertEquals(Load.Idle, vm.previousMonth.value)
        assertFalse(vm.previousMonthRead.value)

        vm.compareWithPreviousMonth()
        assertEquals(listOf(january, december), gateway.months.toList())
        assertEquals(december, (vm.previousMonth.value as Load.Loaded).value.month)
        assertEquals(january, vm.month.value)
        assertTrue(vm.previousMonthRead.value)
        vm.compareWithPreviousMonth()

        vm.showMonth(december)
        assertEquals(Load.Idle, vm.previousMonth.value)
        assertFalse(vm.previousMonthRead.value)
        assertEquals(december, (vm.monthTrips.value as Load.Loaded).value.month)
        vm.showMonth(january)
        assertEquals(Load.Idle, vm.previousMonth.value)
        vm.compareWithPreviousMonth()
        assertTrue(vm.previousMonth.value is Load.Loaded)
        assertEquals(2, gateway.count("monthTrips"))

        // «Actualizar» el mes visible cuesta la suya y conserva la comparación.
        vm.refreshMonth()
        assertEquals(3, gateway.count("monthTrips"))
        assertTrue(vm.previousMonth.value is Load.Loaded)
    }

    /** CA12 de #37. */
    @Test
    fun compareReusesVisitCache() {
        programMonths()
        val vm = newVm()
        vm.onSectionOpened(HomeSection.TRIPS)
        vm.showMonth(december)
        vm.showMonth(january)
        assertTrue(vm.previousMonthRead.value)
        val before = gateway.calls.toList()

        vm.compareWithPreviousMonth()

        assertEquals(before, gateway.calls.toList())
        assertEquals(december, (vm.previousMonth.value as Load.Loaded).value.month)
    }

    /** CA13 de #37: nada se mueve mientras se compara, y no se compara mientras se lee otra cosa. */
    @Test
    fun compareBlocksOtherReads() {
        programMonths()
        val vm = newVm()
        vm.onSectionOpened(HomeSection.TRIPS)
        val gate = CompletableDeferred<ReadResult<MonthTrips>>()
        gateway.monthGate = gate
        vm.compareWithPreviousMonth()
        val before = gateway.calls.toList()

        vm.compareWithPreviousMonth()
        vm.showMonth(december)
        vm.openDay(LocalDate.of(2020, 1, 5))
        vm.refreshMonth()

        assertEquals(before, gateway.calls.toList())
        assertEquals(Load.Loading, vm.previousMonth.value)
        assertEquals(january, vm.month.value)
        assertNull(vm.selectedDay.value)
        gate.complete(monthOf(december))
        assertEquals(december, (vm.previousMonth.value as Load.Loaded).value.month)

        // Con el mes visible sin leer, comparar no hace nada.
        val other = newVm()
        gateway.monthGate = CompletableDeferred()
        other.onSectionOpened(HomeSection.TRIPS)
        val calls = gateway.calls.toList()
        other.compareWithPreviousMonth()
        assertEquals(calls, gateway.calls.toList())
        assertEquals(Load.Idle, other.previousMonth.value)
    }

    /** CA14 de #37. */
    @Test
    fun compareFailureKeepsMonth() {
        programMonths()
        gateway.monthResults[december] = ReadResult.Failure(ReadError.Network)
        val vm = newVm()
        vm.onSectionOpened(HomeSection.TRIPS)
        val visible = vm.monthTrips.value

        vm.compareWithPreviousMonth()
        assertEquals(Load.Failed(ReadError.Network.userMessage, DataAction.RETRY), vm.previousMonth.value)
        assertSame(visible, vm.monthTrips.value)
        assertFalse(vm.previousMonthRead.value)
        assertEquals(2, gateway.count("monthTrips"))

        gateway.monthResults[december] = ReadResult.Failure(ReadError.RateLimited(1L))
        vm.compareWithPreviousMonth()
        assertEquals(3, gateway.count("monthTrips"))
        assertEquals(DataAction.NONE, (vm.previousMonth.value as Load.Failed).action)
        vm.compareWithPreviousMonth()
        assertEquals(3, gateway.count("monthTrips"))
        assertSame(visible, vm.monthTrips.value)
    }

    /** Días abiertos del mes visible (#37): por fecha, solo los leídos con éxito, y se conservan al volver al mes. */
    @Test
    fun openedDaysFollowVisibleMonth() {
        programMonths()
        val vm = newVm()
        vm.onSectionOpened(HomeSection.TRIPS)
        assertTrue(vm.openedDays.value.days.isEmpty())

        for (day in listOf(12, 5)) {
            val date = LocalDate.of(2020, 1, day)
            gateway.dayResult = ReadResult.Success(success(KiaResponseParser.parseDayTrips(Fixtures.read("tripinfo_day.json"), date)))
            vm.openDay(date)
        }
        gateway.dayResult = ReadResult.Failure(ReadError.Network)
        vm.openDay(LocalDate.of(2020, 1, 20))
        assertEquals(listOf(5, 12), vm.openedDays.value.days.map { it.day.dayOfMonth })

        vm.showMonth(december)
        assertTrue(vm.openedDays.value.days.isEmpty())
        vm.showMonth(january)
        assertEquals(2, vm.openedDays.value.days.size)
        assertEquals(3, gateway.count("dayTrips"))
    }

    /** CA13: sin estado leído en la visita, «Forzar lectura» no hace nada; con un motivo de rechazo, no se fuerza. */
    @Test
    fun forceNeedsCachedStatusFirst() {
        val vm = newVm()

        vm.requestForceRefresh()
        vm.confirmForceRefresh()
        assertEquals(ForceState.Idle, vm.force.value)
        assertTrue(gateway.calls.isEmpty())

        gateway.statusResult = ReadResult.Success(status)
        gateway.budget = null
        vm.onSectionOpened(HomeSection.STATUS)
        vm.requestForceRefresh()
        val confirming = vm.force.value as ForceState.Confirming
        assertEquals(ForceDenial.STORAGE, confirming.preview.denial)

        vm.confirmForceRefresh()
        assertEquals(0, gateway.count("forceRefresh"))
        assertSame(confirming, vm.force.value)
        vm.dismissForce()
        assertEquals(ForceState.Idle, vm.force.value)
    }

    /** CA13: el diálogo lleva la hora del dato de 12 V (el `updatedAt` del estado). */
    @Test
    fun forceDialogShowsBatteryAge() {
        programAll()
        val vm = newVm()
        vm.onSectionOpened(HomeSection.STATUS)

        vm.requestForceRefresh()

        val preview = (vm.force.value as ForceState.Confirming).preview
        assertNull(preview.denial)
        assertEquals(status.updatedAt, preview.batteryUpdatedAt)
        assertEquals(90, preview.batteryPercent)
        assertEquals(90, preview.remaining)
        assertEquals(0, preview.forcedToday)
    }

    /** CA14: con éxito, el estado pasa a ser el forzado y se relee el contador. */
    @Test
    fun forceSuccessMarksSource() {
        programAll()
        val forced = status.copy(odometerKm = 12_400.0)
        gateway.forceResult = ReadResult.Success(forced)
        val vm = newVm()
        vm.onSectionOpened(HomeSection.STATUS)
        val budgetReads = gateway.count("budgetStatus")

        vm.requestForceRefresh()
        vm.confirmForceRefresh()

        assertEquals(1, gateway.count("forceRefresh"))
        val view = (vm.status.value as Load.Loaded).value
        assertEquals(StatusSource.FORCED, view.source)
        assertSame(forced, view.status)
        assertEquals(ForceState.Idle, vm.force.value)
        assertEquals(budgetReads + 1, gateway.count("budgetStatus"))
    }

    /** CA14: con ForceDenied o RateLimited, Failed(userMessage) y el estado anterior se conserva. */
    @Test
    fun forceFailureKeepsStatus() {
        for (error in listOf(ReadError.ForceDenied(ForceDenial.BATTERY_LOW, null), ReadError.RateLimited(1L))) {
            val fake = FakeAppGateway()
            programAll(fake)
            fake.forceResult = ReadResult.Failure(error)
            val vm = newVm(fake)
            vm.onSectionOpened(HomeSection.STATUS)
            val before = vm.status.value

            vm.requestForceRefresh()
            vm.confirmForceRefresh()

            assertEquals(ForceState.Failed(error.userMessage), vm.force.value)
            assertSame(before, vm.status.value)
            assertEquals(StatusSource.SERVER_CACHE, (vm.status.value as Load.Loaded).value.source)
            vm.requestForceRefresh()
            assertTrue(vm.force.value is ForceState.Confirming)
        }
    }

    /** CA14b (S6.1): Running se pone antes de lanzar; un segundo toque no hace otra llamada. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun forceDoubleTapCallsOnce() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        programAll()
        val gate = CompletableDeferred<ReadResult<VehicleStatus>>()
        gateway.forceGate = gate
        val vm = newVm()
        vm.onSectionOpened(HomeSection.STATUS)
        dispatcher.scheduler.advanceUntilIdle()
        vm.requestForceRefresh()

        vm.confirmForceRefresh()
        assertEquals(ForceState.Running, vm.force.value)
        assertEquals(0, gateway.count("forceRefresh"))
        vm.confirmForceRefresh()
        vm.requestForceRefresh()
        vm.dismissForce()
        assertEquals(ForceState.Running, vm.force.value)

        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, gateway.count("forceRefresh"))
        gate.complete(ReadResult.Success(status))
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, gateway.count("forceRefresh"))
        assertEquals(ForceState.Idle, vm.force.value)
    }

    /** CA15: tabla de errores → acciones; los de presupuesto y límite no reintentan. */
    @Test
    fun errorsMapToActions() {
        val cases = listOf(
            ReadError.Auth(AuthError.NeedsPassword) to DataAction.LOGIN,
            ReadError.Auth(AuthError.NotSignedIn) to DataAction.LOGIN,
            ReadError.Auth(AuthError.SigningProfileMissing) to DataAction.IMPORT_PROFILE,
            ReadError.Auth(AuthError.SigningProfileInvalid(ProfileInvalidReason.BAD_FORMAT, ProfileField.FORMAT)) to
                DataAction.IMPORT_PROFILE,
            ReadError.Auth(AuthError.SigningProfileOutdated(9035)) to DataAction.IMPORT_PROFILE,
            ReadError.Auth(AuthError.StorageUnavailable) to DataAction.LOGOUT,
            ReadError.StorageUnavailable to DataAction.LOGOUT,
            ReadError.BudgetExhausted(100, 100, null) to DataAction.NONE,
            ReadError.RateLimited(null) to DataAction.NONE,
            ReadError.AccountBlocked(null) to DataAction.NONE,
            ReadError.Network to DataAction.RETRY,
            ReadError.ServerUnavailable(503) to DataAction.RETRY,
            ReadError.Api(ApiError.Malformed(MalformedReason.NOT_JSON, null)) to DataAction.RETRY,
            ReadError.Api(ApiError.server(ServerErrorKind.UNKNOWN, null, "1234", 200)) to DataAction.RETRY,
            ReadError.Auth(AuthError.ConsentRequired) to DataAction.RETRY,
            ReadError.ForceDenied(ForceDenial.TOO_SOON, null) to DataAction.NONE,
            ReadError.Unsupported to DataAction.NONE,
            ReadError.InvalidVehicle to DataAction.NONE,
        )
        for ((error, action) in cases) {
            val fake = FakeAppGateway().apply { statusResult = ReadResult.Failure(error) }
            val vm = newVm(fake)

            vm.onSectionOpened(HomeSection.STATUS)
            vm.refreshStatus()

            assertEquals(error.toString(), Load.Failed(error.userMessage, action), vm.status.value)
            assertEquals(error.toString(), if (action == DataAction.RETRY) 2 else 1, fake.count("cachedStatus"))
        }
    }

    /** CA15: NO_DATA y UNSUPPORTED de Kia son «sin datos», no un error. */
    @Test
    fun noDataIsNotAnError() {
        for (kind in listOf(ServerErrorKind.NO_DATA, ServerErrorKind.UNSUPPORTED)) {
            val fake = FakeAppGateway().apply {
                monthResult = ReadResult.Failure(ReadError.Api(ApiError.server(kind, null, null, 200)))
                historyResult = ReadResult.Failure(ReadError.Api(ApiError.server(kind, null, null, 200)))
            }
            val vm = newVm(fake)

            vm.onSectionOpened(HomeSection.TRIPS)
            vm.onSectionOpened(HomeSection.STATS)

            assertEquals(Load.NoData, vm.monthTrips.value)
            assertEquals(Load.NoData, vm.history.value)
            vm.showHistory(DrivingPeriod.ALL_TIME)
            vm.showHistory(DrivingPeriod.LAST_30_DAYS)
            assertEquals(2, fake.count("drivingHistory"))
        }
    }

    /** CA15: Cancelled devuelve el estado anterior. */
    @Test
    fun cancelledRestores() {
        programAll()
        val vm = newVm()
        vm.onSectionOpened(HomeSection.STATUS)
        val loaded = vm.status.value

        gateway.statusResult = ReadResult.Failure(ReadError.Cancelled)
        vm.refreshStatus()
        assertSame(loaded, vm.status.value)

        val fresh = newVm(FakeAppGateway().apply { locationResult = ReadResult.Failure(ReadError.Cancelled) })
        fresh.onSectionOpened(HomeSection.LOCATION)
        assertEquals(Load.Idle, fresh.location.value)

        gateway.forceResult = ReadResult.Failure(ReadError.Cancelled)
        vm.requestForceRefresh()
        vm.confirmForceRefresh()
        assertEquals(ForceState.Idle, vm.force.value)
    }

    /** El mismo día solo se vuelve a pedir si su error ofrece reintentar. */
    @Test
    fun dayRetryOnlyWhenOffered() {
        programAll()
        gateway.dayResult = ReadResult.Failure(ReadError.Network)
        val vm = newVm()
        vm.onSectionOpened(HomeSection.TRIPS)
        val day = LocalDate.of(2020, 1, 5)

        vm.openDay(day)
        vm.openDay(day)
        assertEquals(2, gateway.count("dayTrips"))

        gateway.dayResult = ReadResult.Failure(ReadError.RateLimited(1L))
        vm.openDay(day)
        vm.openDay(day)
        assertEquals(3, gateway.count("dayTrips"))
        assertEquals(DataAction.NONE, (vm.dayTrips.value as Load.Failed).action)
    }

    /** CA16: tras cada lectura, con éxito o con error, se relee el contador una vez. */
    @Test
    fun budgetRefreshedAfterEachRead() {
        programAll()
        gateway.locationResult = ReadResult.Failure(ReadError.Network)
        val vm = newVm()

        vm.onSectionOpened(HomeSection.STATUS)
        assertEquals(1, gateway.count("budgetStatus"))
        assertEquals(budget, vm.budget.value)
        assertTrue(vm.budgetReadable.value)

        vm.onSectionOpened(HomeSection.LOCATION)
        assertEquals(2, gateway.count("budgetStatus"))

        gateway.budget = null
        vm.refreshStatus()
        assertEquals(3, gateway.count("budgetStatus"))
        assertNull(vm.budget.value)
        assertFalse(vm.budgetReadable.value)
    }

    /** CA17: la vista en crudo solo tiene lo leído en la visita, redactado. */
    @Test
    fun rawIsRedactedAndOnlyLoaded() {
        programAll()
        val vm = newVm()

        vm.onSectionOpened(HomeSection.RAW)
        assertTrue(vm.rawEntries.value.isEmpty())

        vm.onSectionOpened(HomeSection.STATUS)
        vm.onSectionOpened(HomeSection.RAW)
        assertEquals(listOf("Estado"), vm.rawEntries.value.map { it.title })

        vm.onSectionOpened(HomeSection.LOCATION)
        vm.onSectionOpened(HomeSection.TRIPS)
        vm.openDay(LocalDate.of(2020, 1, 5))
        vm.onSectionOpened(HomeSection.STATS)
        vm.onSectionOpened(HomeSection.RAW)

        val entries = vm.rawEntries.value
        assertEquals(5, entries.size)
        for (entry in entries) {
            assertFalse(entry.title, entry.text.contains(FakeAppGateway.VIN))
            assertFalse(entry.title, entry.text.contains(LAT))
            assertFalse(entry.title, entry.toString().contains(entry.text))
            assertEquals(now, entry.fetchedAtMillis)
        }
        assertTrue(entries.first().text.contains(RAW_REDACTED))
    }

    /** CA18. */
    @Test
    fun setDailyLimitCallsGateway() {
        gateway.budget = budget
        val vm = newVm()

        vm.setDailyLimit(120)
        assertEquals(listOf(120), gateway.limits.toList())
        assertEquals(1, gateway.count("budgetStatus"))
        assertNull(vm.notice.value)

        gateway.setLimitResult = false
        vm.setDailyLimit(40)
        assertEquals("No se ha podido guardar el tope", vm.notice.value)
        vm.dismissNotice()
        assertNull(vm.notice.value)
    }

    /** CA13 de #20: la base es el primer contador leído; sin llamadas de más al gateway. */
    @Test
    fun visitUsageCountsFromFirstRead() {
        programAll()
        val vm = newVm()
        assertNull(vm.visitUsed.value)

        vm.onSectionOpened(HomeSection.OVERVIEW)
        assertEquals(0, vm.visitUsed.value)
        assertEquals(1, gateway.count("budgetStatus"))

        gateway.budget = budget.copy(used = 13)
        vm.onSectionOpened(HomeSection.STATUS)
        assertEquals(3, vm.visitUsed.value)
        assertEquals(2, gateway.count("budgetStatus"))

        // Un contador ilegible no cambia lo contado en la visita.
        gateway.budget = null
        vm.refreshStatus()
        assertEquals(3, vm.visitUsed.value)

        // Un contador por debajo de la base no da negativo.
        gateway.budget = budget.copy(used = 5)
        vm.onSectionOpened(HomeSection.SETTINGS)
        assertEquals(0, vm.visitUsed.value)
    }

    /** CA13 de #20: con un día nuevo, la base pasa a (día nuevo, 0). */
    @Test
    fun visitUsageResetsOnNewDay() {
        gateway.budget = budget.copy(used = 10)
        val vm = newVm()
        vm.onSectionOpened(HomeSection.OVERVIEW)
        assertEquals(0, vm.visitUsed.value)

        val nextDay = budget.day.plusDays(1)
        gateway.budget = budget.copy(day = nextDay, used = 2)
        vm.onSectionOpened(HomeSection.SETTINGS)
        assertEquals(2, vm.visitUsed.value)

        gateway.budget = budget.copy(day = nextDay, used = 4)
        vm.onSectionOpened(HomeSection.SETTINGS)
        assertEquals(4, vm.visitUsed.value)
        assertEquals(3, gateway.count("budgetStatus"))
    }

    // --- Historial de lecturas (#38) ---------------------------------------------------------------------------

    private val savedAt = Instant.parse("2020-01-01T10:00:00Z")

    private fun saved(mode: SavingMode) = HistoryView.Available(
        mode,
        listOf(SavedReading(LocalDate.of(2020, 1, 1), 10, null, null, 12345.0, 90)),
        savedAt,
        0,
    )

    /** CA18 de #38: abrir Inicio, Ajustes o «Evolución», y cada acción, son lecturas y escrituras locales. */
    @Test
    fun historyMakesNoRequests() {
        programAll()
        val vm = newVm()
        repeat(2) { vm.onSectionOpened(HomeSection.HISTORY) }
        assertEquals(listOf("readingHistory", "readingHistory"), gateway.calls.toList())

        vm.onSectionOpened(HomeSection.OVERVIEW)
        vm.onSectionOpened(HomeSection.SETTINGS)
        vm.turnOnSaving()
        vm.turnOffSaving(erase = true)
        vm.eraseSaved()
        val local = LOCAL_READS + listOf("turnOnReadingHistory", "turnOffReadingHistory") + "clearReadingHistory"
        assertEquals(local.toSet(), gateway.calls.toSet())
    }

    /** CA19 de #38: un dato guardado no es un estado leído, y no abre «Forzar lectura». */
    @Test
    fun savedReadingIsNeverCurrent() {
        gateway.budget = budget
        gateway.savedHistory = saved(SavingMode.ON)
        val vm = newVm()

        vm.onSectionOpened(HomeSection.OVERVIEW)
        assertEquals(savedAt, vm.lastSavedAt.value)
        assertEquals(Load.Idle, vm.status.value)
        assertTrue(DashboardFormat.gauges(null).all { it.value == StatusFormat.NO_READING })

        vm.requestForceRefresh()
        assertEquals(ForceState.Idle, vm.force.value)
        assertEquals(0, gateway.count("forceRefresh"))
    }

    /** CA20 de #38: Inicio recibe el modo y una hora, y solo con el historial activado. */
    @Test
    fun overviewOnlyGetsAge() {
        val vm = newVm()
        assertNull(vm.savingMode.value)
        for (mode in SavingMode.entries) {
            gateway.savedHistory = saved(mode)
            vm.onSectionOpened(HomeSection.OVERVIEW)
            assertEquals(mode, vm.savingMode.value)
            assertEquals(if (mode == SavingMode.ON) savedAt else null, vm.lastSavedAt.value)
        }
        gateway.savedHistory = HistoryView.Unreadable
        vm.onSectionOpened(HomeSection.OVERVIEW)
        assertNull(vm.savingMode.value)
        assertNull(vm.lastSavedAt.value)
        assertSame(HistoryView.Unreadable, vm.savedSeries.value)
    }

    /** Si no se guarda el «No, gracias», el aviso no dice que siga activado: nunca lo estuvo. */
    @Test
    fun declineFailureTellsTheTruth() {
        gateway.historyActionResult = false
        val vm = newVm()
        vm.onSectionOpened(HomeSection.OVERVIEW)

        vm.turnOffSaving(erase = false)

        assertEquals("No se ha podido guardar tu respuesta. El historial sigue apagado y no se guarda nada.", vm.notice.value)
        assertEquals(SavingMode.UNDECIDED, vm.savingMode.value)
    }

    /** Un historial ajeno sin borrar: Inicio no pregunta ni enseña nada, y borrar lo reintenta. */
    @Test
    fun notErasedCanBeRetried() {
        gateway.savedHistory = HistoryView.NotErased
        val vm = newVm()
        vm.onSectionOpened(HomeSection.OVERVIEW)
        assertSame(HistoryView.NotErased, vm.savedSeries.value)
        assertNull(vm.savingMode.value)
        assertNull(vm.lastSavedAt.value)

        vm.eraseSaved()
        assertEquals(1, gateway.count("clearReadingHistory"))
        assertEquals(SavingMode.UNDECIDED, vm.savingMode.value)
    }

    /** Tras cada lectura del estado, normal o forzada, se relee lo guardado; con las demás, no. */
    @Test
    fun savedIsReadAgainAfterEachStatus() {
        programAll()
        val vm = newVm()
        vm.refreshStatus()
        assertEquals(1, gateway.count("readingHistory"))
        vm.onSectionOpened(HomeSection.TRIPS)
        assertEquals(1, gateway.count("readingHistory"))

        gateway.forceResult = ReadResult.Success(status)
        vm.requestForceRefresh()
        vm.confirmForceRefresh()
        assertEquals(1, gateway.count("forceRefresh"))
        assertEquals(2, gateway.count("readingHistory"))
    }

    /** Activar, apagar y borrar; si falla, se dice y se publica lo que sigue habiendo. */
    @Test
    fun savingActions() {
        val vm = newVm()
        vm.turnOnSaving()
        assertEquals(SavingMode.ON, vm.savingMode.value)
        assertNull(vm.notice.value)

        gateway.savedHistory = saved(SavingMode.ON)
        gateway.historyActionResult = false
        vm.turnOffSaving(erase = false)
        assertEquals("No se ha podido apagar: el historial sigue activado.", vm.notice.value)
        assertEquals(SavingMode.ON, vm.savingMode.value)
        vm.turnOffSaving(erase = true)
        assertEquals("No se ha podido apagar: el historial sigue activado. Lo guardado sigue en el móvil.", vm.notice.value)
        vm.eraseSaved()
        assertEquals("No se ha podido borrar el historial.", vm.notice.value)
        vm.turnOnSaving()
        assertEquals("No se ha podido activar el historial.", vm.notice.value)
        assertEquals(1, (vm.savedSeries.value as HistoryView.Available).readings.size)

        gateway.historyActionResult = true
        vm.turnOffSaving(erase = false)
        assertNull(vm.notice.value)
        assertEquals(SavingMode.OFF, vm.savingMode.value)
        assertEquals(1, (vm.savedSeries.value as HistoryView.Available).readings.size)
        vm.eraseSaved()
        assertTrue((vm.savedSeries.value as HistoryView.Available).readings.isEmpty())
        vm.turnOffSaving(erase = true)
        assertEquals(listOf(false, true, false, true), gateway.erases.toList())
        assertEquals(0, gateway.count("cachedStatus"))
    }

    /** CA19: ningún toString ni estado publicado lleva posición, VIN, el id completo, el 12 V ni cifras de viajes. */
    @Test
    fun toStringsHideData() {
        programMonths()
        gateway.savedHistory = saved(SavingMode.ON)
        val vm = newVm()
        for (section in HomeSection.entries) vm.onSectionOpened(section)
        vm.openDay(LocalDate.of(2020, 1, 5))
        vm.compareWithPreviousMonth()
        vm.requestForceRefresh()
        vm.onSectionOpened(HomeSection.RAW)

        val loaded = vm.status.value as Load.Loaded
        assertEquals("Loaded(<redactado>)", loaded.toString())
        assertEquals("StatusView(source=SERVER_CACHE)", loaded.value.toString())
        val published = listOf(
            vm.status.value, vm.location.value, vm.monthTrips.value, vm.dayTrips.value, vm.history.value,
            vm.force.value, vm.rawEntries.value, vm.notice.value, vm.month.value, vm.selectedDay.value,
            vm.previousMonth.value, vm.previousMonthRead.value, vm.openedDays.value,
            vm.savedSeries.value, vm.savingMode.value,
        ).joinToString(" ") { it.toString() }
        val forbidden = listOf(FakeAppGateway.VIN, LAT, FakeAppGateway.VEHICLE_ID, "12345", "90", "120", "42,5", "85")
        for (value in forbidden) assertFalse("dato en un toString", published.contains(value))
        assertTrue(vm.previousMonth.value is Load.Loaded)
        assertEquals("OpenedDays(days=1)", vm.openedDays.value.toString())
        assertEquals("Available(mode=ON, readings=1)", vm.savedSeries.value.toString())
        assertTrue(published.contains("ForcePreview(denial=null, unsupported=false)"))
    }

    private fun parseStatus(): VehicleStatus {
        val body = Fixtures.read("carstatus_latest_hev.json")
            .replace("\"Latitude\": 0.0", "\"Latitude\": $LAT")
            .replace("\"Vehicle\": {", "\"Vehicle\": {\n        \"VIN\": \"${FakeAppGateway.VIN}\",")
        return success(KiaResponseParser.parseCarStatus(body)).also {
            check(it.raw.toString().contains(FakeAppGateway.VIN))
            check(it.raw.toString().contains(LAT))
        }
    }

    private fun <T> success(result: ApiResult<T>): T = (result as ApiResult.Success).value

    private companion object {
        const val HOUR = 3_600_000L

        /** Lo que hace abrir Inicio o Ajustes: dos lecturas locales, ninguna petición. */
        val LOCAL_READS = listOf("budgetStatus", "readingHistory")
        const val LAT = "41.987654"
        const val RAW_REDACTED = "<redactado>"
    }
}
