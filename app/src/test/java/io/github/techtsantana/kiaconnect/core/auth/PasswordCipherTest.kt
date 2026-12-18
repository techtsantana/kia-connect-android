package io.github.techtsantana.kiaconnect.core.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import javax.crypto.Cipher

/** CA5: con una clave RSA generada en el test (nunca bytes escritos en el repo). */
class PasswordCipherTest {

    @Test
    fun roundTripWithGeneratedKey() {
        val keys = RsaTestKeys.generate(2048)
        val (n, e) = RsaTestKeys.jwkParts(keys)

        val hex = PasswordCipher.encrypt(PASSWORD, n, e)

        assertNotNull(hex)
        assertEquals(512, hex!!.length)
        assertTrue(hex.matches(Regex("^[0-9a-f]+$")))
        assertEquals(PASSWORD, RsaTestKeys.decrypt(keys, hex))
    }

    @Test
    fun invalidJwkIsNull() {
        val (n, e) = RsaTestKeys.jwkParts(RsaTestKeys.generate(2048))

        assertNull(PasswordCipher.encrypt(PASSWORD, "", e))
        assertNull(PasswordCipher.encrypt(PASSWORD, n, ""))
        assertNull(PasswordCipher.encrypt(PASSWORD, "no es base64!", e))
        assertNull(PasswordCipher.encrypt(PASSWORD, n, "AQ"))
    }

    @Test
    fun shortModulusIsRejected() {
        val (n, e) = RsaTestKeys.jwkParts(RsaTestKeys.generate(1024))

        assertNull(PasswordCipher.encrypt(PASSWORD, n, e))
    }

    private companion object {
        const val PASSWORD = "contraseña-de-prueba"
    }
}

/** Claves RSA generadas en ejecución para los tests de la contraseña cifrada. Solo existe bajo `src/test`. */
internal object RsaTestKeys {
    fun generate(bits: Int): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(bits) }.generateKeyPair()

    /** n y e en base64url sin relleno, como los publica el IDP. */
    fun jwkParts(keys: KeyPair): Pair<String, String> {
        val publicKey = keys.public as RSAPublicKey
        return b64Url(publicKey.modulus) to b64Url(publicKey.publicExponent)
    }

    fun decrypt(keys: KeyPair, hex: String): String {
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.DECRYPT_MODE, keys.private)
        val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return String(cipher.doFinal(bytes), Charsets.UTF_8)
    }

    private fun b64Url(value: BigInteger): String {
        var bytes = value.toByteArray()
        if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes = bytes.copyOfRange(1, bytes.size)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
