package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import io.github.techtsantana.kiaconnect.ui.theme.LevelBand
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

    /** CA12 de #29: límites 0,5, 0,25 y 0,10; con bloqueo o tope 0, CRITICAL y 0. */
    @Test
    fun remainingFractionAndBand() {
        val open = BudgetStatus(day, used = 0, dailyLimit = 100, serverBlockedUntilEpochMillis = null, forcedToday = 0, nextForcedAllowedAtEpochMillis = null)
        val cases = listOf(0 to LevelBand.HIGH, 50 to LevelBand.HIGH) + listOf(51 to LevelBand.MEDIUM, 75 to LevelBand.MEDIUM) +
            listOf(76 to LevelBand.LOW, 90 to LevelBand.LOW) + listOf(91 to LevelBand.CRITICAL, 100 to LevelBand.CRITICAL) +
            listOf(130 to LevelBand.CRITICAL)
        for ((used, band) in cases) {
            val status = open.copy(used = used)
            assertEquals("usadas $used", band, BudgetFormat.remainingBand(status, now))
            assertEquals("usadas $used", maxOf(0, 100 - used) / 100f, BudgetFormat.remainingFraction(status, now), 0.0001f)
        }
        // Con un tope de 150: 75, 38 y 15 son los primeros de cada escalón.
        val wide = open.copy(dailyLimit = 150)
        assertEquals(LevelBand.HIGH, BudgetFormat.remainingBand(wide.copy(used = 75), now))
        assertEquals(LevelBand.MEDIUM, BudgetFormat.remainingBand(wide.copy(used = 76), now))
        assertEquals(LevelBand.MEDIUM, BudgetFormat.remainingBand(wide.copy(used = 112), now))
        assertEquals(LevelBand.LOW, BudgetFormat.remainingBand(wide.copy(used = 113), now))
        assertEquals(LevelBand.LOW, BudgetFormat.remainingBand(wide.copy(used = 135), now))
        assertEquals(LevelBand.CRITICAL, BudgetFormat.remainingBand(wide.copy(used = 136), now))

        val blocked = open.copy(serverBlockedUntilEpochMillis = now + 60_000)
        assertEquals(0f, BudgetFormat.remainingFraction(blocked, now), 0f)
        assertEquals(LevelBand.CRITICAL, BudgetFormat.remainingBand(blocked, now))
        // Un bloqueo ya pasado: `remaining` sigue a 0 hasta que el contador lo limpie, como dice la línea.
        val past = open.copy(serverBlockedUntilEpochMillis = now - 60_000)
        assertEquals(0f, BudgetFormat.remainingFraction(past, now), 0f)
        assertEquals(LevelBand.CRITICAL, BudgetFormat.remainingBand(past, now))

        val zero = open.copy(dailyLimit = 0)
        assertEquals(0f, BudgetFormat.remainingFraction(zero, now), 0f)
        assertEquals(LevelBand.CRITICAL, BudgetFormat.remainingBand(zero, now))
    }
}
