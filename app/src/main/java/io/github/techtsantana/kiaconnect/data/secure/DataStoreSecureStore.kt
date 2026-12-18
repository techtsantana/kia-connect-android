package io.github.techtsantana.kiaconnect.data.secure

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import io.github.techtsantana.kiaconnect.core.secure.AesGcmCipher
import io.github.techtsantana.kiaconnect.core.secure.DecryptResult
import io.github.techtsantana.kiaconnect.core.secure.SecureEntry
import io.github.techtsantana.kiaconnect.core.secure.SecureStore
import kotlinx.coroutines.flow.first
import java.io.IOException

/**
 * [SecureStore] sobre Preferences DataStore: una entrada `ByteArray` por [SecureEntry], con el blob
 * de [AesGcmCipher]. El AAD lo construye esta clase a partir de `storageKey`, así que un blob copiado
 * a otra entrada no se descifra.
 *
 * Sin `android.*`: se prueba en JVM con un DataStore en memoria. Solo se captura `IOException` y la
 * excepción privada de aborto de [getOrPut]; nunca `Exception` ni `Throwable`, que se tragarían la
 * cancelación de la corrutina. Ninguna excepción se guarda, relanza ni imprime.
 */
class DataStoreSecureStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: AesGcmCipher,
) : SecureStore {

    override suspend fun get(entry: SecureEntry): String? {
        val key = keyOf(entry)
        val blob = try {
            dataStore.data.first()[key]
        } catch (e: IOException) {
            null
        } ?: return null
        return when (val result = cipher.decrypt(blob, aadOf(entry))) {
            is DecryptResult.Ok -> String(result.plaintext, Charsets.UTF_8)
            DecryptResult.Corrupt -> {
                removeIfUnchanged(key, blob)
                null
            }
            DecryptResult.KeyUnavailable -> null
        }
    }

    override suspend fun put(entry: SecureEntry, value: String): Boolean {
        val key = keyOf(entry)
        val blob = cipher.encrypt(value.toByteArray(Charsets.UTF_8), aadOf(entry)) ?: return false
        return try {
            dataStore.edit { it[key] = blob }
            true
        } catch (e: IOException) {
            false
        }
    }

    override suspend fun remove(entry: SecureEntry): Boolean {
        val key = keyOf(entry)
        return try {
            dataStore.edit { it.remove(key) }
            true
        } catch (e: IOException) {
            false
        }
    }

    override suspend fun getOrPut(entry: SecureEntry, produce: () -> String): String? {
        val key = keyOf(entry)
        val aad = aadOf(entry)
        var value: String? = null
        return try {
            dataStore.edit { prefs ->
                value = null
                val existing = prefs[key]
                val decrypted = existing?.let { cipher.decrypt(it, aad) }
                when (decrypted) {
                    is DecryptResult.Ok -> value = String(decrypted.plaintext, Charsets.UTF_8)
                    DecryptResult.KeyUnavailable -> throw AbortTransaction()
                    DecryptResult.Corrupt, null -> {
                        val produced = produce()
                        val blob = cipher.encrypt(produced.toByteArray(Charsets.UTF_8), aad)
                            ?: throw AbortTransaction()
                        prefs[key] = blob
                        value = produced
                    }
                }
            }
            value
        } catch (e: AbortTransaction) {
            null
        } catch (e: IOException) {
            null
        }
    }

    override suspend fun clear(): Boolean {
        val ok = try {
            dataStore.edit { it.clear() }
            true
        } catch (e: IOException) {
            false
        }
        // Siempre, también si el edit falló: sin la clave, lo que quede en disco es ilegible.
        cipher.deleteKey()
        return ok
    }

    override suspend fun storedEntries(): Set<SecureEntry>? {
        val prefs = try {
            dataStore.data.first()
        } catch (e: IOException) {
            return null
        }
        // Las claves de DataStore que no son de una SecureEntry se ignoran. No se descifra nada.
        val names = prefs.asMap().keys.map { it.name }.toSet()
        return SecureEntry.entries.filter { it.storageKey in names }.toSet()
    }

    /** Borra la entrada solo si sigue guardado el mismo blob: un put concurrente válido no se pierde. */
    private suspend fun removeIfUnchanged(key: Preferences.Key<ByteArray>, blob: ByteArray) {
        try {
            dataStore.edit { prefs ->
                if (prefs[key]?.contentEquals(blob) == true) prefs.remove(key)
            }
        } catch (e: IOException) {
            // Se reintentará en el siguiente get: el blob sigue siendo ilegible.
        }
    }

    private fun keyOf(entry: SecureEntry): Preferences.Key<ByteArray> = byteArrayPreferencesKey(entry.storageKey)

    private fun aadOf(entry: SecureEntry): ByteArray =
        "$AAD_PREFIX${entry.storageKey}".toByteArray(Charsets.UTF_8)

    /** Aborta la transacción de [getOrPut] sin escribir. Sin mensaje ni cause; no sale de este fichero. */
    private class AbortTransaction : Exception()

    private companion object {
        const val AAD_PREFIX = "kia.securestore:"
    }
}
