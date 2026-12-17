package io.github.techtsantana.kiaconnect.core.secure

import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * [KeyProvider] de software para los tests JVM: una clave AES-256 generada en ejecución (nunca bytes
 * literales). Con [failing] activado, `getOrCreateKey()` y `deleteKey()` lanzan, como un Keystore
 * que no se puede usar. Solo existe bajo `src/test`.
 */
internal class SoftwareKeyProvider : KeyProvider {

    @Volatile
    var failing: Boolean = false

    /** Llamadas a [deleteKey], también las que lanzan. */
    val deleteCalls = AtomicInteger()

    private var key: SecretKey? = null

    @Synchronized
    override fun getOrCreateKey(): SecretKey {
        if (failing) throw IllegalStateException("clave no disponible (simulado)")
        return key ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { key = it }
    }

    @Synchronized
    override fun deleteKey() {
        deleteCalls.incrementAndGet()
        if (failing) throw IllegalStateException("borrado no disponible (simulado)")
        key = null
    }
}
