package io.github.techtsantana.kiaconnect.data.secure

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.techtsantana.kiaconnect.core.secure.KeyProvider
import java.security.KeyStore
import java.security.KeyStoreException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Clave AES-256-GCM no exportable en `AndroidKeyStore`.
 *
 * Solo se genera si el alias no existe. Con el alias presente, una entrada que no es una clave
 * simétrica o cualquier excepción se propagan (AesGcmCipher las convierte en `KeyUnavailable`):
 * nunca se genera una clave nueva encima de una existente, porque eso haría ilegibles todos los
 * secretos. Aquí no hay ningún `catch`.
 *
 * No verificado en dispositivo: en CI no hay AndroidKeyStore ni emulador.
 */
class AndroidKeystoreKeyProvider(private val alias: String) : KeyProvider {

    @Synchronized
    override fun getOrCreateKey(): SecretKey {
        val keyStore = loadKeyStore()
        if (!keyStore.containsAlias(alias)) return generateKey()
        val entry = keyStore.getEntry(alias, null)
        if (entry !is KeyStore.SecretKeyEntry) throw KeyStoreException("La entrada no es una clave simétrica")
        return entry.secretKey
    }

    @Synchronized
    override fun deleteKey() {
        val keyStore = loadKeyStore()
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }

    private fun loadKeyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun generateKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(false) // §C.1, asunción v1 (Q3)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setUnlockedDeviceRequired(true) // API 28+
            }
            .build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}
