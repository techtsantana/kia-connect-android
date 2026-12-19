package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import io.github.techtsantana.kiaconnect.core.budget.ForceDenial
import io.github.techtsantana.kiaconnect.ui.FakeAppGateway
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** CA9 (ForcePreview) y CA19 (su toString) de #9: el primer motivo, en el orden del lector. */
class ForcePreviewTest {

    private val vehicle = FakeAppGateway.vehicle()
    private val base: VehicleStatus =
        (KiaResponseParser.parseCarStatus(Fixtures.read("carstatus_latest_hev.json")) as ApiResult.Success).value
    private val now = base.updatedAt!!.toEpochMilli() + HOUR
    private val budget = BudgetStatus(LocalDate.of(2020, 1, 1), 10, 100, null, 0, null)

    @Test
    fun denialOrder() {
        val ok = ForcePreview.of(vehicle, base, budget, now)
        assertNull(ok.denial)
        assertTrue(ok.canForce)
        assertTrue(ok.supported)
        assertEquals(90, ok.batteryPercent)
        assertEquals(base.updatedAt, ok.batteryUpdatedAt)
        assertEquals(90, ok.remaining)
        assertEquals(0, ok.forcedToday)

        for (ccs2 in listOf(null, 0)) {
            val unsupported = ForcePreview.of(vehicle.copy(ccs2ProtocolSupport = ccs2), base, budget, now)
            assertTrue(unsupported.unsupported)
            assertFalse(unsupported.supported)
            assertFalse(unsupported.canForce)
        }

        assertEquals(ForceDenial.BATTERY_UNKNOWN, denial(battery(percent = null), budget))
        assertEquals(ForceDenial.BATTERY_LOW, denial(battery(percent = 60), budget))
        assertEquals(ForceDenial.BATTERY_LOW, denial(battery(failWarning = true), budget))
        assertEquals(ForceDenial.BATTERY_LOW, denial(battery(percent = 60), null))

        val stale = base.copy(updatedAt = base.updatedAt!!.minusMillis(25 * HOUR + HOUR))
        val stalePreview = ForcePreview.of(vehicle, stale, budget, now)
        assertEquals(ForceDenial.BATTERY_STALE, stalePreview.denial)
        assertEquals(stale.updatedAt, stalePreview.batteryUpdatedAt)

        assertEquals(ForceDenial.STORAGE, denial(base, null))
        assertEquals(ForceDenial.BUDGET, denial(base, budget.copy(used = 99)))
        assertEquals(ForceDenial.BUDGET, denial(base, budget.copy(serverBlockedUntilEpochMillis = now + HOUR)))
        assertEquals(ForceDenial.BUDGET, denial(base, budget.copy(used = 99, forcedToday = 2)))
        assertEquals(ForceDenial.DAILY_LIMIT, denial(base, budget.copy(forcedToday = 2, nextForcedAllowedAtEpochMillis = now + 1)))
        assertEquals(ForceDenial.TOO_SOON, denial(base, budget.copy(forcedToday = 1, nextForcedAllowedAtEpochMillis = now + 1)))
        assertNull(denial(base, budget.copy(forcedToday = 1, nextForcedAllowedAtEpochMillis = now)))
    }

    @Test
    fun toStringHidesBatteryAndTimes() {
        val preview = ForcePreview.of(vehicle, base, budget.copy(nextForcedAllowedAtEpochMillis = now + 1), now)

        assertEquals("ForcePreview(denial=TOO_SOON, unsupported=false)", preview.toString())
    }

    private fun denial(status: VehicleStatus, budget: BudgetStatus?): ForceDenial? =
        ForcePreview.of(vehicle, status, budget, now).denial

    private fun battery(percent: Int? = 90, failWarning: Boolean? = false): VehicleStatus =
        base.copy(battery12v = base.battery12v.copy(percent = percent, failWarning = failWarning))

    private companion object {
        const val HOUR = 3_600_000L
    }
}
