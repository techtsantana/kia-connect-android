package io.github.techtsantana.kiaconnect.core.budget

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** CA1 del plan de #7. */
class BudgetCalendarTest {

    @Test
    fun unlockIsLaterOfMadridAndUtcMidnight() {
        // Invierno: 15:00 en Madrid → la medianoche UTC (01:00 del 19 en Madrid) es más tardía.
        assertEquals(ms("2026-12-19T00:00:00Z"), BudgetCalendar.serverUnlockAt(ms("2026-12-18T14:00:00Z")))
        // Verano: 14:00 en Madrid → 02:00 del día 2 en Madrid.
        assertEquals(ms("2026-07-02T00:00:00Z"), BudgetCalendar.serverUnlockAt(ms("2026-07-01T12:00:00Z")))
        // 00:30 del 19 en Madrid (23:30 UTC del 18): la medianoche siguiente de Madrid es más tardía.
        assertEquals(ms("2026-12-19T23:00:00Z"), BudgetCalendar.serverUnlockAt(ms("2026-12-18T23:30:00Z")))
    }

    @Test
    fun dayChangesAtMadridMidnight() {
        // Invierno (UTC+1).
        assertEquals(LocalDate.of(2026, 12, 18), BudgetCalendar.dayOf(ms("2026-12-18T22:59:59Z")))
        assertEquals(LocalDate.of(2026, 12, 19), BudgetCalendar.dayOf(ms("2026-12-18T23:00:00Z")))
        // Verano (UTC+2).
        assertEquals(LocalDate.of(2026, 7, 1), BudgetCalendar.dayOf(ms("2026-07-01T21:59:59Z")))
        assertEquals(LocalDate.of(2026, 7, 2), BudgetCalendar.dayOf(ms("2026-07-01T22:00:00Z")))
        // Días de cambio de hora: 29-03-2026 (23 h) y 25-10-2026 (25 h).
        assertEquals(ms("2026-03-29T22:00:00Z"), BudgetCalendar.startOfNextDay(ms("2026-03-29T12:00:00Z")))
        assertEquals(ms("2026-10-25T23:00:00Z"), BudgetCalendar.startOfNextDay(ms("2026-10-25T12:00:00Z")))
        assertEquals(LocalDate.of(2026, 3, 29), BudgetCalendar.dayOf(ms("2026-03-29T21:59:59Z")))
        assertEquals(LocalDate.of(2026, 10, 25), BudgetCalendar.dayOf(ms("2026-10-25T22:59:59Z")))
    }

    private fun ms(iso: String): Long = Instant.parse(iso).toEpochMilli()
}
