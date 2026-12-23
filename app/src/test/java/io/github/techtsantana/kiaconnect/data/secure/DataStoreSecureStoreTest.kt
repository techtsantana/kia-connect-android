package io.github.techtsantana.kiaconnect.data.secure

import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import io.github.techtsantana.kiaconnect.core.secure.AesGcmCipher
import io.github.techtsantana.kiaconnect.core.secure.SecureEntry
import io.github.techtsantana.kiaconnect.core.secure.SoftwareKeyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** [DataStoreSecureStore] sobre un DataStore en memoria y una clave de software (CA5-CA9, CA12). */
class DataStoreSecureStoreTest {

    private val keys = SoftwareKeyProvider()
    private val dataStore = InMemoryPreferencesDataStore()
    private val store = DataStoreSecureStore(dataStore, AesGcmCipher(keys))

    @Test
    fun putThenGetEveryEntry() = runBlocking<Unit> {
        for (entry in SecureEntry.entries) {
            assertTrue(entry.name, store.put(entry, sampleFor(entry)))
        }
        for (entry in SecureEntry.entries) {
            assertEquals(entry.name, sampleFor(entry), store.get(entry))
        }
        val storedNames = dataStore.current.asMap().keys.map { it.name }.toSet()
        assertEquals(SecureEntry.entries.map { it.storageKey }.toSet(), storedNames)
    }

    @Test
    fun storedBytesAreNotPlaintext() = runBlocking<Unit> {
        assertTrue(store.put(SecureEntry.PASSWORD, SAMPLE_1))

        val stored = dataStore.current[byteArrayPreferencesKey(SecureEntry.PASSWORD.storageKey)]

        assertNotNull(stored)
        assertFalse(contains(stored!!, SAMPLE_1.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun missingEntryIsNull() = runBlocking<Unit> {
        assertNull(store.get(SecureEntry.USERNAME))
    }

    @Test
    fun swappedBlobIsRejectedAndRemoved() = runBlocking<Unit> {
        assertTrue(store.put(SecureEntry.PASSWORD, SAMPLE_1))
        val passwordKey = byteArrayPreferencesKey(SecureEntry.PASSWORD.storageKey)
        val tokenKey = byteArrayPreferencesKey(SecureEntry.SESSION_TOKENS.storageKey)
        val blob = dataStore.current[passwordKey]!!
        dataStore.edit { it[tokenKey] = blob }

        assertNull(store.get(SecureEntry.SESSION_TOKENS))

        assertNull(dataStore.current[tokenKey])
        assertEquals(SAMPLE_1, store.get(SecureEntry.PASSWORD))
    }

    @Test
    fun corruptRemovalDoesNotDeleteNewerValue() = runBlocking<Unit> {
        val passwordKey = byteArrayPreferencesKey(SecureEntry.PASSWORD.storageKey)
        dataStore.edit { it[passwordKey] = byteArrayOf(AesGcmCipher.FORMAT_VERSION) + ByteArray(40) }
        dataStore.beforeNextUpdate = { assertTrue(store.put(SecureEntry.PASSWORD, SAMPLE_2)) }

        assertNull(store.get(SecureEntry.PASSWORD))

        assertNull(dataStore.beforeNextUpdate)
        assertEquals(SAMPLE_2, store.get(SecureEntry.PASSWORD))
    }

    @Test
    fun keyUnavailableDoesNotDelete() = runBlocking<Unit> {
        assertTrue(store.put(SecureEntry.PASSWORD, SAMPLE_1))
        val passwordKey = byteArrayPreferencesKey(SecureEntry.PASSWORD.storageKey)
        val before = dataStore.current[passwordKey]!!
        keys.failing = true

        assertNull(store.get(SecureEntry.PASSWORD))
        assertArrayEquals(before, dataStore.current[passwordKey])
        assertFalse(store.put(SecureEntry.USERNAME, SAMPLE_2))
        assertNull(dataStore.current[byteArrayPreferencesKey(SecureEntry.USERNAME.storageKey)])
        assertFalse(store.put(SecureEntry.PASSWORD, SAMPLE_2))
        assertArrayEquals(before, dataStore.current[passwordKey])

        keys.failing = false
        assertEquals(SAMPLE_1, store.get(SecureEntry.PASSWORD))
    }

    @Test
    fun ioErrorsAreValues() = runBlocking<Unit> {
        assertTrue(store.put(SecureEntry.PASSWORD, SAMPLE_1))
        dataStore.failWithIOException = true

        assertNull(store.get(SecureEntry.PASSWORD))
        assertFalse(store.put(SecureEntry.USERNAME, SAMPLE_2))
        assertFalse(store.remove(SecureEntry.PASSWORD))
        assertNull(store.getOrPut(SecureEntry.DEVICE_ID) { UUID.randomUUID().toString() })
        assertFalse(store.clear())
    }

    @Test
    fun clearRemovesEverythingAndKey() = runBlocking<Unit> {
        for (entry in SecureEntry.entries) assertTrue(store.put(entry, sampleFor(entry)))

        assertTrue(store.clear())

        assertTrue(dataStore.current.asMap().isEmpty())
        assertEquals(1, keys.deleteCalls.get())
        assertTrue(store.put(SecureEntry.USERNAME, SAMPLE_2))
        assertEquals(SAMPLE_2, store.get(SecureEntry.USERNAME))
    }

    @Test
    fun clearDeletesKeyEvenIfEditFails() = runBlocking<Unit> {
        assertTrue(store.put(SecureEntry.PASSWORD, SAMPLE_1))
        dataStore.failWithIOException = true

        assertFalse(store.clear())

        assertEquals(1, keys.deleteCalls.get())
    }

    @Test
    fun getOrPutIsAtomic() = runBlocking<Unit> {
        val produced = AtomicInteger()

        val results = (1..32).map {
            async(Dispatchers.Default) {
                store.getOrPut(SecureEntry.DEVICE_ID) {
                    produced.incrementAndGet()
                    UUID.randomUUID().toString()
                }
            }
        }.awaitAll()

        assertEquals(1, produced.get())
        assertNotNull(results[0])
        assertEquals(1, results.toSet().size)
        assertEquals(results[0], store.get(SecureEntry.DEVICE_ID))
    }

    @Test
    fun getOrPutWithoutKeyIsNull() = runBlocking<Unit> {
        keys.failing = true

        assertNull(store.getOrPut(SecureEntry.DEVICE_ID) { UUID.randomUUID().toString() })

        assertTrue(dataStore.current.asMap().isEmpty())
    }

    @Test
    fun entriesAreTheClosedSet() {
        val expected = listOf(
            "username",
            "password",
            "session_tokens",
            "device_id",
            "signing_profile",
            "selected_vehicle",
            "reading_history",
        )
        val actual = SecureEntry.entries.map { it.storageKey }

        assertEquals(expected, actual)
        assertEquals(actual.size, actual.toSet().size)
    }

    @Test
    fun storedEntriesListsPresentBlobsWithoutDecrypting() = runBlocking<Unit> {
        assertEquals(emptySet<SecureEntry>(), store.storedEntries())
        assertTrue(store.put(SecureEntry.USERNAME, SAMPLE_1))
        assertTrue(store.put(SecureEntry.SESSION_TOKENS, SAMPLE_2))
        dataStore.edit { it[byteArrayPreferencesKey("clave_ajena")] = byteArrayOf(1, 2, 3) }
        keys.failing = true

        assertEquals(setOf(SecureEntry.USERNAME, SecureEntry.SESSION_TOKENS), store.storedEntries())
        assertNull(store.get(SecureEntry.SESSION_TOKENS))
    }

    @Test
    fun storedEntriesIoErrorIsNull() = runBlocking<Unit> {
        assertTrue(store.put(SecureEntry.USERNAME, SAMPLE_1))
        dataStore.failWithIOException = true

        assertNull(store.storedEntries())
    }

    private fun sampleFor(entry: SecureEntry): String = "valor-de-prueba-${entry.ordinal}"

    private fun contains(haystack: ByteArray, needle: ByteArray): Boolean =
        (0..haystack.size - needle.size).any { start ->
            needle.indices.all { haystack[start + it] == needle[it] }
        }

    private companion object {
        const val SAMPLE_1 = "valor-de-prueba-1"
        const val SAMPLE_2 = "valor-de-prueba-2"
    }
}
