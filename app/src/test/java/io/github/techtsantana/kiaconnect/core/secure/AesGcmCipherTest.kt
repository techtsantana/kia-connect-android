package io.github.techtsantana.kiaconnect.core.secure

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** AES-GCM real de la JVM con una clave de software: formato, IV, autenticación y errores (CA1-CA4, CA15). */
class AesGcmCipherTest {

    private val keys = SoftwareKeyProvider()
    private val cipher = AesGcmCipher(keys)

    @Test
    fun roundTripReturnsSamePlaintext() {
        val plaintext = SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8)

        val result = cipher.decrypt(encrypted(plaintext), AAD)

        assertTrue(result is DecryptResult.Ok)
        assertArrayEquals(plaintext, (result as DecryptResult.Ok).plaintext)
    }

    @Test
    fun roundTripEmptyAndLarge() {
        for (plaintext in listOf(ByteArray(0), ByteArray(8 * 1024) { (it % 251).toByte() })) {
            val result = cipher.decrypt(encrypted(plaintext), AAD)
            assertTrue("tamaño ${plaintext.size}", result is DecryptResult.Ok)
            assertArrayEquals(plaintext, (result as DecryptResult.Ok).plaintext)
        }
    }

    @Test
    fun blobHasVersionIvAndTag() {
        val plaintext = SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8)

        val blob = encrypted(plaintext)

        assertEquals(1.toByte(), blob[0])
        assertEquals(1 + 12 + plaintext.size + 16, blob.size)
    }

    @Test
    fun ivIsRandomPerEncryption() {
        val plaintext = SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8)
        val first = encrypted(plaintext)
        val second = encrypted(plaintext)
        assertFalse(first.contentEquals(second))
        assertFalse(ivOf(first).contentEquals(ivOf(second)))

        val ivs = (1..1000).map { Base64.getEncoder().encodeToString(ivOf(encrypted(plaintext))) }.toSet()
        assertEquals(1000, ivs.size)
    }

    @Test
    fun tamperingIsCorrupt() {
        val blob = encrypted(SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8))
        val positions = mapOf("IV" to 1, "ciphertext" to 1 + 12, "etiqueta" to blob.size - 1)

        for ((where, index) in positions) {
            val tampered = blob.copyOf()
            tampered[index] = (tampered[index].toInt() xor 0x01).toByte()
            assertEquals(where, DecryptResult.Corrupt, cipher.decrypt(tampered, AAD))
        }
    }

    @Test
    fun wrongAadIsCorrupt() {
        val blob = encrypted(SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8))

        assertEquals(DecryptResult.Corrupt, cipher.decrypt(blob, "otra-entrada".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun wrongKeyIsCorrupt() {
        val blob = encrypted(SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8))
        val other = AesGcmCipher(SoftwareKeyProvider())

        assertEquals(DecryptResult.Corrupt, other.decrypt(blob, AAD))
    }

    @Test
    fun badFormatIsCorrupt() {
        val wrongVersion = encrypted(SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8)).also { it[0] = 2 }
        val samples = mapOf(
            "vacío" to ByteArray(0),
            "28 bytes" to ByteArray(28) { 1 },
            "versión 2" to wrongVersion,
        )

        for ((name, blob) in samples) {
            assertEquals(name, DecryptResult.Corrupt, cipher.decrypt(blob, AAD))
        }
    }

    @Test
    fun keyFailureIsKeyUnavailable() {
        val blob = encrypted(SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8))
        keys.failing = true

        assertNull(cipher.encrypt(SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8), AAD))
        assertEquals(DecryptResult.KeyUnavailable, cipher.decrypt(blob, AAD))
        assertFalse(cipher.deleteKey())

        keys.failing = false
        assertTrue(cipher.deleteKey())
    }

    @Test
    fun resultsCarryNoThrowable() {
        val classes = listOf(
            DecryptResult.Ok::class.java,
            DecryptResult.Corrupt::class.java,
            DecryptResult.KeyUnavailable::class.java,
        )
        for (type in classes) {
            val throwableFields = type.declaredFields.filter { Throwable::class.java.isAssignableFrom(it.type) }
            assertTrue("${type.simpleName} tiene campos Throwable", throwableFields.isEmpty())
        }

        // Ok no es data class: ni equals por contenido ni componentes.
        val okMethods = DecryptResult.Ok::class.java.declaredMethods.map { it.name }
        assertFalse("equals" in okMethods)
        assertFalse("component1" in okMethods)
        assertFalse("copy" in okMethods)
        val bytes = SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8)
        assertNotEquals(DecryptResult.Ok(bytes), DecryptResult.Ok(bytes.copyOf()))
    }

    @Test
    fun okToStringIsRedacted() {
        val result = DecryptResult.Ok(SAMPLE_ACCENTED.toByteArray(Charsets.UTF_8))

        assertEquals("Ok(<redactado>)", result.toString())
    }

    private fun encrypted(plaintext: ByteArray): ByteArray {
        val blob = cipher.encrypt(plaintext, AAD)
        assertNotNull("encrypt devolvió null", blob)
        return blob!!
    }

    private fun ivOf(blob: ByteArray): ByteArray = blob.copyOfRange(1, 13)

    private companion object {
        const val SAMPLE_ACCENTED = "valor-de-prueba con tildes: áéíóú ñ ü €"
        val AAD = "kia.securestore:prueba".toByteArray(Charsets.UTF_8)
    }
}
