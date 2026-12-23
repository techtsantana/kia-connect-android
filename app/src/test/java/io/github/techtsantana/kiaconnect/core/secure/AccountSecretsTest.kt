package io.github.techtsantana.kiaconnect.core.secure

import io.github.techtsantana.kiaconnect.data.secure.DataStoreSecureStore
import io.github.techtsantana.kiaconnect.data.secure.InMemoryPreferencesDataStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/** Política de la cuenta sobre un almacén real en memoria (CA10, CA11; P7). */
class AccountSecretsTest {

    private val keys = SoftwareKeyProvider()
    private val dataStore = InMemoryPreferencesDataStore()
    private val store = DataStoreSecureStore(dataStore, AesGcmCipher(keys))
    private val account = AccountSecrets(store)

    @Test
    fun passwordNotStoredByDefault() = runBlocking<Unit> {
        assertTrue(account.saveLogin(SAMPLE_USER, SAMPLE_1, rememberPassword = false))

        assertEquals(SAMPLE_USER, account.username())
        assertNull(account.rememberedPassword())
        assertNull(store.get(SecureEntry.PASSWORD))
    }

    @Test
    fun rememberStoresPassword() = runBlocking<Unit> {
        assertTrue(account.saveLogin(SAMPLE_USER, SAMPLE_1, rememberPassword = true))

        assertEquals(SAMPLE_USER, account.username())
        assertEquals(SAMPLE_1, account.rememberedPassword())
    }

    @Test
    fun uncheckingRememberDeletesPassword() = runBlocking<Unit> {
        assertTrue(account.saveLogin(SAMPLE_USER, SAMPLE_1, rememberPassword = true))

        assertTrue(account.saveLogin(SAMPLE_USER, SAMPLE_1, rememberPassword = false))

        assertNull(account.rememberedPassword())
        assertEquals(SAMPLE_USER, account.username())
    }

    @Test
    fun forgetPasswordKeepsTheRest() = runBlocking<Unit> {
        assertTrue(account.saveLogin(SAMPLE_USER, SAMPLE_1, rememberPassword = true))
        assertTrue(account.saveSigningProfile(SAMPLE_PROFILE))

        assertTrue(account.forgetPassword())

        assertNull(account.rememberedPassword())
        assertEquals(SAMPLE_USER, account.username())
        assertEquals(SAMPLE_PROFILE, account.signingProfile())
    }

    @Test
    fun logoutClearsEverything() = runBlocking<Unit> {
        assertTrue(account.saveLogin(SAMPLE_USER, SAMPLE_1, rememberPassword = true))
        assertTrue(account.saveSigningProfile(SAMPLE_PROFILE))
        assertNotNull(account.deviceId())
        assertTrue(account.saveSessionTokens(SAMPLE_2))
        assertTrue(account.saveSelectedVehicle(SAMPLE_1))
        assertTrue(account.saveReadingHistory(SAMPLE_2))
        assertEquals(SecureEntry.entries.toSet(), account.storedEntries())

        assertTrue(account.logout())

        assertNull(account.username())
        assertNull(account.rememberedPassword())
        assertNull(account.signingProfile())
        for (entry in SecureEntry.entries) assertNull(entry.name, store.get(entry))
        assertTrue(dataStore.current.asMap().isEmpty())
        assertEquals(emptySet<SecureEntry>(), account.storedEntries())
        assertEquals(1, keys.deleteCalls.get())
    }

    @Test
    fun saveDeviceIdOverridesRandom() = runBlocking<Unit> {
        assertNotNull(account.deviceId())

        assertTrue(account.saveDeviceId(SERVER_DEVICE_ID))

        assertEquals(SERVER_DEVICE_ID, account.deviceId())
    }

    @Test
    fun sessionTokensRoundTrip() = runBlocking<Unit> {
        assertNull(account.sessionTokens())

        assertTrue(account.saveSessionTokens(SAMPLE_2))

        assertEquals(SAMPLE_2, account.sessionTokens())
        assertEquals(setOf(SecureEntry.SESSION_TOKENS), account.storedEntries())
    }

    @Test
    fun deviceIdIsStableRandomUuid() = runBlocking<Unit> {
        val id = account.deviceId()

        assertNotNull(id)
        assertEquals(4, UUID.fromString(id).version())
        assertEquals(id, account.deviceId())
        assertEquals(id, account.deviceId())
    }

    @Test
    fun deviceIdChangesAfterLogout() = runBlocking<Unit> {
        val before = account.deviceId()
        assertNotNull(before)

        assertTrue(account.logout())
        val after = account.deviceId()

        assertNotNull(after)
        assertNotEquals(before, after)
    }

    @Test
    fun signingProfileRoundTrip() = runBlocking<Unit> {
        assertTrue(account.saveSigningProfile(SAMPLE_PROFILE))

        assertEquals(SAMPLE_PROFILE, account.signingProfile())
    }

    /** #38: el historial se guarda y se borra sin tocar el resto. */
    @Test
    fun readingHistoryRoundTrip() = runBlocking<Unit> {
        assertNull(account.readingHistory())
        assertTrue(account.saveSelectedVehicle(SAMPLE_1))
        assertTrue(account.saveReadingHistory(SAMPLE_2))
        assertEquals(SAMPLE_2, account.readingHistory())

        // Con la clave no disponible no se lee, pero la entrada consta y se puede borrar.
        keys.failing = true
        assertNull(account.readingHistory())
        assertTrue(SecureEntry.READING_HISTORY in account.storedEntries()!!)
        assertTrue(account.forgetReadingHistory())
        keys.failing = false

        assertEquals(setOf(SecureEntry.SELECTED_VEHICLE), account.storedEntries())
        assertEquals(SAMPLE_1, account.selectedVehicle())
    }

    private companion object {
        const val SAMPLE_USER = "usuario-de-prueba"
        const val SAMPLE_1 = "valor-de-prueba-1"
        const val SAMPLE_2 = "valor-de-prueba-2"
        const val SERVER_DEVICE_ID = "00000000-0000-0000-0000-000000000010"
        const val SAMPLE_PROFILE = """{"perfil": "de-prueba", "version": 1}"""
    }
}
