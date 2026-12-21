package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Línea del presupuesto de peticiones (#9) para «Resumen» y «Ajustes». Kotlin puro; lectura local, sin peticiones. */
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

    private val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", SPANISH)
    private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", SPANISH)
}
