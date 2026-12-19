package io.github.techtsantana.kiaconnect.core.read

import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.Vehicle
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

/**
 * Formato v1 de `SELECTED_VEHICLE` (#8): la ficha mínima del vehículo elegido, sin VIN, `raw`, año ni matrícula.
 *
 * `{"v":1,"vehicleId":"…","nickname":…|null,"vehicleName":…|null,"typeCode":…|null,"ccs2":<int>|null}`
 *
 * Nunca lanza; un `decode` inválido da null. Solo accesores `as?` y `*OrNull` (sus excepciones llevarían el valor).
 * Los nombres se recortan a [MAX_NAME] caracteres y se les quitan los caracteres de control; un `typeCode` o un `ccs2`
 * fuera de forma se guardan como null. Así [minimal] coincide con `decode(encode(v))` para todo `vehicleId` válido.
 */
object SelectedVehicleCodec {
    const val VERSION = 1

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
    private val KEYS = setOf(V, VEHICLE_ID_KEY, NICKNAME, VEHICLE_NAME, TYPE_CODE_KEY, CCS2)

    @OptIn(ExperimentalSerializationApi::class)
    private val parser = Json { exceptionsWithDebugInfo = false }

    /** JSON compacto v1. No escribe nunca `vin`, `year`, `regDate` ni `raw`. */
    fun encode(vehicle: Vehicle): String {
        val clean = minimal(vehicle)
        return buildJsonObject {
            put(V, VERSION)
            put(VEHICLE_ID_KEY, clean.vehicleId)
            put(NICKNAME, clean.nickname)
            put(VEHICLE_NAME, clean.vehicleName)
            put(TYPE_CODE_KEY, clean.typeCode)
            put(CCS2, clean.ccs2ProtocolSupport)
        }.toString()
    }

    /** El [Vehicle] mínimo (vin, year, registrationDate null y raw vacío), o null si [json] no es una ficha v1 válida. */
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
     * Lo mismo que guardarían y recuperarían [encode] y [decode], sin pasar por texto: nombres recortados, sin VIN ni
     * raw. Si `vehicleId` no casa la regla, lo devuelve igualmente (el lector lo rechazará como InvalidVehicle).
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
            year = null,
            registrationDate = null,
            ccs2ProtocolSupport = vehicle.ccs2ProtocolSupport?.takeIf { it in 0..MAX_CCS2 },
            raw = JsonObject(emptyMap()),
        )
    }

    private fun cleanName(name: String?): String? =
        name?.filterNot { it.isISOControl() }?.take(MAX_NAME)?.takeIf { it.isNotEmpty() }

    private fun interpret(obj: JsonObject): Vehicle? {
        if (!KEYS.containsAll(obj.keys)) return null
        val version = obj[V] as? JsonPrimitive ?: return null
        if (version.isString || version.intOrNull != VERSION) return null
        val vehicleId = (obj[VEHICLE_ID_KEY] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!VEHICLE_ID.matches(vehicleId)) return null
        val nickname = optionalName(obj[NICKNAME]) ?: return null
        val vehicleName = optionalName(obj[VEHICLE_NAME]) ?: return null
        val typeCode = optionalString(obj[TYPE_CODE_KEY]) { TYPE_CODE.matches(it) } ?: return null
        val ccs2 = optionalCcs2(obj[CCS2]) ?: return null
        return Vehicle(
            vehicleId = vehicleId,
            nickname = nickname.value,
            vehicleName = vehicleName.value,
            vin = null,
            typeCode = typeCode.value,
            engineType = EngineType.fromTypeCode(typeCode.value),
            year = null,
            registrationDate = null,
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

    private fun optionalCcs2(element: JsonElement?): Field<Int>? {
        if (element == null || element is JsonNull) return Field(null)
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive.isString) return null
        val value = primitive.intOrNull ?: return null
        return if (value in 0..MAX_CCS2) Field(value) else null
    }
}
