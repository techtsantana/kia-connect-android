// Derivado de hyundai_kia_connect_api (MIT), cci_auth.py y cci_fingerprint.py.
package io.github.techtsantana.kiaconnect.core.auth

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Interpreta las respuestas JSON del IDP y de CCI. Nunca lanza, nunca guarda la excepción del parser y nunca
 * devuelve texto de la respuesta: solo valores que ya cumplen su forma ([HeaderValues]) o null.
 * Solo `as?` y accesores `*OrNull`, como en `core/api/`.
 */
object CciResponseParser {

    @OptIn(ExperimentalSerializationApi::class)
    private val parser = Json { exceptionsWithDebugInfo = false }

    /** 9035 = falta la cabecera, 9036 = firma incorrecta, 9037 = hora fuera de ventana. */
    private val GATE_REJECTION_CODES = setOf(9035, 9036, 9037)
    private const val MAX_SERVER_CODE = 99_999

    private const val ACCESS = "accessToken"
    private const val REFRESH = "refreshToken"
    private const val EXCHANGEABLE_ACCESS = "exchangeableAccessToken"
    private const val EXCHANGEABLE_REFRESH = "exchangeableRefreshToken"
    private const val NON_CCS = "nonCcsToken"
    private const val NON_CCS_REFRESH = "nonCcsRefreshToken"
    private const val ID_TOKEN = "idToken"

    /** `retValue.{kid, n, e}`; kid puede faltar → "". */
    fun parseJwk(body: String): Jwk? = withObject(body) { root ->
        val jwk = root["retValue"] as? JsonObject ?: return@withObject null
        val n = stringOf(jwk["n"])?.takeIf { it.isNotEmpty() } ?: return@withObject null
        val e = stringOf(jwk["e"])?.takeIf { it.isNotEmpty() } ?: return@withObject null
        Jwk(kid = stringOf(jwk["kid"]) ?: "", n = n, e = e)
    }

    /** Falta accessToken o refreshToken → null. Cualquier token fuera de forma → null. */
    fun parseCciTokens(body: String): CciTokens? = withObject(body) { root ->
        val access = required(root[ACCESS]) ?: return@withObject null
        val refresh = required(root[REFRESH]) ?: return@withObject null
        CciTokens(
            accessToken = access,
            refreshToken = refresh,
            exchangeableAccessToken = optional(root, EXCHANGEABLE_ACCESS, "") ?: return@withObject null,
            exchangeableRefreshToken = optional(root, EXCHANGEABLE_REFRESH, "") ?: return@withObject null,
            nonCcsToken = optional(root, NON_CCS, "") ?: return@withObject null,
            nonCcsRefreshToken = optional(root, NON_CCS_REFRESH, "") ?: return@withObject null,
            idToken = optional(root, ID_TOKEN, "") ?: return@withObject null,
        )
    }

    /** Cada campo ausente conserva el previo. Si el resultado no tiene accessToken o refreshToken → null. */
    fun parseRefresh(body: String, previous: CciTokens): CciTokens? = withObject(body) { root ->
        val access = optional(root, ACCESS, previous.accessToken) ?: return@withObject null
        val refresh = optional(root, REFRESH, previous.refreshToken) ?: return@withObject null
        if (access.isEmpty() || refresh.isEmpty()) return@withObject null
        CciTokens(
            accessToken = access,
            refreshToken = refresh,
            exchangeableAccessToken = optional(root, EXCHANGEABLE_ACCESS, previous.exchangeableAccessToken)
                ?: return@withObject null,
            exchangeableRefreshToken = optional(root, EXCHANGEABLE_REFRESH, previous.exchangeableRefreshToken)
                ?: return@withObject null,
            nonCcsToken = optional(root, NON_CCS, previous.nonCcsToken) ?: return@withObject null,
            nonCcsRefreshToken = optional(root, NON_CCS_REFRESH, previous.nonCcsRefreshToken) ?: return@withObject null,
            idToken = optional(root, ID_TOKEN, previous.idToken) ?: return@withObject null,
        )
    }

    /** `accessToken ?: ccsAccessToken` (el vacío cuenta como ausente); `expiresTime` entero opcional. */
    fun parseCcsToken(body: String): CcsToken? = withObject(body) { root ->
        val raw = stringOf(root["accessToken"])?.takeIf { it.isNotEmpty() }
            ?: stringOf(root["ccsAccessToken"])?.takeIf { it.isNotEmpty() }
            ?: return@withObject null
        if (!HeaderValues.TOKEN.matches(raw)) return@withObject null
        val expires = (root["expiresTime"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        CcsToken(accessToken = raw, expiresInSeconds = expires)
    }

    /** 4xx y `code` numérico ∈ {9035, 9036, 9037}; si no, null. */
    fun gateRejectionCode(httpStatus: Int, body: String): Int? {
        if (httpStatus !in 400..499) return null
        return numericCode(body)?.takeIf { it in GATE_REJECTION_CODES }
    }

    /** `code` numérico en 0..99999; si no, null. */
    fun serverCode(body: String): Int? = numericCode(body)?.takeIf { it in 0..MAX_SERVER_CODE }

    private fun numericCode(body: String): Int? = withObject(body) { root ->
        val code = root["code"] as? JsonPrimitive ?: return@withObject null
        if (code.isString) null else code.intOrNull
    }

    private fun <T> withObject(body: String, block: (JsonObject) -> T?): T? {
        val root = try {
            parser.parseToJsonElement(body)
        } catch (e: Exception) {
            return null
        }
        return try {
            (root as? JsonObject)?.let(block)
        } catch (e: Exception) {
            null
        }
    }

    private fun stringOf(element: JsonElement?): String? {
        val primitive = element as? JsonPrimitive ?: return null
        if (!primitive.isString) return null
        return primitive.contentOrNull
    }

    private fun required(element: JsonElement?): String? =
        stringOf(element)?.takeIf { HeaderValues.TOKEN.matches(it) }

    /**
     * Campo opcional: ausente o JSON null → [fallback]; texto vacío o token válido → ese valor; cualquier
     * otra cosa (número, token con espacios o caracteres de control) → null.
     */
    private fun optional(root: JsonObject, key: String, fallback: String): String? {
        val element = root[key] ?: return fallback
        val primitive = element as? JsonPrimitive ?: return null
        if (!primitive.isString) return if (primitive.contentOrNull == null) fallback else null
        val value = primitive.contentOrNull ?: return fallback
        return value.takeIf { HeaderValues.isOptionalToken(it) }
    }
}

/** Clave pública RSA del IDP: n y e en base64url. */
class Jwk(val kid: String, val n: String, val e: String) {
    override fun toString(): String = "Jwk(<redactado>)"
}
