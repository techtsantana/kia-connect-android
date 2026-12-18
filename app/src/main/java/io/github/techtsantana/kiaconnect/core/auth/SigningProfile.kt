package io.github.techtsantana.kiaconnect.core.auth

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Base64

/**
 * Perfil de firma v1 (P1 = A): todos los valores que identifican a la app oficial de Kia. Lo importa el
 * usuario y se guarda cifrado; nunca está en el repo ni en el APK. Solo lo construye [SigningProfileParser],
 * así que cada campo ya cumple su forma (y puede ir en una cabecera HTTP sin que OkHttp lance).
 *
 * No es `data class`: ni `equals` por contenido ni `toString` con valores.
 */
class SigningProfile internal constructor(
    val oneAppClientId: String,
    val oneAppRedirectUri: String,
    val cciPackageId: String,
    val cciClientName: String,
    val cciClientVersion: String,
    val cciClientOsCode: String,
    val cciClientOsVersion: String,
    val cciDeviceModel: String,
    val cciNotificationProvider: String,
    val cciUserAgent: String,
    val idpUserAgent: String,
    val ccapiUserAgent: String,
    val fingerprintSecret: String,
    val fingerprintPiece: String,
    val fingerprintSuffix: String,
    val ccspServiceId: String,
    val ccspApplicationId: String,
    stampKey: ByteArray,
    val pushType: String,
) {
    private val stampKeyBytes: ByteArray = stampKey.copyOf()

    /** Clave XOR del Stamp, ya decodificada. Devuelve una copia. */
    val stampKey: ByteArray
        get() = stampKeyBytes.copyOf()

    override fun toString(): String = "SigningProfile(<redactado>)"
}

/** Campos del formato v1, con su clave JSON. */
enum class ProfileField(val jsonKey: String) {
    FORMAT("format"),
    VERSION("version"),
    ONE_APP_CLIENT_ID("oneAppClientId"),
    ONE_APP_REDIRECT_URI("oneAppRedirectUri"),
    CCI_PACKAGE_ID("cciPackageId"),
    CCI_CLIENT_NAME("cciClientName"),
    CCI_CLIENT_VERSION("cciClientVersion"),
    CCI_CLIENT_OS_CODE("cciClientOsCode"),
    CCI_CLIENT_OS_VERSION("cciClientOsVersion"),
    CCI_DEVICE_MODEL("cciDeviceModel"),
    CCI_NOTIFICATION_PROVIDER("cciNotificationProvider"),
    CCI_USER_AGENT("cciUserAgent"),
    IDP_USER_AGENT("idpUserAgent"),
    CCAPI_USER_AGENT("ccapiUserAgent"),
    FINGERPRINT_SECRET("fingerprintSecret"),
    FINGERPRINT_PIECE("fingerprintPiece"),
    FINGERPRINT_SUFFIX("fingerprintSuffix"),
    CCSP_SERVICE_ID("ccspServiceId"),
    CCSP_APPLICATION_ID("ccspApplicationId"),
    STAMP_KEY_BASE64("stampKeyBase64"),
    PUSH_TYPE("pushType"),
}

sealed interface ProfileParseResult {
    class Valid(val profile: SigningProfile) : ProfileParseResult {
        override fun toString(): String = "Valid(<redactado>)"
    }

    /** field = null si el fallo no es de un campo concreto (no es JSON, demasiado grande, campo desconocido). */
    data class Invalid(val reason: ProfileInvalidReason, val field: ProfileField?) : ProfileParseResult
}

enum class ProfileInvalidReason { NOT_JSON, TOO_LARGE, NOT_AN_OBJECT, UNKNOWN_FIELD, MISSING_FIELD, BAD_FORMAT }

/**
 * Valida un perfil de firma v1. Nunca lanza y nunca guarda la excepción del parser JSON (su mensaje puede
 * llevar un trozo del texto). Los resultados nombran el campo, nunca el valor; un campo desconocido ni
 * siquiera se nombra, porque su nombre lo ha escrito el usuario.
 */
object SigningProfileParser {
    const val MAX_CHARS = 8192
    const val FORMAT = "kia-eu-signing-profile"
    const val VERSION = 1

    @OptIn(ExperimentalSerializationApi::class)
    private val parser = Json { exceptionsWithDebugInfo = false }

    private val UUID = Regex("^[0-9a-fA-F]{8}-([0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}$")
    private val REDIRECT_URI = Regex("^https://[\\x21-\\x7E]{1,192}$")
    private val PACKAGE_ID = Regex("^[a-z][a-z0-9_]*(\\.[a-z0-9_]+)+$")
    private val CLIENT_NAME = Regex("^[A-Za-z]{2,32}$")
    private val CLIENT_VERSION = Regex("^[0-9]{1,3}(\\.[0-9]{1,3}){1,3}$")
    private val OS_CODE = Regex("^[a-z]{2,16}$")
    private val OS_VERSION = Regex("^[0-9][0-9.]{0,9}$")
    private val DEVICE_MODEL = Regex("^[A-Za-z0-9 ._-]{1,40}$")
    private val NOTIFICATION_PROVIDER = Regex("^[A-Z_]{2,32}$")
    private val USER_AGENT = Regex("^[\\x20-\\x7E]{1,200}$")
    private val FINGERPRINT_PART = Regex("^[A-Za-z0-9]{8,32}$")
    private val BASE64_PADDED = Regex("^[A-Za-z0-9+/]+={0,2}$")
    private val PUSH_TYPE = Regex("^[A-Z]{2,16}$")

    private const val MAX_PACKAGE_ID = 100
    private const val MIN_STAMP_KEY_BYTES = 32
    private const val MAX_STAMP_KEY_BYTES = 128

    private val KNOWN_KEYS: Set<String> = ProfileField.entries.map { it.jsonKey }.toSet()

    fun parse(json: String): ProfileParseResult {
        if (json.length > MAX_CHARS) return invalid(ProfileInvalidReason.TOO_LARGE, null)
        val root = try {
            parser.parseToJsonElement(json)
        } catch (e: Exception) {
            return invalid(ProfileInvalidReason.NOT_JSON, null)
        }
        // Red de seguridad: con los accesores seguros no debería saltar nunca.
        return try {
            interpret(root as? JsonObject ?: return invalid(ProfileInvalidReason.NOT_AN_OBJECT, null))
        } catch (e: Exception) {
            invalid(ProfileInvalidReason.BAD_FORMAT, null)
        }
    }

    private fun interpret(obj: JsonObject): ProfileParseResult {
        if (obj.keys.any { it !in KNOWN_KEYS }) return invalid(ProfileInvalidReason.UNKNOWN_FIELD, null)
        for (field in ProfileField.entries) {
            if (field.jsonKey !in obj) return invalid(ProfileInvalidReason.MISSING_FIELD, field)
        }

        val format = text(obj, ProfileField.FORMAT)
        if (format != FORMAT) return badFormat(ProfileField.FORMAT)
        val version = obj[ProfileField.VERSION.jsonKey] as? JsonPrimitive
        if (version == null || version.isString || version.intOrNull != VERSION) return badFormat(ProfileField.VERSION)

        val values = HashMap<ProfileField, String>()
        for ((field, rule) in TEXT_RULES) {
            val value = text(obj, field)
            if (value == null || !rule(value)) return badFormat(field)
            values[field] = value
        }

        val stampText = text(obj, ProfileField.STAMP_KEY_BASE64)
        val stampKey = stampText?.let(::decodeStampKey) ?: return badFormat(ProfileField.STAMP_KEY_BASE64)

        return ProfileParseResult.Valid(
            SigningProfile(
                oneAppClientId = values.getValue(ProfileField.ONE_APP_CLIENT_ID),
                oneAppRedirectUri = values.getValue(ProfileField.ONE_APP_REDIRECT_URI),
                cciPackageId = values.getValue(ProfileField.CCI_PACKAGE_ID),
                cciClientName = values.getValue(ProfileField.CCI_CLIENT_NAME),
                cciClientVersion = values.getValue(ProfileField.CCI_CLIENT_VERSION),
                cciClientOsCode = values.getValue(ProfileField.CCI_CLIENT_OS_CODE),
                cciClientOsVersion = values.getValue(ProfileField.CCI_CLIENT_OS_VERSION),
                cciDeviceModel = values.getValue(ProfileField.CCI_DEVICE_MODEL),
                cciNotificationProvider = values.getValue(ProfileField.CCI_NOTIFICATION_PROVIDER),
                cciUserAgent = values.getValue(ProfileField.CCI_USER_AGENT),
                idpUserAgent = values.getValue(ProfileField.IDP_USER_AGENT),
                ccapiUserAgent = values.getValue(ProfileField.CCAPI_USER_AGENT),
                fingerprintSecret = values.getValue(ProfileField.FINGERPRINT_SECRET),
                fingerprintPiece = values.getValue(ProfileField.FINGERPRINT_PIECE),
                fingerprintSuffix = values.getValue(ProfileField.FINGERPRINT_SUFFIX),
                ccspServiceId = values.getValue(ProfileField.CCSP_SERVICE_ID),
                ccspApplicationId = values.getValue(ProfileField.CCSP_APPLICATION_ID),
                stampKey = stampKey,
                pushType = values.getValue(ProfileField.PUSH_TYPE),
            ),
        )
    }

    /** Reglas de forma de los campos de texto (todos menos FORMAT, VERSION y STAMP_KEY_BASE64). */
    private val TEXT_RULES: List<Pair<ProfileField, (String) -> Boolean>> = listOf(
        ProfileField.ONE_APP_CLIENT_ID to { v: String -> UUID.matches(v) },
        ProfileField.ONE_APP_REDIRECT_URI to { v: String -> REDIRECT_URI.matches(v) },
        ProfileField.CCI_PACKAGE_ID to { v: String -> v.length <= MAX_PACKAGE_ID && PACKAGE_ID.matches(v) },
        ProfileField.CCI_CLIENT_NAME to { v: String -> CLIENT_NAME.matches(v) },
        ProfileField.CCI_CLIENT_VERSION to { v: String -> CLIENT_VERSION.matches(v) },
        ProfileField.CCI_CLIENT_OS_CODE to { v: String -> OS_CODE.matches(v) },
        ProfileField.CCI_CLIENT_OS_VERSION to { v: String -> OS_VERSION.matches(v) },
        ProfileField.CCI_DEVICE_MODEL to { v: String -> DEVICE_MODEL.matches(v) },
        ProfileField.CCI_NOTIFICATION_PROVIDER to { v: String -> NOTIFICATION_PROVIDER.matches(v) },
        ProfileField.CCI_USER_AGENT to { v: String -> USER_AGENT.matches(v) },
        ProfileField.IDP_USER_AGENT to { v: String -> USER_AGENT.matches(v) },
        ProfileField.CCAPI_USER_AGENT to { v: String -> USER_AGENT.matches(v) },
        ProfileField.FINGERPRINT_SECRET to { v: String -> FINGERPRINT_PART.matches(v) },
        ProfileField.FINGERPRINT_PIECE to { v: String -> FINGERPRINT_PART.matches(v) },
        ProfileField.FINGERPRINT_SUFFIX to { v: String -> FINGERPRINT_PART.matches(v) },
        ProfileField.CCSP_SERVICE_ID to { v: String -> UUID.matches(v) },
        ProfileField.CCSP_APPLICATION_ID to { v: String -> UUID.matches(v) },
        ProfileField.PUSH_TYPE to { v: String -> PUSH_TYPE.matches(v) },
    )

    /** Base64 estándar con relleno que decodifica a 32..128 bytes; si no, null. */
    private fun decodeStampKey(text: String): ByteArray? {
        if (text.length % 4 != 0 || !BASE64_PADDED.matches(text)) return null
        val bytes = try {
            Base64.getDecoder().decode(text)
        } catch (e: IllegalArgumentException) {
            return null
        }
        return bytes.takeIf { it.size in MIN_STAMP_KEY_BYTES..MAX_STAMP_KEY_BYTES }
    }

    /** El valor si es un JSON string; números, booleanos, null, objetos y arrays dan null. */
    private fun text(obj: JsonObject, field: ProfileField): String? {
        val primitive = obj[field.jsonKey] as? JsonPrimitive ?: return null
        if (!primitive.isString) return null
        return primitive.contentOrNull
    }

    private fun badFormat(field: ProfileField): ProfileParseResult.Invalid = invalid(ProfileInvalidReason.BAD_FORMAT, field)

    private fun invalid(reason: ProfileInvalidReason, field: ProfileField?): ProfileParseResult.Invalid =
        ProfileParseResult.Invalid(reason, field)
}
