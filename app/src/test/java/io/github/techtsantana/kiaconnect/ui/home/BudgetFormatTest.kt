package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** CA8 de #9: la línea del presupuesto. */
class BudgetFormatTest {

    private val now = Instant.parse("2026-12-19T12:00:00Z").toEpochMilli()
    private val day = LocalDate.of(2026, 12, 19)

    @Test
    fun threeCases() {
        val open = BudgetStatus(day, used = 3, dailyLimit = 100, serverBlockedUntilEpochMillis = null, forcedToday = 0, nextForcedAllowedAtEpochMillis = null)
        assertEquals("Quedan 97 peticiones hoy (de 100)", BudgetFormat.line(open, now, ZoneOffset.UTC))

        val blockedUntil = Instant.parse("2026-12-20T05:30:00Z").toEpochMilli()
        val blocked = open.copy(serverBlockedUntilEpochMillis = blockedUntil)
        assertEquals(
            "Kia pidió parar: sin peticiones hasta las 05:30 del 20/12",
            BudgetFormat.line(blocked, now, ZoneOffset.UTC),
        )

        assertEquals("No se puede leer el contador de peticiones", BudgetFormat.line(null, now, ZoneOffset.UTC))
        assertEquals("Quedan 0 peticiones hoy (de 50)", BudgetFormat.line(open.copy(used = 60, dailyLimit = 50), now, ZoneOffset.UTC))
    }

    /** CA12 de #20. */
    @Test
    fun visitLine() {
        assertNull(BudgetFormat.visitLine(null))
        assertEquals("En esta visita: 0 peticiones", BudgetFormat.visitLine(0))
        assertEquals("En esta visita: 1 petición", BudgetFormat.visitLine(1))
        assertEquals("En esta visita: 3 peticiones", BudgetFormat.visitLine(3))
    }
}
