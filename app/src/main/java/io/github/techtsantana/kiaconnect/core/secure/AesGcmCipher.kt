package io.github.techtsantana.kiaconnect.core.secure

import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifrado AES-256-GCM de una entrada del almacén.
 *
 * Formato del blob: `[FORMAT_VERSION][IV de 12 B][ciphertext ‖ etiqueta de 16 B]`. El IV lo genera
 * el `Cipher` (nunca el llamante) y el AAD real es `FORMAT_VERSION ‖ aad`.
 *
 * Ningún método lanza: los fallos son `null`, `false` o un [DecryptResult]. Ninguna excepción se
 * guarda ni se relanza, y ningún texto de esta clase contiene el texto en claro, el blob ni la clave.
 */
class AesGcmCipher(private val keyProvider: KeyProvider) {

    /** Blob `[FORMAT_VERSION][IV][ciphertext‖tag]`, o null si falla cualquier cosa. */
    fun encrypt(plaintext: ByteArray, aad: ByteArray): ByteArray? = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateKey())
        cipher.updateAAD(byteArrayOf(FORMAT_VERSION) + aad)
        val iv: ByteArray? = cipher.iv
        if (iv == null || iv.size != IV_BYTES) {
            null
        } else {
            byteArrayOf(FORMAT_VERSION) + iv + cipher.doFinal(plaintext)
        }
    } catch (e: Exception) {
        // La excepción no se guarda: su mensaje podría llevar detalles de la clave o del proveedor.
        null
    }

    fun decrypt(blob: ByteArray, aad: ByteArray): DecryptResult {
        if (blob.size < MIN_BLOB_BYTES || blob[0] != FORMAT_VERSION) return DecryptResult.Corrupt
        val key = try {
            keyProvider.getOrCreateKey()
        } catch (e: Exception) {
            return DecryptResult.KeyUnavailable
        }
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = blob.copyOfRange(1, 1 + IV_BYTES)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(byteArrayOf(FORMAT_VERSION) + aad)
            DecryptResult.Ok(cipher.doFinal(blob.copyOfRange(1 + IV_BYTES, blob.size)))
        } catch (e: AEADBadTagException) {
            DecryptResult.Corrupt
        } catch (e: Exception) {
            DecryptResult.KeyUnavailable
        }
    }

    /** Delegado de KeyProvider.deleteKey(); captura cualquier excepción y devuelve false. */
    fun deleteKey(): Boolean = try {
        keyProvider.deleteKey()
        true
    } catch (e: Exception) {
        false
    }

    companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FORMAT_VERSION: Byte = 1
        const val IV_BYTES = 12
        const val TAG_BITS = 128

        private const val MIN_BLOB_BYTES = 1 + IV_BYTES + TAG_BITS / 8
    }
}

/** Resultado de [AesGcmCipher.decrypt]. Ninguna variante lleva una excepción. */
sealed interface DecryptResult {
    /** toString() = "Ok(<redactado>)". No es data class: ni equals ni toString con el contenido. */
    class Ok(val plaintext: ByteArray) : DecryptResult {
        override fun toString(): String = "Ok(<redactado>)"
    }

    /** Formato inválido, versión desconocida o etiqueta GCM que no casa (AEADBadTagException). */
    data object Corrupt : DecryptResult

    /** La clave no se puede obtener o usar ahora (p. ej. móvil bloqueado), o cualquier otro fallo. */
    data object KeyUnavailable : DecryptResult
}
