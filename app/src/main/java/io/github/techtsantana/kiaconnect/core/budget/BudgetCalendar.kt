package io.github.techtsantana.kiaconnect.core.budget

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Días del presupuesto (§C.6 del plan de la v1): el contador y las lecturas forzadas usan el día natural de
 * `Europe/Madrid`. Un bloqueo por código de límite dura hasta la más tardía de las dos medianoches siguientes,
 * la de Madrid y la UTC, porque no se sabe a qué hora reinicia Kia su cuota (Decisión 4 del plan de #7).
 */
object BudgetCalendar {
    val ZONE: ZoneId = ZoneId.of("Europe/Madrid")

    fun dayOf(epochMillis: Long): LocalDate = Instant.ofEpochMilli(epochMillis).atZone(ZONE).toLocalDate()

    /** Inicio del día siguiente en [ZONE], en epoch ms. */
    fun startOfNextDay(epochMillis: Long): Long =
        dayOf(epochMillis).plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli()

    /** Fin de un bloqueo por código de límite: max(00:00 del día siguiente en ZONE, 00:00 del día siguiente en UTC). */
    fun serverUnlockAt(epochMillis: Long): Long {
        val utcDay = Instant.ofEpochMilli(epochMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val utcMidnight = utcDay.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return maxOf(startOfNextDay(epochMillis), utcMidnight)
    }
}
