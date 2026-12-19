package io.github.techtsantana.kiaconnect.ui.vehicles

import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.MalformedReason
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.ProfileField
import io.github.techtsantana.kiaconnect.core.auth.ProfileInvalidReason
import io.github.techtsantana.kiaconnect.core.read.ReadError
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.ui.FakeAppGateway
import io.github.techtsantana.kiaconnect.ui.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** CA15: VehiclesViewModel con FakeAppGateway. */
class VehiclesViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val gateway = FakeAppGateway()
    private val vm = VehiclesViewModel(gateway)

    @Test
    fun startLoadsOnce() {
        gateway.vehiclesResult = ReadResult.Success(listOf(FakeAppGateway.vehicle()))

        vm.start()
        vm.start()

        assertEquals(1, gateway.count("vehicles"))
        assertTrue(vm.phase.value is VehiclesPhase.Loaded)
    }

    @Test
    fun emptyList() {
        vm.start()

        assertEquals(VehiclesPhase.Empty, vm.phase.value)
    }

    @Test
    fun errorsMapToActions() {
        val cases = listOf(
            ReadError.Auth(AuthError.NeedsPassword) to VehiclesAction.LOGIN,
            ReadError.Auth(AuthError.NotSignedIn) to VehiclesAction.LOGIN,
            ReadError.Auth(AuthError.SigningProfileMissing) to VehiclesAction.IMPORT_PROFILE,
            ReadError.Auth(AuthError.SigningProfileInvalid(ProfileInvalidReason.BAD_FORMAT, ProfileField.FORMAT)) to
                VehiclesAction.IMPORT_PROFILE,
            ReadError.Auth(AuthError.SigningProfileOutdated(9035)) to VehiclesAction.IMPORT_PROFILE,
            ReadError.Auth(AuthError.StorageUnavailable) to VehiclesAction.LOGOUT,
            ReadError.StorageUnavailable to VehiclesAction.LOGOUT,
            ReadError.BudgetExhausted(100, 100, null) to VehiclesAction.NONE,
            ReadError.RateLimited(null) to VehiclesAction.NONE,
            ReadError.AccountBlocked(null) to VehiclesAction.NONE,
            ReadError.Network to VehiclesAction.RETRY,
            ReadError.ServerUnavailable(503) to VehiclesAction.RETRY,
            ReadError.Api(ApiError.Malformed(MalformedReason.NOT_JSON, null)) to
                VehiclesAction.RETRY,
            ReadError.Auth(AuthError.ConsentRequired) to VehiclesAction.RETRY,
        )
        for ((error, action) in cases) {
            val fake = FakeAppGateway().apply { vehiclesResult = ReadResult.Failure(error) }
            val fresh = VehiclesViewModel(fake)

            fresh.start()

            assertEquals(error.toString(), VehiclesPhase.Failed(error.userMessage, action), fresh.phase.value)
        }

        val cancelled = VehiclesViewModel(FakeAppGateway().apply { vehiclesResult = ReadResult.Failure(ReadError.Cancelled) })
        cancelled.start()
        assertEquals(VehiclesPhase.Loading, cancelled.phase.value)
    }

    @Test
    fun retryOnlyFromRetry() {
        gateway.vehiclesResult = ReadResult.Failure(ReadError.Network)
        vm.start()
        gateway.vehiclesResult = ReadResult.Success(listOf(FakeAppGateway.vehicle()))

        vm.retry()

        assertEquals(2, gateway.count("vehicles"))
        assertTrue(vm.phase.value is VehiclesPhase.Loaded)
        vm.retry()
        assertEquals(2, gateway.count("vehicles"))
    }

    @Test
    fun budgetErrorsDoNotOfferRetry() {
        for (error in listOf(ReadError.BudgetExhausted(null, null, 1L), ReadError.RateLimited(1L), ReadError.AccountBlocked(1L))) {
            val fake = FakeAppGateway().apply { vehiclesResult = ReadResult.Failure(error) }
            val fresh = VehiclesViewModel(fake)
            fresh.start()

            fresh.retry()

            assertEquals(1, fake.count("vehicles"))
            assertEquals(VehiclesAction.NONE, (fresh.phase.value as VehiclesPhase.Failed).action)
        }
    }

    @Test
    fun selectSavesAndChooses() {
        val vehicle = FakeAppGateway.vehicle()
        gateway.vehiclesResult = ReadResult.Success(listOf(vehicle))
        vm.start()

        vm.select(vehicle)
        vm.select(vehicle)

        assertEquals(VehiclesPhase.Chosen(vehicle, saved = true), vm.phase.value)
        assertEquals(1, gateway.count("selectVehicle"))
        assertEquals(1, gateway.count("vehicles"))
    }

    @Test
    fun selectionSaveFailureStillChooses() {
        val vehicle = FakeAppGateway.vehicle()
        gateway.vehiclesResult = ReadResult.Success(listOf(vehicle))
        gateway.selectResult = false
        vm.start()

        vm.select(vehicle)

        assertEquals(VehiclesPhase.Chosen(vehicle, saved = false), vm.phase.value)
    }

    @Test
    fun itemsShowOnlyVinTail() {
        val noName = FakeAppGateway.vehicle(id = "00000000-0000-0000-0000-000000000002", nickname = null)
            .copy(vin = "123", vehicleName = null, engineType = EngineType.UNKNOWN)
        gateway.vehiclesResult = ReadResult.Success(listOf(FakeAppGateway.vehicle(), noName))

        vm.start()

        val items = (vm.phase.value as VehiclesPhase.Loaded).items
        assertEquals("***1234", items[0].vinTail)
        assertEquals("Coche de prueba", items[0].title)
        assertEquals(EngineType.HEV, items[0].engineType)
        assertEquals("", items[1].vinTail)
        assertEquals(null, items[1].title)
        for (item in items) assertFalse(item.toString().contains(FakeAppGateway.VIN))
    }
}
