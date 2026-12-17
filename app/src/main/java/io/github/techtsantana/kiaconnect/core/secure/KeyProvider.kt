package io.github.techtsantana.kiaconnect.core.secure

import javax.crypto.SecretKey

/** Origen de la clave AES-256. En la app, AndroidKeyStore; en los tests, una clave de software. */
interface KeyProvider {
    /** La clave, creándola si no existe. Puede lanzar: AesGcmCipher lo captura. */
    fun getOrCreateKey(): SecretKey

    /** Borra la clave. Idempotente. Puede lanzar: quien llama lo captura. */
    fun deleteKey()
}
