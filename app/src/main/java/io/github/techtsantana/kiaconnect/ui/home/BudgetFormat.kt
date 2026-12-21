package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import io.github.techtsantana.kiaconnect.ui.theme.LevelBand
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Línea del presupuesto de peticiones (#9) para «Inicio» y «Ajustes». Kotlin puro; lectura local, sin peticiones. */
object BudgetFormat {
    const val UNREADABLE = "No se puede leer el contador de peticiones"

    /**
     * «Quedan N peticiones hoy (de L)», «Kia pidió parar: sin peticiones hasta las HH:mm del dd/MM» o [UNREADABLE]
     * (con `null`).
     */
    fun line(status: BudgetStatus?, nowMillis: Long, zone: ZoneId): String {
        if (status == null) return UNREADABLE
        val blockedUntil = status.serverBlockedUntilEpochMillis
        if (blockedUntil != null && blockedUntil > nowMillis) {
            val at = Instant.ofEpochMilli(blockedUntil)
            return "Kia pidió parar: sin peticiones hasta las ${HOUR.withZone(zone).format(at)} del " +
                DAY.withZone(zone).format(at)
        }
        return "Quedan ${status.remaining} peticiones hoy (de ${status.dailyLimit})"
    }

    /** «En esta visita: N peticiones» (#20), o null si no se sabe todavía. */
    fun visitLine(used: Int?): String? = when (used) {
        null -> null
        1 -> "En esta visita: 1 petición"
        else -> "En esta visita: $used peticiones"
    }

    /** Peticiones que quedan hoy, de 0 a 1 (#29): 0 con el bloqueo de Kia o con un tope de 0 o menos. */
    fun remainingFraction(status: BudgetStatus, nowMillis: Long): Float {
        val limit = status.dailyLimit
        if (limit <= 0) return 0f
        return remainingFor(status, nowMillis).toFloat() / limit
    }

    /**
     * Escalón de lo que queda hoy (#29): HIGH con la mitad o más, MEDIUM con un cuarto, LOW con una décima y CRITICAL por
     * debajo o con el bloqueo. Con enteros, para que los límites exactos no dependan del redondeo.
     */
    fun remainingBand(status: BudgetStatus, nowMillis: Long): LevelBand {
        val limit = status.dailyLimit
        if (limit <= 0) return LevelBand.CRITICAL
        val left = remainingFor(status, nowMillis)
        return when {
            left * 2 >= limit && left > 0 -> LevelBand.HIGH
            left * 4 >= limit && left > 0 -> LevelBand.MEDIUM
            left * 10 >= limit && left > 0 -> LevelBand.LOW
            else -> LevelBand.CRITICAL
        }
    }

    private fun remainingFor(status: BudgetStatus, nowMillis: Long): Int {
        val blockedUntil = status.serverBlockedUntilEpochMillis
        if (blockedUntil != null && blockedUntil > nowMillis) return 0
        return status.remaining.coerceIn(0, maxOf(0, status.dailyLimit))
    }

    private val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", SPANISH)
    private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", SPANISH)
}
