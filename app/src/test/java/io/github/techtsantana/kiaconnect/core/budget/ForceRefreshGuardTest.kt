package io.github.techtsantana.kiaconnect.core.budget

import io.github.techtsantana.kiaconnect.core.api.Battery12V
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** CA8-CA10 del plan de #7. */
class ForceRefreshGuardTest {

    private var now = ms("2026-12-18T14:00:00Z")
    private val day: LocalDate = BudgetCalendar.dayOf(now)
    private val store = InMemoryLimitsStore(LimitsState.DEFAULT.copy(budgetDay = day, forcedDay = day))
    private val guard = ForceRefreshGuard(store, { now })

    // --- CA8 ----------------------------------------------------------------------------------------------

    @Test
    fun twoPerDay() = runBlocking<Unit> {
        store.state = store.state.copy(forcedCount = 2, lastForcedAtEpochMillis = now - 60 * 60_000L)

        assertEquals(
            ForceDecision.Denied(ForceDenial.DAILY_LIMIT, BudgetCalendar.startOfNextDay(now)),
            guard.tryStart(),
        )

        now = BudgetCalendar.startOfNextDay(now)
        assertTrue(guard.tryStart() is ForceDecision.Allowed)
        assertEquals(1, store.state.forcedCount)
        assertEquals(day.plusDays(1), store.state.forcedDay)
    }

    @Test
    fun reservesTwoRequestsAtomically() = runBlocking<Unit> {
        store.state = store.state.copy(used = 99)

        assertEquals(
            ForceDecision.Denied(ForceDenial.BUDGET, BudgetCalendar.startOfNextDay(now)),
            guard.tryStart(),
        )
        assertEquals(0, store.state.forcedCount)
        assertNull(store.state.lastForcedAtEpochMillis)
        assertEquals(0, store.writes.get())

        store.state = store.state.copy(used = 98)
        assertTrue(guard.tryStart() is ForceDecision.Allowed)
        assertEquals(100, store.state.used)
        assertEquals(1, store.state.forcedCount)
        assertEquals(now, store.state.lastForcedAtEpochMillis)
        assertEquals(1, store.writes.get())
    }

    @Test
    fun serverBlockOrStorageDenies() = runBlocking<Unit> {
        val until = BudgetCalendar.serverUnlockAt(now)
        store.state = store.state.copy(serverBlockedUntilEpochMillis = until)
        assertEquals(ForceDecision.Denied(ForceDenial.BUDGET, until), guard.tryStart())

        store.state = store.state.copy(corrupt = true)
        assertEquals(ForceDecision.Denied(ForceDenial.STORAGE, null), guard.tryStart())

        store.state = store.state.copy(corrupt = false, serverBlockedUntilEpochMillis = null)
        store.failWithIOException = true
        assertEquals(ForceDecision.Denied(ForceDenial.STORAGE, null), guard.tryStart())
        assertEquals(0, store.state.forcedCount)
    }

    @Test
    fun permitIsSingleUse() = runBlocking<Unit> {
        val allowed = guard.tryStart() as ForceDecision.Allowed

        assertTrue(allowed.wake.consume())
        assertFalse(allowed.wake.consume())
        assertTrue(allowed.latest.consume())
        assertFalse(allowed.latest.consume())
        assertEquals("PrepaidPermit", allowed.wake.toString())
    }

    // --- CA9 ----------------------------------------------------------------------------------------------

    @Test
    fun thirtyMinutes() = runBlocking<Unit> {
        val last = now - 29 * 60_000L
        store.state = store.state.copy(forcedCount = 1, lastForcedAtEpochMillis = last)

        assertEquals(ForceDecision.Denied(ForceDenial.TOO_SOON, last + 30 * 60_000L), guard.tryStart())
        assertEquals(1, store.state.forcedCount)

        now = last + 30 * 60_000L
        assertTrue(guard.tryStart() is ForceDecision.Allowed)
        assertEquals(2, store.state.forcedCount)
    }

    @Test
    fun clockBackwards() = runBlocking<Unit> {
        store.state = store.state.copy(forcedCount = 1, lastForcedAtEpochMillis = now + 60 * 60_000L)

        assertEquals(ForceDecision.Denied(ForceDenial.TOO_SOON, now + 30 * 60_000L), guard.tryStart())
        assertEquals(now, store.state.lastForcedAtEpochMillis)
        assertEquals(1, store.state.forcedCount)
    }

    // --- CA10 ---------------------------------------------------------------------------------------------

    @Test
    fun batteryPolicy() {
        val recent = Instant.ofEpochMilli(now - 60 * 60_000L)

        assertEquals(ForceDenial.BATTERY_UNKNOWN, Battery12VPolicy.evaluate(null, now))
        assertEquals(ForceDenial.BATTERY_UNKNOWN, Battery12VPolicy.evaluate(snapshot(null, recent), now))
        assertEquals(ForceDenial.BATTERY_LOW, Battery12VPolicy.evaluate(snapshot(69, recent), now))
        assertNull(Battery12VPolicy.evaluate(snapshot(70, recent), now))
        assertEquals(
            ForceDenial.BATTERY_LOW,
            Battery12VPolicy.evaluate(BatterySnapshot(Battery12V(90, true, false), recent), now),
        )
        assertEquals(
            ForceDenial.BATTERY_LOW,
            Battery12VPolicy.evaluate(BatterySnapshot(Battery12V(90, null, true), recent), now),
        )
        // Nivel bajo y dato viejo: gana LOW (orden UNKNOWN, LOW, STALE).
        assertEquals(ForceDenial.BATTERY_LOW, Battery12VPolicy.evaluate(snapshot(10, null), now))
    }

    @Test
    fun batteryAge() {
        val oneDay = 24 * 60 * 60_000L

        assertEquals(ForceDenial.BATTERY_STALE, Battery12VPolicy.evaluate(snapshot(90, null), now))
        assertEquals(
            ForceDenial.BATTERY_STALE,
            Battery12VPolicy.evaluate(snapshot(90, Instant.ofEpochMilli(now - oneDay - 1_000L)), now),
        )
        assertNull(Battery12VPolicy.evaluate(snapshot(90, Instant.ofEpochMilli(now - oneDay)), now))
        // En el futuro: edad 0.
        assertNull(Battery12VPolicy.evaluate(snapshot(90, Instant.ofEpochMilli(now + oneDay * 3)), now))
    }

    private fun snapshot(percent: Int?, updatedAt: Instant?): BatterySnapshot =
        BatterySnapshot(Battery12V(percent, false, false), updatedAt)

    private fun ms(iso: String): Long = Instant.parse(iso).toEpochMilli()
}
