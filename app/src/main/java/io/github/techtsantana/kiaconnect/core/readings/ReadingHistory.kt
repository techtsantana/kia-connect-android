package io.github.techtsantana.kiaconnect.core.readings

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Lo que se guarda de un día (#38, ADR-0013): cuatro datos del coche y el día, en la zona del móvil. Nunca ubicación,
 * viajes, VIN ni JSON. `toString` sin valores ni fecha.
 */
class SavedReading(
    val day: LocalDate,
    val fuelPercent: Int?,
    val range: Double?,
    val rangeUnit: DistanceUnit?,
    val odometerKm: Double?,
    val battery12vPercent: Int?,
) {
    /** Los mismos cuatro datos; el día no cuenta. */
    internal fun sameData(other: SavedReading): Boolean =
        fuelPercent == other.fuelPercent && range == other.range && rangeUnit == other.rangeUnit &&
            odometerKm == other.odometerKm && battery12vPercent == other.battery12vPercent

    internal fun onDay(newDay: LocalDate): SavedReading =
        if (newDay == day) this else SavedReading(newDay, fuelPercent, range, rangeUnit, odometerKm, battery12vPercent)

    override fun toString(): String = "SavedReading(<redactado>)"
}

/** Lectura candidata, con la hora del dato del coche. `toString` sin valores. */
class NewReading(val at: Instant, val reading: SavedReading) {
    override fun toString(): String = "NewReading(<redactado>)"
}

/** UNDECIDED: aún no se ha contestado a la pregunta de Inicio, y no hay nada guardado. */
enum class SavingMode { UNDECIDED, ON, OFF }

/**
 * El historial de una cuenta y un coche. [readings]: por día ascendente, sin días repetidos. [lastAt]: hora de la más
 * reciente, la única que se guarda (null si y solo si no hay ninguna). [expirySeen]: día en que se vio algo caducado por
 * primera vez, o null. `toString` sin valores ni fechas.
 */
class ReadingHistory(
    val mode: SavingMode,
    val readings: List<SavedReading>,
    val lastAt: Instant?,
    val expirySeen: LocalDate?,
) {
    override fun toString(): String = "ReadingHistory(mode=$mode, readings=${readings.size})"
}

/** Lo que ve la interfaz del historial. */
sealed interface HistoryView {
    /** Hay algo guardado que ahora no se puede leer o no se entiende. */
    data object Unreadable : HistoryView

    /** Hay un historial de otro coche o de otra cuenta y no se ha podido borrar. Sin ningún dato suyo. */
    data object NotErased : HistoryView

    /**
     * [readings]: solo las vigentes. [lastAt]: null si no hay ninguna vigente. [expiring]: cuántas están ocultas por
     * caducadas y siguen en disco.
     */
    class Available(
        val mode: SavingMode,
        val readings: List<SavedReading>,
        val lastAt: Instant?,
        val expiring: Int,
    ) : HistoryView {
        override fun toString(): String = "Available(mode=$mode, readings=${readings.size})"
    }
}

/**
 * Qué se guarda, durante cuánto y cómo se junta (#38). Puro. Ninguna función lanza, sea cual sea el estado: los rangos se
 * comprueban antes de convertir fechas o redondear.
 */
object ReadingRules {
    const val MAX_AGE_DAYS = 365L

    /** Solo seguridad; en uso normal son unas 366. */
    const val MAX_ROWS = 400

    /** Tolerancia con el reloj del móvil, por si Kia mandara la hora local en vez de UTC. */
    const val MAX_FUTURE_MILLIS = 3 * 60 * 60_000L

    /** Precaución contra un centinela numérico grande; no es un dato de Kia. */
    const val MAX_ODOMETER_KM = 1_500_000.0
    const val MAX_RANGE = 4094.0
    val MIN_AT: Instant = Instant.parse("2015-01-01T00:00:00Z")

    /**
     * La lectura que se guardaría de [status], o null si no se guarda: sin hora del dato, de antes de [MIN_AT], de más de
     * [MAX_FUTURE_MILLIS] por delante del móvil o sin ninguno de los cuatro datos. La hora es siempre la del coche, nunca
     * la de la lectura.
     */
    fun of(status: VehicleStatus, nowMillis: Long, zone: ZoneId): NewReading? {
        val updatedAt = status.updatedAt ?: return null
        if (updatedAt.isBefore(MIN_AT)) return null
        if (updatedAt.isAfter(Instant.ofEpochMilli(nowMillis).plusMillis(MAX_FUTURE_MILLIS))) return null
        val at = Instant.ofEpochSecond(updatedAt.epochSecond)

        val unit = status.range.unit
        val range = status.range.total?.takeIf { unit != null && isRange(it) }?.let(::oneDecimal)
        val reading = SavedReading(
            day = at.atZone(zone).toLocalDate(),
            fuelPercent = status.fuel.levelPercent?.takeIf(::isPercent),
            range = range,
            rangeUnit = if (range == null) null else unit,
            // Se vuelve a mirar tras redondear: 0,04 km pasaría a 0.
            odometerKm = status.odometerKm?.takeIf(::isOdometer)?.let(::oneDecimal)?.takeIf(::isOdometer),
            battery12vPercent = status.battery12v.percent?.takeIf(::isPercent),
        )
        return if (hasData(reading)) NewReading(at, reading) else null
    }

    /**
     * Una lectura por día: la última sustituye entera a la anterior de ese día. Más antigua que la última guardada, se
     * ignora; con la misma hora y los mismos datos, devuelve la misma instancia (no hay nada que escribir). El día nunca
     * retrocede, aunque cambie la zona del móvil.
     */
    fun add(history: ReadingHistory, new: NewReading): ReadingHistory {
        val last = history.readings.lastOrNull()
        val lastAt = history.lastAt
        if (last == null || lastAt == null) {
            return ReadingHistory(history.mode, listOf(new.reading), new.at, history.expirySeen)
        }
        if (new.at.isBefore(lastAt)) return history
        val rows = if (new.at == lastAt) {
            if (last.sameData(new.reading)) return history
            history.readings.dropLast(1) + new.reading.onDay(last.day)
        } else {
            val day = if (new.reading.day.isAfter(last.day)) new.reading.day else last.day
            val before = if (day == last.day) history.readings.dropLast(1) else history.readings
            before + new.reading.onDay(day)
        }
        return ReadingHistory(history.mode, rows.takeLast(MAX_ROWS), new.at, history.expirySeen)
    }

    /**
     * Borra lo caducado (de antes de `today` − [MAX_AGE_DAYS]) en dos tiempos: la primera vez solo apunta el día, y se
     * borra al pasar por aquí **otro día posterior**. Así, un reloj adelantado y corregido el mismo día no borra nada. Sin
     * cambios, devuelve la misma instancia.
     */
    fun expire(history: ReadingHistory, today: LocalDate): ReadingHistory {
        val seen = history.expirySeen
        if (seen == today) return history
        if (seen == null || seen.isAfter(today)) {
            val next = if (history.readings.any { isExpired(it, today) }) today else null
            return if (next == seen) history else ReadingHistory(history.mode, history.readings, history.lastAt, next)
        }
        val kept = history.readings.filterNot { isExpired(it, seen) }
        val next = if (kept.any { isExpired(it, today) }) today else null
        return ReadingHistory(history.mode, kept, if (kept.isEmpty()) null else history.lastAt, next)
    }

    /** Lo que se enseña hoy: lo caducado queda oculto aunque siga en disco. */
    fun view(history: ReadingHistory, today: LocalDate): HistoryView.Available {
        val visible = history.readings.filterNot { isExpired(it, today) }
        val lastAt = if (visible.isEmpty()) null else history.lastAt
        return HistoryView.Available(history.mode, visible, lastAt, history.readings.size - visible.size)
    }

    internal fun isPercent(value: Int): Boolean = value in 0..100

    internal fun isRange(value: Double): Boolean = value.isFinite() && value >= 0.0 && value <= MAX_RANGE

    internal fun isOdometer(value: Double): Boolean = value.isFinite() && value > 0.0 && value <= MAX_ODOMETER_KM

    internal fun hasData(reading: SavedReading): Boolean =
        reading.fuelPercent != null || reading.range != null || reading.odometerKm != null || reading.battery12vPercent != null

    /** Los días se restan como número: `LocalDate.minusDays` lanza cerca de `LocalDate.MIN`. */
    private fun isExpired(reading: SavedReading, on: LocalDate): Boolean =
        reading.day.toEpochDay() < on.toEpochDay() - MAX_AGE_DAYS

    private fun oneDecimal(value: Double): Double = Math.round(value * 10) / 10.0
}
