package io.github.techtsantana.kiaconnect.core

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

/**
 * Copia redactada de un JSON de Kia para la vista en crudo (#9). Siempre redactada: no hay conmutador (QT9-2).
 *
 * Kotlin puro. Recorre el árbol con una profundidad máxima ([MAX_DEPTH]) y aplica, por este orden y sobre cada par
 * clave-valor de cada objeto (también dentro de los arrays):
 *
 * 0. Profundidad: un objeto o array a más de [MAX_DEPTH] niveles → [REDACTED] (sin `StackOverflowError`).
 * 1. Subárbol de ubicación o dirección (`location`, `geocoord`, `coord`, `gps`, `position`, `address`, `addr…`, o una
 *    palabra de lugar) → el valor entero pasa a [REDACTED].
 * 2. Coordenadas sueltas, por palabra (`lat`, `lon`, `long`, `altitude`…; `e6` como sufijo) → [REDACTED].
 * 3. VIN (palabra `vin`) → `Redactor.vin`.
 * 4. Secretos (`token`, `password`, `pin`, `secret`) → `Redactor.secret`.
 * 5. Identificadores (última palabra `id`/`uid`, ids del módem y de la línea) → `Redactor.id`; un objeto o array,
 *    [REDACTED] entero.
 * 6. Nombres y contacto → [REDACTED] (con `@`, `Redactor.email`).
 * 7. El resto de objetos y arrays se recorre.
 * 8. En cualquier texto no cubierto antes se buscan, sin anclas, VIN, UUID, email, JWT, matrícula y pares de
 *    coordenadas, y se sustituye solo el trozo encontrado. Los números solo se redactan por clave.
 *
 * Solo accesores `as?` y `*OrNull`. Nunca lanza ni guarda una excepción.
 */
object RawJsonRedactor {
    const val MAX_CHARS = 200_000
    const val MAX_DEPTH = 64
    const val REDACTED = "<redactado>"
    const val UNAVAILABLE = "No se puede mostrar este bloque."

    private const val TRUNCATED = "\n… (recortado)"
    private val REDACTED_VALUE = JsonPrimitive(REDACTED)

    @OptIn(ExperimentalSerializationApi::class)
    private val printer = Json {
        prettyPrint = true
        exceptionsWithDebugInfo = false
    }

    // Partir una clave en palabras: separadores, camelCase, siglas (VINNumber → VIN, Number) y paso entre letra y dígito.
    private val SEPARATORS = Regex("""[_\-.\s]+""")
    private val CAMEL = Regex("""(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])""")
    private val DIGITS = Regex("""(?<=\d)(?=[A-Za-z])|(?<=[A-Za-z]{2})(?=\d)""")

    private val LOCATION_PARTS = setOf("location", "geocoord", "coord", "gps", "position", "address")
    private val PLACE_WORDS = setOf("street", "city", "zip", "postal", "poi", "destination", "place")
    private val COORD_WORDS = setOf("lat", "lon", "lng", "long", "latitude", "longitude", "alt", "altitude")
    private const val E6 = "e6"
    private val SECRET_WORDS = setOf("token", "password", "pin", "secret")
    private val ID_LAST_WORDS = setOf("id", "uid")
    private val ID_WORDS = setOf("uuid", "imei", "iccid", "msisdn", "imsi", "phone", "mobile", "serial", "tmu")
    private val ID_KEYS = setOf("serialno", "tmunum", "msgid")
    private val NAME_KEYS = setOf("owner", "first", "last", "user", "full", "nick").map { it + "name" }.toSet() + "name"
    private val MAIL_WORDS = setOf("email", "mail")

    // Formas buscadas dentro de un texto (regla 8). El VIN exige al menos una letra y un dígito.
    private val VIN_SHAPE = Regex("""\b(?=[A-HJ-NPR-Z0-9]*[A-HJ-NPR-Z])(?=[A-HJ-NPR-Z0-9]*\d)[A-HJ-NPR-Z0-9]{17}\b""")
    private val UUID_SHAPE = Regex("""\b[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}\b""")
    private val EMAIL_SHAPE = Regex("""[^@\s"]+@[^@\s"]+\.[^@\s"]+""")
    private val JWT_SHAPE = Regex("""\beyJ[A-Za-z0-9_-]+(\.[A-Za-z0-9_-]+){0,2}""")
    private val PLATE_SHAPE = Regex("""\b\d{4}[ -]?[BCDFGHJKLMNPRSTVWXYZ]{3}\b""")
    private val COORD_PAIR_SHAPE = Regex("""-?\d{1,3}\.\d{4,}\s*[,;]\s*-?\d{1,3}\.\d{4,}""")

    /** Copia redactada; nunca lanza. Un objeto o array a más de [MAX_DEPTH] niveles → `JsonPrimitive(REDACTED)`. */
    fun redact(element: JsonElement): JsonElement = redactElement(element, 1)

    /**
     * [redact] + JSON con sangría. Si pasa de [MAX_CHARS], se corta y termina en "\n… (recortado)". Si no se puede
     * codificar, [UNAVAILABLE] (sin la excepción).
     */
    fun toRedactedText(element: JsonElement): String {
        val text = try {
            printer.encodeToString(JsonElement.serializer(), redact(element))
        } catch (e: RuntimeException) {
            return UNAVAILABLE
        }
        return if (text.length > MAX_CHARS) text.take(MAX_CHARS) + TRUNCATED else text
    }

    /** Palabras de una clave, en minúsculas con `Locale.ROOT` (`latitudeE6` → `latitude`, `e6`). */
    internal fun words(key: String): List<String> = key.split(SEPARATORS)
        .flatMap { it.split(CAMEL) }
        .flatMap { it.split(DIGITS) }
        .filter { it.isNotEmpty() }
        .map { it.lowercase(Locale.ROOT) }

    private fun flat(key: String): String =
        key.lowercase(Locale.ROOT).filterNot { it == '_' || it == '-' || it == '.' }

    private fun redactElement(element: JsonElement, level: Int): JsonElement = when (element) {
        is JsonObject -> if (level > MAX_DEPTH) {
            REDACTED_VALUE
        } else {
            JsonObject(element.mapValues { (key, value) -> redactPair(key, value, level) })
        }
        is JsonArray -> if (level > MAX_DEPTH) {
            REDACTED_VALUE
        } else {
            JsonArray(element.map { redactElement(it, level + 1) })
        }
        is JsonPrimitive -> redactPrimitive(element)
    }

    /** Reglas 1-7 para el valor [value] de la clave [key] de un objeto que está en el nivel [level]. */
    private fun redactPair(key: String, value: JsonElement, level: Int): JsonElement {
        val words = words(key)
        val flat = flat(key)
        val primitive = value as? JsonPrimitive
        return when {
            isLocation(flat, words) -> REDACTED_VALUE
            isCoordinate(words) -> REDACTED_VALUE
            "vin" in words -> {
                val text = primitive?.takeIf { it.isString }?.contentOrNull
                if (text == null) REDACTED_VALUE else JsonPrimitive(Redactor.vin(text))
            }
            words.any { it in SECRET_WORDS } || "token" in flat ->
                if (primitive == null) REDACTED_VALUE else JsonPrimitive(Redactor.secret(primitive.contentOrNull))
            isIdentifier(flat, words) ->
                if (primitive == null) REDACTED_VALUE else JsonPrimitive(Redactor.id(primitive.contentOrNull))
            flat in NAME_KEYS || words.any { it in MAIL_WORDS } -> {
                val text = primitive?.takeIf { it.isString }?.contentOrNull
                if (text != null && '@' in text) JsonPrimitive(Redactor.email(text)) else REDACTED_VALUE
            }
            else -> redactElement(value, level + 1)
        }
    }

    private fun isLocation(flat: String, words: List<String>): Boolean =
        LOCATION_PARTS.any { it in flat } || flat.startsWith("addr") || words.any { it in PLACE_WORDS }

    private fun isCoordinate(words: List<String>): Boolean = words.any { word ->
        word in COORD_WORDS || (word.endsWith(E6) && word.removeSuffix(E6) in COORD_WORDS)
    }

    private fun isIdentifier(flat: String, words: List<String>): Boolean =
        words.lastOrNull() in ID_LAST_WORDS || words.any { it in ID_WORDS } || flat in ID_KEYS

    /** Regla 8: solo los textos; números, booleanos y null quedan igual. */
    private fun redactPrimitive(primitive: JsonPrimitive): JsonPrimitive {
        if (!primitive.isString) return primitive
        val text = primitive.contentOrNull ?: return primitive
        val redacted = redactText(text)
        return if (redacted == text) primitive else JsonPrimitive(redacted)
    }

    private fun redactText(text: String): String {
        var out = VIN_SHAPE.replace(text) { Redactor.vin(it.value) }
        out = UUID_SHAPE.replace(out) { Redactor.id(it.value) }
        // Sin '@' no puede haber email: se evita recorrer un texto largo con la búsqueda.
        if ('@' in out) out = EMAIL_SHAPE.replace(out) { Redactor.email(it.value) }
        out = JWT_SHAPE.replace(out) { Redactor.secret(it.value) }
        out = PLATE_SHAPE.replace(out) { REDACTED }
        out = COORD_PAIR_SHAPE.replace(out) { REDACTED }
        return out
    }
}
