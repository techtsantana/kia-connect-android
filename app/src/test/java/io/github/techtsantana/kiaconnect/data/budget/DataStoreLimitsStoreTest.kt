package io.github.techtsantana.kiaconnect.data.budget

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.techtsantana.kiaconnect.core.budget.LimitsState
import io.github.techtsantana.kiaconnect.data.secure.InMemoryPreferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** CA11-CA12 del plan de #7. */
class DataStoreLimitsStoreTest {

    private val dataStore = InMemoryPreferencesDataStore()
    private val store = DataStoreLimitsStore(dataStore)

    private val full = LimitsState(
        budgetDay = LocalDate.of(2026, 12, 18),
        used = 42,
        dailyLimit = 120,
        serverBlockedUntilEpochMillis = 1_800_000_000_000L,
        forcedDay = LocalDate.of(2026, 12, 17),
        forcedCount = 1,
        lastForcedAtEpochMillis = 1_799_000_000_000L,
        loginFailures = 2,
        loginLockedUntilEpochMillis = 1_798_000_000_000L,
    )

    // --- CA11 ---------------------------------------------------------------------------------------------

    @Test
    fun roundTripUsesContractKeys() = runBlocking<Unit> {
        assertEquals(Unit, store.update { full to Unit })

        val saved: Map<String, Any> = dataStore.current.asMap().entries.associate { (key, value) -> key.name to value }
        assertEquals(
            mapOf(
                "v" to 1,
                "budget_day" to "2026-12-18",
                "budget_used" to 42,
                "budget_limit" to 120,
                "server_blocked_until" to 1_800_000_000_000L,
                "forced_day" to "2026-12-17",
                "forced_count" to 1,
                "last_forced_at" to 1_799_000_000_000L,
                "login_failures" to 2,
                "login_locked_until" to 1_798_000_000_000L,
            ),
            saved,
        )
        assertEquals(full, store.read())

        // Los null no se escriben.
        store.update { LimitsState.DEFAULT.copy(loginFailures = 1) to Unit }
        val names = dataStore.current.asMap().keys.map { it.name }.toSet()
        assertEquals(setOf("v", "budget_limit", "login_failures"), names)
        assertEquals(LimitsState.DEFAULT.copy(loginFailures = 1), store.read())
    }

    @Test
    fun emptyIsDefault() = runBlocking<Unit> {
        val state = store.read()

        assertEquals(LimitsState.DEFAULT, state)
        assertFalse(state!!.corrupt)
        // Una transacción que no cambia nada no escribe.
        store.update { it to Unit }
        assertTrue(dataStore.current.asMap().isEmpty())
    }

    @Test
    fun invalidIsCorrupt() = runBlocking<Unit> {
        val valid = arrayOf<Preferences.Pair<*>>(
            LimitsCodec.V to 1,
            LimitsCodec.BUDGET_DAY to "2026-12-18",
            LimitsCodec.BUDGET_USED to 3,
        )
        assertFalse(readFrom(preferencesOf(*valid))!!.corrupt)

        val cases: List<Preferences> = listOf(
            preferencesOf(LimitsCodec.V to 2, LimitsCodec.BUDGET_DAY to "2026-12-18", LimitsCodec.BUDGET_USED to 3),
            preferencesOf(LimitsCodec.BUDGET_DAY to "2026-12-18", LimitsCodec.BUDGET_USED to 3),
            preferencesOf(*valid, LimitsCodec.BUDGET_LIMIT to 151),
            preferencesOf(*valid, LimitsCodec.BUDGET_LIMIT to 49),
            preferencesOf(LimitsCodec.V to 1, LimitsCodec.BUDGET_DAY to "18/12/2026", LimitsCodec.BUDGET_USED to 3),
            preferencesOf(LimitsCodec.V to 1, LimitsCodec.FORCED_DAY to "no-es-un-dia"),
            preferencesOf(LimitsCodec.V to 1, LimitsCodec.BUDGET_USED to 3),
            preferencesOf(*valid, LimitsCodec.CORRUPT to true),
            preferencesOf(LimitsCodec.CORRUPT to true),
            preferencesOf(*valid, LimitsCodec.LOGIN_FAILURES to -1),
            preferencesOf(LimitsCodec.V to 1, LimitsCodec.BUDGET_DAY to "2026-12-18", LimitsCodec.BUDGET_USED to -5),
            preferencesOf(stringPreferencesKey("v") to "1"),
            preferencesOf(*valid, stringPreferencesKey("forced_count") to "x"),
            preferencesOf(*valid, intPreferencesKey("server_blocked_until") to 7),
        )
        for ((index, prefs) in cases.withIndex()) {
            val state = readFrom(prefs)
            assertTrue("caso n.º $index", state!!.corrupt)
        }
    }

    // --- CA12 ---------------------------------------------------------------------------------------------

    @Test
    fun ioFailureIsNull() = runBlocking<Unit> {
        dataStore.failWithIOException = true

        assertNull(store.read())
        assertNull(store.update { it.copy(used = 1) to Unit })

        dataStore.failWithIOException = false
        assertEquals(LimitsState.DEFAULT, store.read())
    }

    @Test
    fun concurrentUpdatesAreAtomic() = runBlocking<Unit> {
        val day = LocalDate.of(2026, 12, 18)
        dataStore.beforeNextUpdate = { store.update { it.copy(budgetDay = day, used = it.used + 1) to Unit } }

        val results = (1..20).map { _ ->
            async(Dispatchers.Default) { store.update { s -> s.copy(budgetDay = day, used = s.used + 1) to s.used + 1 } }
        }.awaitAll()

        assertEquals(21, store.read()!!.used)
        // Cada transacción vio un valor distinto: ninguna suma se perdió.
        assertEquals(20, results.filterNotNull().toSet().size)
    }

    private suspend fun readFrom(prefs: Preferences): LimitsState? =
        DataStoreLimitsStore(InMemoryPreferencesDataStore(prefs)).read()

    @Test
    fun encodeReplacesEverything() = runBlocking<Unit> {
        val other = InMemoryPreferencesDataStore(preferencesOf(LimitsCodec.V to 1, stringPreferencesKey("ajena") to "x"))
        val otherStore = DataStoreLimitsStore(other)

        otherStore.update { full to Unit }

        assertFalse(other.current.asMap().keys.any { it.name == "ajena" })
        assertEquals(full, otherStore.read())
    }
}
