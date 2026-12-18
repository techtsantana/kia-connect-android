package io.github.techtsantana.kiaconnect.core.auth

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Perfil de firma sintético en código (el mismo de `signing_profile_synthetic.json` y de los vectores del plan
 * de #6). Ningún valor sale de la app oficial: todos empiezan por TEST/test, son UUID ficticios o el base64 de
 * «TEST» repetido. Solo existe bajo `src/test`.
 */
internal object TestProfiles {

    /** Clave del Stamp: «TEST» × 13 (52 bytes). */
    const val STAMP_KEY_52 = "VEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVA=="

    /** Clave del Stamp: «TEST» × 8 (32 bytes, más corta que el mensaje de 47). */
    const val STAMP_KEY_32 = "VEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVFRFU1Q="

    /** Campos del perfil v1 en el orden del contrato. */
    val FIELDS: Map<String, JsonElement> = linkedMapOf(
        "format" to JsonPrimitive("kia-eu-signing-profile"),
        "version" to JsonPrimitive(1),
        "oneAppClientId" to JsonPrimitive("00000000-0000-0000-0000-000000000001"),
        "oneAppRedirectUri" to JsonPrimitive("https://test.invalid/redirect"),
        "cciPackageId" to JsonPrimitive("test.package.eu"),
        "cciClientName" to JsonPrimitive("TestEU"),
        "cciClientVersion" to JsonPrimitive("9.9.9"),
        "cciClientOsCode" to JsonPrimitive("android"),
        "cciClientOsVersion" to JsonPrimitive("99"),
        "cciDeviceModel" to JsonPrimitive("TEST-MODEL"),
        "cciNotificationProvider" to JsonPrimitive("TEST_PROVIDER"),
        "cciUserAgent" to JsonPrimitive("TEST-cci-agent/1"),
        "idpUserAgent" to JsonPrimitive("TEST-idp-agent/1"),
        "ccapiUserAgent" to JsonPrimitive("TEST-ccapi-agent/1"),
        "fingerprintSecret" to JsonPrimitive("TESTsecret01"),
        "fingerprintPiece" to JsonPrimitive("TESTpiece002"),
        "fingerprintSuffix" to JsonPrimitive("TESTsuffix3"),
        "ccspServiceId" to JsonPrimitive("00000000-0000-0000-0000-000000000003"),
        "ccspApplicationId" to JsonPrimitive("00000000-0000-0000-0000-000000000002"),
        "stampKeyBase64" to JsonPrimitive(STAMP_KEY_52),
        "pushType" to JsonPrimitive("TEST"),
    )

    /** JSON del perfil con [overrides] aplicados y sin las claves de [remove]. */
    fun json(overrides: Map<String, JsonElement> = emptyMap(), remove: Set<String> = emptySet()): String {
        val fields = LinkedHashMap(FIELDS)
        fields.putAll(overrides)
        remove.forEach { fields.remove(it) }
        return JsonObject(fields).toString()
    }

    fun parse(json: String): SigningProfile {
        val result = SigningProfileParser.parse(json)
        if (result !is ProfileParseResult.Valid) throw AssertionError("perfil sintético inválido: $result")
        return result.profile
    }

    /** El perfil de los vectores del plan. */
    val synthetic: SigningProfile by lazy { parse(json()) }
}
