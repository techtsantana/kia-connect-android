// Derivado de hyundai_kia_connect_api (MIT), hyundai_kia_connect_api/utils.py.
package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlin.math.roundToInt
import kotlin.math.truncate

/**
 * Lectura tolerante del árbol JSON de la API de Kia.
 *
 * Los tipos cambian de un coche a otro (un mismo campo llega como `0` o como `false`, como `22.0`
 * o como `"OFF"`), así que cada conversión acepta lo que entiende y devuelve null en lo demás.
 * Nada de aquí lanza: solo se usan casts seguros (`as?`) y las variantes `*OrNull`, porque las que
 * lanzan llevan el valor leído en el mensaje de la excepción.
 */
internal object JsonPaths {

    /**
     * Baja por [dotted] ("A.B.C") como `get_child_value`: claves sobre objetos y, sobre arrays, un
     * segmento numérico como índice. Cualquier otra cosa da null.
     */
    fun path(root: JsonElement?, dotted: String): JsonElement? {
        var current: JsonElement = root ?: return null
        for (segment in dotted.split('.')) {
            val node = current
            val next: JsonElement? = when (node) {
                is JsonObject -> node[segment]
                is JsonArray -> segment.toIntOrNull()?.let { index -> node.getOrNull(index) }
                else -> null
            }
            current = next ?: return null
        }
        return current
    }

    /** Booleano sin comillas tal cual; número sin comillas `!= 0`; cadenas, objetos y JsonNull, null. */
    fun bool(element: JsonElement?): Boolean? {
        val primitive = unquoted(element) ?: return null
        primitive.booleanOrNull?.let { return it }
        return number(primitive)?.let { it != 0.0 }
    }

    /** `flag_or_none`: solo 0/1 (numéricos o booleanos); el resto, null. */
    fun flag(element: JsonElement?): Boolean? {
        val primitive = unquoted(element) ?: return null
        primitive.booleanOrNull?.let { return it }
        return when (number(primitive)) {
            0.0 -> false
            1.0 -> true
            else -> null
        }
    }

    /** Estado de un actuador: 1 encendido; 0 o 2 apagado; el resto, null. */
    fun onOffState(element: JsonElement?): Boolean? = when (number(unquoted(element))) {
        1.0 -> true
        0.0, 2.0 -> false
        else -> null
    }

    /** Número entero, o decimal con parte decimal 0 (`100.0` da 100). Si no, null. */
    fun int(element: JsonElement?): Int? {
        val value = number(unquoted(element)) ?: return null
        if (value != truncate(value)) return null
        return toIntInRange(value)
    }

    /** Como `int()` de Python: trunca la parte decimal. Fuera del rango de Int, null. */
    fun truncatedInt(element: JsonElement?): Int? {
        val value = number(unquoted(element)) ?: return null
        return toIntInRange(truncate(value))
    }

    /** Cualquier número, o una cadena numérica (`"22.0"`). Infinito y NaN dan null. */
    fun double(element: JsonElement?): Double? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        return primitive.contentOrNull?.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    /** El contenido del primitivo, sea cadena o número. Objetos, arrays y JsonNull dan null. */
    fun string(element: JsonElement?): String? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        return primitive.contentOrNull
    }

    /** Como [string], pero sin comillas solo vale un número: un booleano da null, no el texto «true». */
    fun textOrNumber(element: JsonElement?): String? {
        val primitive = element as? JsonPrimitive ?: return null
        if (!primitive.isString && number(primitive) == null) return null
        return string(primitive)
    }

    private fun unquoted(element: JsonElement?): JsonPrimitive? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull || primitive.isString) return null
        return primitive
    }

    private fun number(primitive: JsonPrimitive?): Double? =
        primitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun toIntInRange(whole: Double): Int? {
        if (whole < Int.MIN_VALUE || whole > Int.MAX_VALUE) return null
        return whole.roundToInt()
    }
}
