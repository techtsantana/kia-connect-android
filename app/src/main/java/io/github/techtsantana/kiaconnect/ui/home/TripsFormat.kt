package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DailyDrivingStats
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriodStats
import io.github.techtsantana.kiaconnect.core.api.Trip
import io.github.techtsantana.kiaconnect.core.api.TripSummary
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Textos de viajes y estadísticas (#9). Kotlin puro. Las unidades no están verificadas contra Kia (H2 de #7): se
 * muestran tal cual llegan, marcadas con «(unidad sin verificar)», sin convertir. Los títulos de los bloques no llevan
 * horas ni fechas (S7): van en las filas.
 */
object TripsFormat {

    /** "yyyyMMdd" o "d"/"dd" dentro de [month]; otra forma, u otro mes → null. Nunca lanza. */
    fun dayOf(value: String?, month: YearMonth): LocalDate? {
        val text = value?.trim() ?: return null
        if (text.isEmpty() || !text.all { it in '0'..'9' }) return null
        return when (text.length) {
            COMPACT_DATE -> {
                val year = text.substring(0, 4).toIntOrNull()
                val monthValue = text.substring(4, 6).toIntOrNull()
                val day = text.substring(6, 8).toIntOrNull()
                if (year == month.year && monthValue == month.monthValue && day != null && month.isValidDay(day)) {
                    month.atDay(day)
                } else {
                    null
                }
            }
            1, 2 -> text.toIntOrNull()?.takeIf { month.isValidDay(it) }?.let(month::atDay)
            else -> null
        }
    }

    /** Totales de un mes, un día o un viaje; null → sin filas. */
    fun summary(summary: TripSummary?): List<InfoRow> {
        if (summary == null) return emptyList()
        return listOf(
            InfoRow("Tiempo de conducción", unit(summary.driveTime, "min")),
            InfoRow("Tiempo al ralentí", unit(summary.idleTime, "min")),
            InfoRow("Distancia", unit(summary.distance, "km")),
            InfoRow("Velocidad media", unit(summary.averageSpeed, "km/h")),
            InfoRow("Velocidad máxima", unit(summary.maxSpeed, "km/h")),
        )
    }

    /** Un viaje: la hora ("HHmmss" → "HH:mm"; otra forma, tal cual) y sus totales. */
    fun trip(trip: Trip): InfoBlock =
        InfoBlock("Viaje", listOf(InfoRow("Hora", time(trip.time))) + summary(trip.summary))

    /** Un bloque por entrada de `drivingInfo` y otro por día de `drivingInfoDetail`. */
    fun history(history: DrivingHistory): List<InfoBlock> =
        history.periods.map(::periodBlock) + history.daily.map(::dayBlock)

    /** Etiqueta de un día: «05/01/2020». */
    fun dayLabel(day: LocalDate): String = day.format(DAY_FORMAT)

    private fun periodBlock(stats: DrivingPeriodStats): InfoBlock = InfoBlock(
        "Resumen del periodo",
        listOf(
            InfoRow("Periodo", stats.drivingPeriod?.let { "código $it" } ?: StatusFormat.NO_READING),
            InfoRow("Consumo total", unit(stats.totalConsumed, null)),
            InfoRow("Energía regenerada", unit(stats.regenerated, null)),
            InfoRow("Distancia", unit(stats.distance, "km")),
        ),
    )

    private fun dayBlock(stats: DailyDrivingStats): InfoBlock = InfoBlock(
        "Día",
        listOf(
            InfoRow("Fecha", stats.date?.let(::dayLabel) ?: StatusFormat.NO_READING),
            InfoRow("Consumo total", unit(stats.totalConsumed, null)),
            InfoRow("Motor", unit(stats.engineConsumption, null)),
            InfoRow("Clima", unit(stats.climateConsumption, null)),
            InfoRow("Electrónica", unit(stats.electronicsConsumption, null)),
            InfoRow("Cuidado de la batería", unit(stats.batteryCareConsumption, null)),
            InfoRow("Energía regenerada", unit(stats.regenerated, null)),
            InfoRow("Distancia", unit(stats.distance, "km")),
        ),
    )

    /** Hora de un viaje: "HHmmss" o "HHmm" → "HH:mm"; otra forma, tal cual (recortada); vacía → sin lectura. */
    internal fun time(value: String?): String {
        val text = value?.trim()?.filterNot { it.isISOControl() } ?: return StatusFormat.NO_READING
        if (text.isEmpty()) return StatusFormat.NO_READING
        if ((text.length == 6 || text.length == 4) && text.all { it in '0'..'9' }) {
            return "${text.substring(0, 2)}:${text.substring(2, 4)}"
        }
        return text.take(MAX_FREE_TEXT)
    }

    /** «120 min (unidad sin verificar)»; sin unidad supuesta, «4.500 (unidad sin verificar)». */
    private fun unit(value: Double?, assumed: String?): String {
        if (value == null) return StatusFormat.NO_READING
        return if (assumed == null) "${number(value)} $UNVERIFIED" else "${number(value)} $assumed $UNVERIFIED"
    }

    private const val COMPACT_DATE = 8
    private const val MAX_FREE_TEXT = 16
    private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", SPANISH)
}
