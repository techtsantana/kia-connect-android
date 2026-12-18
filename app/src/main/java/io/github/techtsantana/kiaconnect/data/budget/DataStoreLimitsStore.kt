package io.github.techtsantana.kiaconnect.data.budget

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.techtsantana.kiaconnect.core.budget.LimitsState
import io.github.techtsantana.kiaconnect.core.budget.LimitsStore
import io.github.techtsantana.kiaconnect.core.budget.RequestBudget
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * [LimitsStore] sobre Preferences DataStore **sin cifrar** (fichero `request_limits`, ADR-0005): solo contadores y
 * marcas de tiempo, nada del coche ni de la cuenta.
 *
 * Sin `android.*`: se prueba en JVM con un DataStore en memoria. Solo se captura `IOException`; nunca `Exception` ni
 * `Throwable`, que se tragarían la cancelación de la corrutina. Ninguna excepción se guarda ni se imprime.
 */
class DataStoreLimitsStore(private val dataStore: DataStore<Preferences>) : LimitsStore {

    override suspend fun read(): LimitsState? = try {
        LimitsCodec.decode(dataStore.data.first())
    } catch (e: IOException) {
        null
    }

    override suspend fun <T : Any> update(transform: (LimitsState) -> Pair<LimitsState, T>): T? {
        var result: T? = null
        return try {
            dataStore.edit { prefs ->
                val current = LimitsCodec.decode(prefs)
                val (next, value) = transform(current)
                result = value
                if (next != current) LimitsCodec.encode(next, prefs)
            }
            result
        } catch (e: IOException) {
            null
        }
    }
}

/**
 * Formato v1 de `request_limits` (Contrato del plan de #7). Cambiar una clave o su sentido exige subir [VERSION].
 *
 * Decodificación: vacío → [LimitsState.DEFAULT]. Es `corrupt` si: `corrupt` es true; `v` presente y distinto de 1, o
 * ausente con otras claves; una clave con otro tipo; un día que no se parsea; `budget_used` sin `budget_day`; un entero
 * negativo; `budget_limit` fuera de 50..150. La codificación escribe siempre `v = 1` y omite los valores null.
 */
internal object LimitsCodec {
    const val VERSION = 1

    val V = intPreferencesKey("v")
    val BUDGET_DAY = stringPreferencesKey("budget_day")
    val BUDGET_USED = intPreferencesKey("budget_used")
    val BUDGET_LIMIT = intPreferencesKey("budget_limit")
    val SERVER_BLOCKED_UNTIL = longPreferencesKey("server_blocked_until")
    val FORCED_DAY = stringPreferencesKey("forced_day")
    val FORCED_COUNT = intPreferencesKey("forced_count")
    val LAST_FORCED_AT = longPreferencesKey("last_forced_at")
    val LOGIN_FAILURES = intPreferencesKey("login_failures")
    val LOGIN_LOCKED_UNTIL = longPreferencesKey("login_locked_until")

    /** Solo lo escribe el `corruptionHandler` de [LimitsStoreFactory]. */
    val CORRUPT = booleanPreferencesKey("corrupt")

    fun decode(prefs: Preferences): LimitsState {
        val values: Map<String, Any> = prefs.asMap().entries.associate { (key, value) -> key.name to value }
        if (values.isEmpty()) return LimitsState.DEFAULT
        val reader = Reader(values)

        val corruptFlag = reader.boolean(CORRUPT.name)
        val version = reader.int(V.name)
        val budgetDay = reader.day(BUDGET_DAY.name)
        val used = reader.count(BUDGET_USED.name)
        val limit = reader.count(BUDGET_LIMIT.name)
        val blockedUntil = reader.long(SERVER_BLOCKED_UNTIL.name)
        val forcedDay = reader.day(FORCED_DAY.name)
        val forcedCount = reader.count(FORCED_COUNT.name)
        val lastForcedAt = reader.long(LAST_FORCED_AT.name)
        val loginFailures = reader.count(LOGIN_FAILURES.name)
        val loginLockedUntil = reader.long(LOGIN_LOCKED_UNTIL.name)

        val corrupt = reader.bad ||
            corruptFlag == true ||
            version != VERSION ||
            (used != null && budgetDay == null) ||
            (limit != null && limit !in RequestBudget.MIN_DAILY_LIMIT..RequestBudget.MAX_DAILY_LIMIT)
        if (corrupt) return LimitsState.DEFAULT.copy(corrupt = true)

        return LimitsState(
            budgetDay = budgetDay,
            used = used ?: 0,
            dailyLimit = limit ?: RequestBudget.DEFAULT_DAILY_LIMIT,
            serverBlockedUntilEpochMillis = blockedUntil,
            forcedDay = forcedDay,
            forcedCount = forcedCount ?: 0,
            lastForcedAtEpochMillis = lastForcedAt,
            loginFailures = loginFailures ?: 0,
            loginLockedUntilEpochMillis = loginLockedUntil,
        )
    }

    /** Sustituye todo el contenido de [prefs] por [state]. */
    fun encode(state: LimitsState, prefs: MutablePreferences) {
        prefs.clear()
        prefs[V] = VERSION
        state.budgetDay?.let {
            prefs[BUDGET_DAY] = it.toString()
            prefs[BUDGET_USED] = state.used
        }
        prefs[BUDGET_LIMIT] = state.dailyLimit
        state.serverBlockedUntilEpochMillis?.let { prefs[SERVER_BLOCKED_UNTIL] = it }
        state.forcedDay?.let {
            prefs[FORCED_DAY] = it.toString()
            prefs[FORCED_COUNT] = state.forcedCount
        }
        state.lastForcedAtEpochMillis?.let { prefs[LAST_FORCED_AT] = it }
        prefs[LOGIN_FAILURES] = state.loginFailures
        state.loginLockedUntilEpochMillis?.let { prefs[LOGIN_LOCKED_UNTIL] = it }
    }

    /** Lee valores por nombre con casts seguros; un tipo inesperado o un valor imposible marca [bad]. */
    private class Reader(private val values: Map<String, Any>) {
        var bad = false
            private set

        fun boolean(name: String): Boolean? = typed(name) { it as? Boolean }

        fun int(name: String): Int? = typed(name) { it as? Int }

        fun long(name: String): Long? = typed(name) { it as? Long }

        /** Entero ≥ 0. */
        fun count(name: String): Int? {
            val value = int(name) ?: return null
            if (value < 0) bad = true
            return value
        }

        /** Día ISO `yyyy-MM-dd`. */
        fun day(name: String): LocalDate? {
            val text = typed(name) { it as? String } ?: return null
            return try {
                LocalDate.parse(text)
            } catch (e: DateTimeParseException) {
                // Sin guardar la excepción: su mensaje lleva el texto leído.
                bad = true
                null
            }
        }

        private fun <T> typed(name: String, cast: (Any) -> T?): T? {
            val raw = values[name] ?: return null
            val value = cast(raw)
            if (value == null) bad = true
            return value
        }
    }
}
