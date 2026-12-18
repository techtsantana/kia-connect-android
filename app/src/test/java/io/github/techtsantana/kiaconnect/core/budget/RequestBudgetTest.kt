package io.github.techtsantana.kiaconnect.core.budget

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** CA2-CA7 del plan de #7. */
class RequestBudgetTest {

    private var now = ms("2026-12-18T14:00:00Z")
    private val day: LocalDate = BudgetCalendar.dayOf(now)
    private val store = InMemoryLimitsStore()
    private val budget = RequestBudget(store, { now })

    @Test
    fun stopsAtLimit() = runBlocking<Unit> {
        store.state = LimitsState.DEFAULT.copy(budgetDay = day, used = 99)

        assertTrue(budget.tryAcquire())
        assertFalse(budget.tryAcquire())
        assertFalse(budget.tryAcquire())

        assertEquals(100, store.state.used)
        assertEquals(0, budget.status()!!.remaining)
    }

    @Test
    fun newDayResets() = runBlocking<Unit> {
        store.state = LimitsState.DEFAULT.copy(budgetDay = day, used = 100)
        assertFalse(budget.tryAcquire())

        now = BudgetCalendar.startOfNextDay(now)

        assertTrue(budget.tryAcquire())
        assertEquals(1, store.state.used)
        assertEquals(day.plusDays(1), store.state.budgetDay)
    }

    @Test
    fun clockBackwardsKeepsCount() = runBlocking<Unit> {
        store.state = LimitsState.DEFAULT.copy(budgetDay = day, used = 100)

        now -= 24 * 60 * 60_000L

        assertFalse(budget.tryAcquire())
        assertEquals(100, store.state.used)
        assertEquals(day.minusDays(1), store.state.budgetDay)
    }

    @Test
    fun rateLimitBlocksUntilUnlock() = runBlocking<Unit> {
        val unlock = BudgetCalendar.serverUnlockAt(now)
        assertTrue(budget.tryAcquire())

        budget.reportRateLimited()

        assertFalse(budget.tryAcquire())
        assertTrue(budget.setDailyLimit(RequestBudget.MAX_DAILY_LIMIT))
        assertFalse(budget.tryAcquire())
        val status = budget.status()!!
        assertEquals(unlock, status.serverBlockedUntilEpochMillis)
        assertEquals(0, status.remaining)

        // Repetir el aviso no acorta ni alarga el bloqueo.
        budget.reportRateLimited()
        assertEquals(unlock, store.state.serverBlockedUntilEpochMillis)

        now = unlock - 1
        assertFalse(budget.tryAcquire())
        now = unlock
        assertTrue(budget.tryAcquire())
        assertNull(store.state.serverBlockedUntilEpochMillis)
        assertEquals(1, store.state.used)
    }

    @Test
    fun ioFailureClosesTheGate() = runBlocking<Unit> {
        store.failWithIOException = true

        assertFalse(budget.tryAcquire())
        assertNull(budget.status())
        assertFalse(budget.setDailyLimit(120))
        budget.reportRateLimited()
    }

    @Test
    fun corruptStateFailsClosedUntilTomorrow() = runBlocking<Unit> {
        store.state = LimitsState.DEFAULT.copy(corrupt = true)

        assertNull(budget.status())
        assertFalse(budget.tryAcquire())

        val closed = store.state
        assertFalse(closed.corrupt)
        assertEquals(day, closed.budgetDay)
        assertEquals(100, closed.used)
        assertEquals(100, closed.dailyLimit)
        assertEquals(BudgetCalendar.serverUnlockAt(now), closed.serverBlockedUntilEpochMillis)
        assertEquals(day, closed.forcedDay)
        assertEquals(2, closed.forcedCount)
        assertEquals(now, closed.lastForcedAtEpochMillis)
        assertEquals(0, closed.loginFailures)
        assertNull(closed.loginLockedUntilEpochMillis)
        assertFalse(budget.tryAcquire())

        now = BudgetCalendar.serverUnlockAt(now)
        assertTrue(budget.tryAcquire())
        assertEquals(1, store.state.used)
    }

    @Test
    fun limitRangeAndDefault() = runBlocking<Unit> {
        assertEquals(100, RequestBudget.DEFAULT_DAILY_LIMIT)
        assertEquals(100, LimitsState.DEFAULT.dailyLimit)
        val before = store.state

        assertFalse(budget.setDailyLimit(49))
        assertFalse(budget.setDailyLimit(151))
        assertEquals(before, store.state)
        assertEquals(0, store.writes.get())

        assertTrue(budget.setDailyLimit(150))
        assertEquals(150, store.state.dailyLimit)
        assertTrue(budget.setDailyLimit(50))
        assertEquals(50, store.state.dailyLimit)
        assertEquals(0, store.state.used)
    }

    @Test
    fun persistsAcrossInstances() = runBlocking<Unit> {
        assertTrue(budget.setDailyLimit(120))
        repeat(3) { assertTrue(budget.tryAcquire()) }

        val other = RequestBudget(store, { now })
        val status = other.status()

        assertNotNull(status)
        assertEquals(3, status!!.used)
        assertEquals(120, status.dailyLimit)
        assertEquals(117, status.remaining)
        assertEquals(day, status.day)
        assertEquals(0, status.forcedToday)
        assertNull(status.nextForcedAllowedAtEpochMillis)
    }

    @Test
    fun statusDoesNotWrite() = runBlocking<Unit> {
        store.state = LimitsState.DEFAULT.copy(budgetDay = day.minusDays(3), used = 80)

        val status = budget.status()!!

        assertEquals(0, status.used)
        assertEquals(day, status.day)
        assertEquals(day.minusDays(3), store.state.budgetDay)
        assertEquals(0, store.writes.get())
    }

    /** S8: consulta sin sumar ni escribir; cerrada ante E/S fallida o estado corrupt; un bloqueo vencido no cuenta. */
    @Test
    fun isBlockedDoesNotCount() = runBlocking<Unit> {
        assertFalse(budget.isBlocked())

        budget.reportRateLimited()
        val writes = store.writes.get()
        assertTrue(budget.isBlocked())
        assertEquals(0, store.state.used)
        assertEquals(writes, store.writes.get())

        now = BudgetCalendar.serverUnlockAt(now) + 1
        assertFalse(budget.isBlocked())

        store.state = LimitsState.DEFAULT.copy(corrupt = true)
        assertTrue(budget.isBlocked())
        store.state = LimitsState.DEFAULT
        store.failWithIOException = true
        assertTrue(budget.isBlocked())
    }

    private fun ms(iso: String): Long = Instant.parse(iso).toEpochMilli()
}
