package io.github.techtsantana.kiaconnect.core.readings

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate

/**
 * Formato v1 de `READING_HISTORY` (#38, ADR-0013).
 *
 * `{"v":1,"own":"<8 hex>","on":true,"at":<s>|null,"seen":<día>|null,"r":[[día,fuel,range,unit,odo,bat],…]}`
 *
 * Los días van como `epochDay`; `at` es la única hora, en segundos; `unit` 1 = km y 2 = mi; lo que falta, `null`. No lleva
 * el usuario, el identificador del coche, su nombre ni el VIN: `own` es la marca que calcula la sesión.
 *
 * `decode` nunca lanza y es estricto: tamaño, claves, longitud de fila, rangos y días ascendentes. Cualquier fallo, u otra
 * versión, da null, y quien llama no lo sobrescribe. Solo accesores `as?` y `*OrNull` (sus excepciones llevarían el valor).
 */
object ReadingHistoryCodec {
    const val VERSION = 1

    /** El peor caso, [ReadingRules.MAX_ROWS] filas, ocupa unos 14 100. */
    const val MAX_CHARS = 16_384

    /** [owner]: marca de la cuenta y el coche. `toString` sin marca ni datos. */
    class Stored(val owner: String, val history: ReadingHistory) {
        override fun toString(): String = "Stored(<redactado>)"
    }

    private const val V = "v"
    private const val OWNER = "own"
    private const val ON = "on"
    private const val AT = "at"
    private const val SEEN = "seen"
    private const val ROWS = "r"
    private val KEYS = setOf(V, OWNER) + setOf(ON, AT) + setOf(SEEN, ROWS)
    private val OWNER_FORMAT = Regex("^[0-9a-f]{8}$")
    private const val ROW_SIZE = 6
    private const val UNIT_KM = 1
    private const val UNIT_MILES = 2

    /** Un día de margen: la hora mínima, en una zona al oeste de UTC, cae en el día anterior. */
    private val MIN_DAY = Math.floorDiv(ReadingRules.MIN_AT.epochSecond, 86_400L) - 1

    /** Un tope holgado (año 9999): por encima, pasar la hora a milisegundos podría desbordar. */
    private const val MAX_SECONDS = 253_402_300_799L
    private const val MAX_DAY = MAX_SECONDS / 86_400L

    @OptIn(ExperimentalSerializationApi::class)
    private val parser = Json { exceptionsWithDebugInfo = false }

    /** JSON compacto v1. Con `UNDECIDED` no se llama: es que no haya entrada. */
    fun encode(owner: String, history: ReadingHistory): String = buildJsonObject {
        put(V, VERSION)
        put(OWNER, owner)
        put(ON, history.mode == SavingMode.ON)
        put(AT, history.lastAt?.epochSecond)
        put(SEEN, history.expirySeen?.toEpochDay())
        put(ROWS, buildJsonArray { history.readings.forEach { add(row(it)) } })
    }.toString()

    fun decode(json: String): Stored? {
        if (json.length > MAX_CHARS) return null
        return try {
            (parser.parseToJsonElement(json) as? JsonObject)?.let(::interpret)
        } catch (e: Exception) {
            null
        }
    }

    private fun row(reading: SavedReading): JsonArray = buildJsonArray {
        add(JsonPrimitive(reading.day.toEpochDay()))
        add(JsonPrimitive(reading.fuelPercent))
        add(JsonPrimitive(reading.range))
        add(
            JsonPrimitive(
                when (reading.rangeUnit) {
                    DistanceUnit.KM -> UNIT_KM
                    DistanceUnit.MILES -> UNIT_MILES
                    null -> null
                },
            ),
        )
        add(JsonPrimitive(reading.odometerKm))
        add(JsonPrimitive(reading.battery12vPercent))
    }

    private fun interpret(obj: JsonObject): Stored? {
        if (obj.keys != KEYS) return null
        if (numeric(obj[V])?.intOrNull != VERSION) return null
        val owner = (obj[OWNER] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!OWNER_FORMAT.matches(owner)) return null
        val on = numeric(obj[ON])?.booleanOrNull ?: return null
        val rows = (obj[ROWS] as? JsonArray)?.takeIf { it.size <= ReadingRules.MAX_ROWS } ?: return null

        val readings = ArrayList<SavedReading>(rows.size)
        for (element in rows) {
            val reading = reading(element) ?: return null
            if (readings.isNotEmpty() && !reading.day.isAfter(readings.last().day)) return null
            readings += reading
        }
        val at = optional(obj[AT]) { it.longOrNull?.takeIf(::isInstant) } ?: return null
        if ((at.value == null) != readings.isEmpty()) return null
        val seen = optional(obj[SEEN]) { it.longOrNull?.takeIf(::isDay) } ?: return null
        val history = ReadingHistory(
            mode = if (on) SavingMode.ON else SavingMode.OFF,
            readings = readings,
            lastAt = at.value?.let(Instant::ofEpochSecond),
            expirySeen = seen.value?.let(LocalDate::ofEpochDay),
        )
        return Stored(owner, history)
    }

    private fun reading(element: JsonElement): SavedReading? {
        val cells = (element as? JsonArray)?.takeIf { it.size == ROW_SIZE } ?: return null
        val day = numeric(cells[0])?.longOrNull?.takeIf(::isDay) ?: return null
        val fuel = optional(cells[1]) { it.intOrNull?.takeIf(ReadingRules::isPercent) } ?: return null
        val range = optional(cells[2]) { it.doubleOrNull?.takeIf(ReadingRules::isRange) } ?: return null
        val unit = optional(cells[3]) { unitOf(it.intOrNull) } ?: return null
        val odometer = optional(cells[4]) { it.doubleOrNull?.takeIf(ReadingRules::isOdometer) } ?: return null
        val battery = optional(cells[5]) { it.intOrNull?.takeIf(ReadingRules::isPercent) } ?: return null
        if ((range.value == null) != (unit.value == null)) return null
        return SavedReading(LocalDate.ofEpochDay(day), fuel.value, range.value, unit.value, odometer.value, battery.value)
            .takeIf(ReadingRules::hasData)
    }

    private fun unitOf(code: Int?): DistanceUnit? = when (code) {
        UNIT_KM -> DistanceUnit.KM
        UNIT_MILES -> DistanceUnit.MILES
        else -> null
    }

    /** Un valor opcional ya validado: `Field(null)` si es null; null (el del llamante) si es inválido. */
    private class Field<T>(val value: T?)

    private fun <T : Any> optional(element: JsonElement?, read: (JsonPrimitive) -> T?): Field<T>? {
        if (element is JsonNull) return Field(null)
        return numeric(element)?.let(read)?.let { Field(it) }
    }

    /** Un número o un booleano: nunca un texto entre comillas ni `null`. */
    private fun numeric(element: JsonElement?): JsonPrimitive? =
        (element as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }

    private fun isDay(value: Long): Boolean = value in MIN_DAY..MAX_DAY

    private fun isInstant(value: Long): Boolean = value in ReadingRules.MIN_AT.epochSecond..MAX_SECONDS
}
