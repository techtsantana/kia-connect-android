package io.github.techtsantana.kiaconnect.core.readings

import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.HistoryEdit
import io.github.techtsantana.kiaconnect.core.auth.HistorySlot
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.core.read.VehicleReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * El único que guarda lecturas (#38, ADR-0013): envuelve las dos lecturas del estado y, solo con el historial activado,
 * guarda lo que diga [ReadingRules]. El resultado de la lectura no cambia nunca, falle lo que falle al guardar.
 *
 * El ticket de la sesión se pide **antes** de la petición: si mientras tanto se activa, apaga o borra el historial, se
 * cambia de coche o de usuario o se cierra la sesión, esa lectura no se guarda.
 *
 * Un historial de otra cuenta o de otro coche cuenta como ausente. Uno que no se puede leer no se sobrescribe: solo se
 * borra si se pide. Las funciones que se pasan a la sesión no lanzan.
 */
class ReadingRecorder(
    private val reader: VehicleReader,
    private val session: SessionManager,
    private val clock: () -> Long,
    private val zone: () -> ZoneId,
) {
    suspend fun cachedStatus(vehicle: Vehicle): ReadResult<VehicleStatus> =
        recording(vehicle) { reader.cachedStatus(vehicle) }

    suspend fun forceRefresh(vehicle: Vehicle): ReadResult<VehicleStatus> =
        recording(vehicle) { reader.forceRefresh(vehicle) }

    /** Lo guardado, sin peticiones. También es cuando se borra lo caducado y lo ajeno. */
    suspend fun history(vehicle: Vehicle): HistoryView {
        // Antes de leer (N4): una consulta que acabe tarde no puede tocar el historial de otro coche.
        val ticket = session.historyTicket()
        val slot = session.readingHistory(vehicle.vehicleId) ?: return HistoryView.Unreadable
        val today = today()
        return when (val found = find(slot)) {
            Found.Unreadable -> HistoryView.Unreadable
            Found.Absent -> NOTHING
            Found.Foreign -> {
                val erased = session.updateReadingHistory(ticket, vehicle.vehicleId) {
                    when (find(it)) {
                        Found.Foreign -> HistoryEdit.Remove
                        Found.Unreadable -> HistoryEdit.Reject
                        Found.Absent, is Found.Own -> HistoryEdit.Keep
                    }
                }
                // Con otro ticket no ha fallado: el historial ha cambiado mientras tanto y esta consulta ya no vale.
                if (erased || session.historyTicket() != ticket) NOTHING else HistoryView.NotErased
            }
            is Found.Own -> {
                val trimmed = ReadingRules.expire(found.history, today)
                val saved = trimmed !== found.history && session.updateReadingHistory(ticket, vehicle.vehicleId) { now ->
                    editOwn(now) { ReadingRules.expire(it, today) }
                }
                // Si no se ha podido guardar, lo caducado sigue en disco: oculto, pero contado.
                ReadingRules.view(if (saved) trimmed else found.history, today)
            }
        }
    }

    /** Empieza con la siguiente lectura que se pida: activar también invalida las que estén en marcha. */
    suspend fun turnOn(vehicle: Vehicle): Boolean = session.resetReadingHistory(vehicle.vehicleId) { slot ->
        when (val found = find(slot)) {
            Found.Unreadable -> HistoryEdit.Reject
            Found.Absent, Found.Foreign -> put(slot, empty(SavingMode.ON))
            is Found.Own -> put(slot, found.history.withMode(SavingMode.ON))
        }
    }

    /** Sin [erase], conserva lo guardado; si falla la escritura, sigue activado y no se borra nada. */
    suspend fun turnOff(vehicle: Vehicle, erase: Boolean): Boolean = session.resetReadingHistory(vehicle.vehicleId) { slot ->
        when (val found = find(slot)) {
            Found.Unreadable -> if (erase) HistoryEdit.Remove else HistoryEdit.Reject
            Found.Absent, Found.Foreign -> put(slot, empty(SavingMode.OFF), removeIfFails = erase)
            is Found.Own -> {
                val next = if (erase) empty(SavingMode.OFF) else found.history.withMode(SavingMode.OFF)
                put(slot, next, removeIfFails = erase)
            }
        }
    }

    /** «Borrar historial»: vacía sin cambiar el modo. */
    suspend fun clear(vehicle: Vehicle): Boolean = session.resetReadingHistory(vehicle.vehicleId) { slot ->
        when (val found = find(slot)) {
            Found.Unreadable, Found.Absent, Found.Foreign -> HistoryEdit.Remove
            is Found.Own -> put(slot, empty(found.history.mode), removeIfFails = true)
        }
    }

    private suspend fun recording(
        vehicle: Vehicle,
        read: suspend () -> ReadResult<VehicleStatus>,
    ): ReadResult<VehicleStatus> {
        val ticket = session.historyTicket()
        val result = read()
        if (result is ReadResult.Success) save(ticket, vehicle, result.value)
        return result
    }

    private suspend fun save(ticket: Long, vehicle: Vehicle, status: VehicleStatus) {
        val new = ReadingRules.of(status, clock(), zone()) ?: return
        val today = today()
        session.updateReadingHistory(ticket, vehicle.vehicleId) { slot ->
            editOwn(slot) { history ->
                if (history.mode == SavingMode.ON) ReadingRules.add(ReadingRules.expire(history, today), new) else history
            }
        }
    }

    /** Escribe solo si el historial es propio y [change] devuelve otra instancia. */
    private fun editOwn(slot: HistorySlot?, change: (ReadingHistory) -> ReadingHistory): HistoryEdit {
        val found = find(slot) as? Found.Own ?: return HistoryEdit.Keep
        val next = change(found.history)
        return if (next === found.history) HistoryEdit.Keep else put(slot, next)
    }

    private fun put(slot: HistorySlot?, history: ReadingHistory, removeIfFails: Boolean = false): HistoryEdit =
        if (slot == null) {
            HistoryEdit.Reject
        } else {
            HistoryEdit.Put(ReadingHistoryCodec.encode(slot.owner, history), removeIfFails)
        }

    private sealed interface Found {
        /** Hay algo que no se puede leer o no se entiende, o no se sabe si lo hay. */
        data object Unreadable : Found
        data object Absent : Found

        /** De otra cuenta o de otro coche. */
        data object Foreign : Found
        class Own(val history: ReadingHistory) : Found
    }

    private fun find(slot: HistorySlot?): Found {
        if (slot == null) return Found.Unreadable
        val text = slot.text ?: return Found.Absent
        val stored = ReadingHistoryCodec.decode(text) ?: return Found.Unreadable
        return if (stored.owner == slot.owner) Found.Own(stored.history) else Found.Foreign
    }

    private fun today(): LocalDate = Instant.ofEpochMilli(clock()).atZone(zone()).toLocalDate()

    private fun ReadingHistory.withMode(mode: SavingMode) = ReadingHistory(mode, readings, lastAt, expirySeen)

    private companion object {
        val NOTHING = HistoryView.Available(SavingMode.UNDECIDED, emptyList(), null, 0)

        fun empty(mode: SavingMode) = ReadingHistory(mode, emptyList(), null, null)
    }
}
