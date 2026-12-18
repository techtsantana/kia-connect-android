// Derivado de hyundai_kia_connect_api (MIT), cci_fingerprint.py.
package io.github.techtsantana.kiaconnect.core.auth

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Cabecera `X-Fingerprint` de las llamadas CCI firmadas. Los valores salen del [SigningProfile]; aquí solo
 * está la forma del algoritmo.
 */
object CciFingerprint {
    private const val ALGORITHM = "HmacSHA256"

    /** Espacios ASCII de Java/Python (`\s` con `re.ASCII`): espacio, \t, \n, \u000B, \f y \r. */
    private val ASCII_WHITESPACE = Regex("[ \\t\\n\\u000B\\f\\r]+")

    /**
     * identidad = cciPackageId + cciClientName + cciClientVersion + cciClientOsCode
     * clave     = identidad + fingerprintSecret + fingerprintPiece + fingerprintSuffix
     * mensaje   = identidad + cciClientOsVersion + timestampMillis + body sin [ \t\n\u000B\f\r]
     * Devuelve HMAC-SHA256(clave, mensaje) en hex minúsculas. Todo en UTF-8.
     */
    fun compute(profile: SigningProfile, timestampMillis: String, body: String): String {
        val identity = profile.cciPackageId + profile.cciClientName + profile.cciClientVersion + profile.cciClientOsCode
        val key = identity + profile.fingerprintSecret + profile.fingerprintPiece + profile.fingerprintSuffix
        val message = identity + profile.cciClientOsVersion + timestampMillis + ASCII_WHITESPACE.replace(body, "")
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), ALGORITHM))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8)).toLowerHex()
    }
}

internal fun ByteArray.toLowerHex(): String {
    val digits = "0123456789abcdef"
    val out = StringBuilder(size * 2)
    for (byte in this) {
        val value = byte.toInt() and 0xff
        out.append(digits[value ushr 4]).append(digits[value and 0x0f])
    }
    return out.toString()
}
