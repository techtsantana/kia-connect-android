// Derivado de hyundai_kia_connect_api (MIT), ApiImplType1.py.
package io.github.techtsantana.kiaconnect.core.auth

import java.util.Base64
import kotlin.math.min

/** Cabecera `Stamp` de las llamadas a `ccapi`. La clave sale del [SigningProfile]. */
object CcapiStamp {
    /** base64(XOR(stampKey, UTF-8("$ccspApplicationId:$epochSeconds"))), con la longitud de la más corta. */
    fun compute(profile: SigningProfile, epochSeconds: Long): String {
        val raw = "${profile.ccspApplicationId}:$epochSeconds".toByteArray(Charsets.UTF_8)
        val key = profile.stampKey
        val length = min(raw.size, key.size)
        val mixed = ByteArray(length) { index -> (key[index].toInt() xor raw[index].toInt()).toByte() }
        return Base64.getEncoder().encodeToString(mixed)
    }
}
