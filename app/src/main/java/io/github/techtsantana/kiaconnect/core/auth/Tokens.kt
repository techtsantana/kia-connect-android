package io.github.techtsantana.kiaconnect.core.auth

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Formas que debe cumplir un valor del servidor antes de ir a una cabecera HTTP: OkHttp rechaza los
 * caracteres no válidos con una excepción cuyo mensaje lleva el valor.
 */
internal object HeaderValues {
    val TOKEN = Regex("^[\\x21-\\x7E]{1,8192}$")
    val DEVICE_ID = Regex("^[A-Za-z0-9-]{8,64}$")
    val AUTH_CODE = Regex("^[A-Za-z0-9._~-]{1,2048}$")

    /** "" vale (campo opcional ausente); si no, debe ser un token válido. */
    fun isOptionalToken(value: String): Boolean = value.isEmpty() || TOKEN.matches(value)
}

/** Respuesta del canje de código o del refresh. Campos opcionales = "" (como upstream). */
class CciTokens(
    val accessToken: String,
    val refreshToken: String,
    val exchangeableAccessToken: String,
    val exchangeableRefreshToken: String,
    val nonCcsToken: String,
    val nonCcsRefreshToken: String,
    val idToken: String,
) {
    override fun toString(): String = "CciTokens(<redactado>)"
}

class CcsToken(val accessToken: String, val expiresInSeconds: Int?) {
    override fun toString(): String = "CcsToken(<redactado>)"
}

class AuthCode(val value: String) {
    override fun toString(): String = "AuthCode(<redactado>)"
}

/** Lo que se guarda en SESSION_TOKENS. */
class TokenSet(val cci: CciTokens, val ccsAccessToken: String, val ccsValidUntilEpochMillis: Long) {
    fun isValidAt(nowMillis: Long): Boolean = nowMillis + GRACE_MILLIS < ccsValidUntilEpochMillis

    override fun toString(): String = "TokenSet(<redactado>)"

    companion object {
        const val GRACE_MILLIS = 10_000L          // VehicleManager.py:232
        const val REFRESH_MARGIN_SECONDS = 360    // const.py:46
        const val ROTATION_FLOOR_SECONDS = 300    // const.py:49
        const val DEFAULT_TTL_SECONDS = 3600      // cci_auth.py:248

        /** now + max((ttl ?: 3600) - 360, 300) s. Un ttl 0 cuenta como ausente (como upstream). */
        fun validUntil(nowMillis: Long, ttlSeconds: Int?): Long {
            val ttl = if (ttlSeconds == null || ttlSeconds == 0) DEFAULT_TTL_SECONDS.toLong() else ttlSeconds.toLong()
            val seconds = maxOf(ttl - REFRESH_MARGIN_SECONDS, ROTATION_FLOOR_SECONDS.toLong())
            return nowMillis + seconds * 1000L
        }
    }
}

/**
 * El token CCS, el deviceId con que se firmó y el perfil de firma (#7, Decisión 8): salen juntos de la misma lectura
 * bajo el Mutex de [SessionManager], y el lector no toca el almacén.
 */
class AccessGrant(val ccsAccessToken: String, val deviceId: String, val profile: SigningProfile) {
    override fun toString(): String = "AccessGrant(<redactado>)"
}

/**
 * Formato v1 de SESSION_TOKENS. `decode` nunca lanza ni guarda la excepción del parser: cualquier fallo, una
 * versión distinta de 1, un obligatorio ausente o vacío o un valor que no podría ir en una cabecera dan null.
 */
object TokenSetCodec {
    const val VERSION = 1

    private const val V = "v"
    private const val CCI_ACCESS = "cciAccessToken"
    private const val CCI_REFRESH = "cciRefreshToken"
    private const val EXCHANGEABLE_ACCESS = "exchangeableAccessToken"
    private const val EXCHANGEABLE_REFRESH = "exchangeableRefreshToken"
    private const val NON_CCS = "nonCcsToken"
    private const val NON_CCS_REFRESH = "nonCcsRefreshToken"
    private const val ID_TOKEN = "idToken"
    private const val CCS_ACCESS = "ccsAccessToken"
    private const val CCS_VALID_UNTIL = "ccsValidUntilEpochMillis"

    @OptIn(ExperimentalSerializationApi::class)
    private val parser = Json { exceptionsWithDebugInfo = false }

    /** JSON compacto con las claves v1. */
    fun encode(tokens: TokenSet): String = buildJsonObject {
        put(V, VERSION)
        put(CCI_ACCESS, tokens.cci.accessToken)
        put(CCI_REFRESH, tokens.cci.refreshToken)
        put(EXCHANGEABLE_ACCESS, tokens.cci.exchangeableAccessToken)
        put(EXCHANGEABLE_REFRESH, tokens.cci.exchangeableRefreshToken)
        put(NON_CCS, tokens.cci.nonCcsToken)
        put(NON_CCS_REFRESH, tokens.cci.nonCcsRefreshToken)
        put(ID_TOKEN, tokens.cci.idToken)
        put(CCS_ACCESS, tokens.ccsAccessToken)
        put(CCS_VALID_UNTIL, tokens.ccsValidUntilEpochMillis)
    }.toString()

    /** null si no es la versión 1 o falta un obligatorio; nunca lanza. */
    fun decode(json: String): TokenSet? {
        val root = try {
            parser.parseToJsonElement(json)
        } catch (e: Exception) {
            return null
        }
        return try {
            interpret(root as? JsonObject ?: return null)
        } catch (e: Exception) {
            null
        }
    }

    private fun interpret(obj: JsonObject): TokenSet? {
        val version = obj[V] as? JsonPrimitive ?: return null
        if (version.isString || version.intOrNull != VERSION) return null
        val validUntil = obj[CCS_VALID_UNTIL] as? JsonPrimitive ?: return null
        if (validUntil.isString) return null
        val validUntilMillis = validUntil.longOrNull ?: return null

        val cciAccess = required(obj, CCI_ACCESS) ?: return null
        val cciRefresh = required(obj, CCI_REFRESH) ?: return null
        val ccsAccess = required(obj, CCS_ACCESS) ?: return null
        val cci = CciTokens(
            accessToken = cciAccess,
            refreshToken = cciRefresh,
            exchangeableAccessToken = optional(obj, EXCHANGEABLE_ACCESS) ?: return null,
            exchangeableRefreshToken = optional(obj, EXCHANGEABLE_REFRESH) ?: return null,
            nonCcsToken = optional(obj, NON_CCS) ?: return null,
            nonCcsRefreshToken = optional(obj, NON_CCS_REFRESH) ?: return null,
            idToken = optional(obj, ID_TOKEN) ?: return null,
        )
        return TokenSet(cci, ccsAccess, validUntilMillis)
    }

    private fun required(obj: JsonObject, key: String): String? =
        stringOf(obj, key)?.takeIf { HeaderValues.TOKEN.matches(it) }

    /** Ausente = ""; presente debe ser texto y, si no está vacío, un token válido. Si no, null. */
    private fun optional(obj: JsonObject, key: String): String? {
        if (key !in obj) return ""
        return stringOf(obj, key)?.takeIf { HeaderValues.isOptionalToken(it) }
    }

    private fun stringOf(obj: JsonObject, key: String): String? {
        val primitive = obj[key] as? JsonPrimitive ?: return null
        if (!primitive.isString) return null
        return primitive.contentOrNull
    }
}
