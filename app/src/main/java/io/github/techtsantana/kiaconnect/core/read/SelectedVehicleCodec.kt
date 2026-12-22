package io.github.techtsantana.kiaconnect.core.read

import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleDetails
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Formato v2 de `SELECTED_VEHICLE` (#8, ampliado en #36): la ficha mínima del vehículo elegido, sin VIN, `raw` ni matrícula.
 *
 * `{"v":2,"vehicleId":"…","nickname":…|null,"vehicleName":…|null,"typeCode":…|null,"ccs2":<int>|null,
 * "details":null|{"year":…|null,"regDate":…|null}}`
 *
 * La v1 es igual sin `details` y se sigue leyendo (`details` = null); siempre se escribe v2. `details` solo lleva el año
 * del modelo y la fecha de alta sin hora: el conjunto de claves es cerrado también ahí dentro.
 *
 * Nunca lanza; un `decode` inválido da null. Solo accesores `as?` y `*OrNull` (sus excepciones llevarían el valor).
 * Los nombres se recortan a [MAX_NAME] caracteres y se les quitan los caracteres de control; un `typeCode` o un `ccs2`
 * fuera de forma se guardan como null. Así [minimal] coincide con `decode(encode(v))` para todo `vehicleId` válido.
 */
object SelectedVehicleCodec {
    const val VERSION = 2

    /** La anterior a la ficha del coche (#36). */
    private const val VERSION_1 = 1

    private const val MAX_NAME = 100
    private const val MAX_CHARS = 1024
    private const val MAX_CCS2 = 99
    private val VEHICLE_ID = Regex("^[A-Za-z0-9-]{1,64}$")
    private val TYPE_CODE = Regex("^[A-Z]{1,8}$")

    private const val V = "v"
    private const val VEHICLE_ID_KEY = "vehicleId"
    private const val NICKNAME = "nickname"
    private const val VEHICLE_NAME = "vehicleName"
    private const val TYPE_CODE_KEY = "typeCode"
    private const val CCS2 = "ccs2"
    private const val DETAILS = "details"
    private const val YEAR = "year"
    private const val REG_DATE = "regDate"
    private val KEYS_V1 = setOf(V, VEHICLE_ID_KEY, NICKNAME, VEHICLE_NAME, TYPE_CODE_KEY, CCS2)
    private val KEYS_V2 = KEYS_V1 + DETAILS
    private val DETAILS_KEYS = setOf(YEAR, REG_DATE)

    @OptIn(ExperimentalSerializationApi::class)
    private val parser = Json { exceptionsWithDebugInfo = false }

    /** JSON compacto v2. No escribe nunca `vin`, `raw` ni la hora de `regDate`. */
    fun encode(vehicle: Vehicle): String {
        val clean = minimal(vehicle)
        return buildJsonObject {
            put(V, VERSION)
            put(VEHICLE_ID_KEY, clean.vehicleId)
            put(NICKNAME, clean.nickname)
            put(VEHICLE_NAME, clean.vehicleName)
            put(TYPE_CODE_KEY, clean.typeCode)
            put(CCS2, clean.ccs2ProtocolSupport)
            val details = clean.details
            if (details == null) {
                put(DETAILS, JsonNull)
            } else {
                putJsonObject(DETAILS) {
                    put(YEAR, details.modelYear)
                    put(REG_DATE, details.registeredOn)
                }
            }
        }.toString()
    }

    /** El [Vehicle] mínimo (vin null y raw vacío), o null si [json] no es una ficha v1 o v2 válida. */
    fun decode(json: String): Vehicle? {
        if (json.length > MAX_CHARS) return null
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

    /**
     * Lo mismo que guardarían y recuperarían [encode] y [decode], sin pasar por texto: nombres recortados, ficha saneada,
     * sin VIN ni raw. Si `vehicleId` no casa la regla, lo devuelve igualmente (el lector lo rechazará como InvalidVehicle).
     */
    fun minimal(vehicle: Vehicle): Vehicle {
        val typeCode = vehicle.typeCode?.takeIf { TYPE_CODE.matches(it) }
        return Vehicle(
            vehicleId = vehicle.vehicleId,
            nickname = cleanName(vehicle.nickname),
            vehicleName = cleanName(vehicle.vehicleName),
            vin = null,
            typeCode = typeCode,
            engineType = EngineType.fromTypeCode(typeCode),
            details = vehicle.details?.normalized(),
            ccs2ProtocolSupport = vehicle.ccs2ProtocolSupport?.takeIf { it in 0..MAX_CCS2 },
            raw = JsonObject(emptyMap()),
        )
    }

    private fun cleanName(name: String?): String? =
        name?.filterNot { it.isISOControl() }?.take(MAX_NAME)?.takeIf { it.isNotEmpty() }

    private fun interpret(obj: JsonObject): Vehicle? {
        val version = (obj[V] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return null
        val keys = when (version) {
            VERSION_1 -> KEYS_V1
            VERSION -> KEYS_V2
            else -> return null
        }
        if (!keys.containsAll(obj.keys)) return null
        val vehicleId = (obj[VEHICLE_ID_KEY] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!VEHICLE_ID.matches(vehicleId)) return null
        val nickname = optionalName(obj[NICKNAME]) ?: return null
        val vehicleName = optionalName(obj[VEHICLE_NAME]) ?: return null
        val typeCode = optionalString(obj[TYPE_CODE_KEY]) { TYPE_CODE.matches(it) } ?: return null
        val ccs2 = optionalCcs2(obj[CCS2]) ?: return null
        val details = optionalDetails(obj[DETAILS]) ?: return null
        return Vehicle(
            vehicleId = vehicleId,
            nickname = nickname.value,
            vehicleName = vehicleName.value,
            vin = null,
            typeCode = typeCode.value,
            engineType = EngineType.fromTypeCode(typeCode.value),
            details = details.value,
            ccs2ProtocolSupport = ccs2.value,
            raw = JsonObject(emptyMap()),
        )
    }

    /** Un campo opcional ya validado: `Field(null)` si falta o es null; null (el del llamante) si es inválido. */
    private class Field<T>(val value: T?)

    private fun optionalName(element: JsonElement?): Field<String>? =
        optionalString(element) { it.length in 1..MAX_NAME && it.none(Char::isISOControl) }

    private fun optionalString(element: JsonElement?, valid: (String) -> Boolean): Field<String>? {
        if (element == null || element is JsonNull) return Field(null)
        val primitive = element as? JsonPrimitive ?: return null
        if (!primitive.isString) return null
        val text = primitive.contentOrNull ?: return null
        return if (valid(text)) Field(text) else null
    }

    /** Solo [DETAILS_KEYS], y cada valor igual a su versión saneada. En una ficha v1 la clave no está: `Field(null)`. */
    private fun optionalDetails(element: JsonElement?): Field<VehicleDetails>? {
        if (element == null || element is JsonNull) return Field(null)
        val obj = element as? JsonObject ?: return null
        if (!DETAILS_KEYS.containsAll(obj.keys)) return null
        val year = optionalString(obj[YEAR]) { true } ?: return null
        val registered = optionalString(obj[REG_DATE]) { true } ?: return null
        val details = VehicleDetails(year.value, registered.value)
        return if (details == details.normalized()) Field(details) else null
    }

    private fun optionalCcs2(element: JsonElement?): Field<Int>? {
        if (element == null || element is JsonNull) return Field(null)
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive.isString) return null
        val value = primitive.intOrNull ?: return null
        return if (value in 0..MAX_CCS2) Field(value) else null
    }
}
