// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py.
package io.github.techtsantana.kiaconnect.core.auth

import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher

/**
 * Cifra la contraseña con la clave RSA que publica el IDP (`/auth/api/v1/accounts/certs`), como pide
 * `signin` con `encryptedPassword=true`. No lanza: cualquier fallo es null, y la excepción no se guarda.
 */
object PasswordCipher {
    private const val TRANSFORMATION = "RSA/ECB/PKCS1Padding"
    private const val MIN_MODULUS_BITS = 2048

    /** RSA/ECB/PKCS1Padding con la clave (n, e en base64url sin relleno) → hex minúsculas. null si algo falla
     *  o si el módulo tiene menos de 2048 bits (S8b). */
    fun encrypt(password: String, modulusB64Url: String, exponentB64Url: String): String? = try {
        val decoder = Base64.getUrlDecoder()
        val modulus = BigInteger(1, decoder.decode(modulusB64Url.trimEnd('=')))
        val exponent = BigInteger(1, decoder.decode(exponentB64Url.trimEnd('=')))
        if (modulus.bitLength() < MIN_MODULUS_BITS || exponent <= BigInteger.ONE) {
            null
        } else {
            val key = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(modulus, exponent))
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.doFinal(password.toByteArray(Charsets.UTF_8)).toLowerHex()
        }
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}
