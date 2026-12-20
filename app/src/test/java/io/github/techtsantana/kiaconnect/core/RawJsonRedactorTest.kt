package io.github.techtsantana.kiaconnect.core

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CA1-CA3b de #9: RawJsonRedactor. Todos los valores son sintéticos: VIN `TESTVIN…`/`TEST…`, el UUID ficticio
 * `00000000-…-0000000000NN` y coordenadas distintas de 0 solo como literales de este test (nunca en `fixtures/`). Los
 * mensajes de fallo no imprimen el texto redactado.
 */
class RawJsonRedactorTest {

    private val redacted = JsonPrimitive(RawJsonRedactor.REDACTED)

    @Test
    fun keyWords() {
        assertEquals(listOf("start", "lat"), RawJsonRedactor.words("startLat"))
        assertEquals(listOf("latitude", "e6"), RawJsonRedactor.words("latitudeE6"))
        assertEquals(listOf("vehicle", "id"), RawJsonRedactor.words("vehicleId"))
        assertEquals(listOf("tmu", "num"), RawJsonRedactor.words("tmuNum"))
        assertEquals(listOf("total"), RawJsonRedactor.words("Total"))
        assertEquals(listOf("vin", "number"), RawJsonRedactor.words("VINNumber"))
        assertEquals(listOf("gps", "lat"), RawJsonRedactor.words("GPSLat"))
        assertEquals(listOf("device", "id"), RawJsonRedactor.words("deviceID"))
        assertEquals(listOf("row", "1"), RawJsonRedactor.words("Row1"))
    }

    /** CA1: la latitud sintética del estado no sale, y `Location` es `<redactado>` entero. También en arrays (P2-2). */
    @Test
    fun redactsCoordinatesAtAnyDepth() {
        val body = Fixtures.read("carstatus_latest_hev.json")
            .replace("\"Latitude\": 0.0", "\"Latitude\": $LAT")
            .replace("\"Longitude\": 0.0", "\"Longitude\": $LON")
        assertTrue("la sustitución no se aplicó", body.contains(LAT))
        val raw = (KiaResponseParser.parseCarStatus(body) as ApiResult.Success).value.raw

        val out = RawJsonRedactor.redact(raw) as JsonObject
        val text = RawJsonRedactor.toRedactedText(raw)

        assertEquals(redacted, out["Location"])
        assertFalse("latitud en claro", text.contains(LAT))
        assertFalse("longitud en claro", text.contains(LON))
        assertTrue("se perdió el odómetro", text.contains("12345.6"))

        val nested = parse(
            """{"a":{"b":[{"c":[{"startLat":$LAT,"endLon":$LON}]},{"lat":$LAT}],"Lng":$LON,"long":$LON,"alt":$ALT}}""",
        )
        val nestedText = RawJsonRedactor.toRedactedText(nested)
        for (value in listOf(LAT, LON, ALT)) assertFalse("coordenada en claro", nestedText.contains(value))
    }

    /** CA1 (S1.1): subárboles de ubicación y dirección enteros, y claves compuestas de coordenadas. */
    @Test
    fun redactsLocationSubtrees() {
        val json = parse(
            """
            {
              "Location": { "Foo": 1, "TimeStamp": { "Year": 2020 } },
              "gpsDetail": { "coord": { "x": $LAT } },
              "address": "Calle de Prueba 1",
              "addrLine": "Portal 2",
              "city": "Ciudad de Prueba",
              "parkPosition": { "x": $LON },
              "long": $LON,
              "startLat": $LAT,
              "endLon": $LON,
              "latitudeE6": 12345678,
              "trips": [ { "startLat": $LAT, "destination": "Sitio de prueba" } ]
            }
            """,
        ) as JsonObject

        val out = RawJsonRedactor.redact(json) as JsonObject
        for (key in listOf("Location", "gpsDetail", "address", "addrLine") + listOf("city", "parkPosition", "long")) {
            assertEquals(key, redacted, out[key])
        }
        for (key in listOf("startLat", "endLon", "latitudeE6")) assertEquals(key, redacted, out[key])
        val text = RawJsonRedactor.toRedactedText(json)
        for (value in listOf(LAT, LON, "12345678", "Calle", "Portal", "Ciudad", "Sitio")) {
            assertFalse("valor de ubicación en claro", text.contains(value))
        }
    }

    /** CA2: por clave y por forma (VIN → `***1234`, ids → `id:` y cuatro caracteres). */
    @Test
    fun redactsByKeyAndShape() {
        val json = parse(
            """
            {
              "vin": "TESTVIN0000001234",
              "VINNumber": "TESTVIN0000005678",
              "vehicleId": "00000000-0000-0000-0000-000000000042",
              "msgId": "00000000-0000-0000-0000-000000000043",
              "deviceID": "00000000-0000-0000-0000-000000000045",
              "accessToken": "abc",
              "loose": "00000000-0000-0000-0000-000000000044",
              "shapeCode": "TEST0000000001234",
              "contact": "ana@example.com",
              "auth": "eyJTEST.eyJTEST.TESTSIG",
              "plate": "1234 BCD",
              "GPSLat": 1.5
            }
            """,
        ) as JsonObject

        val out = RawJsonRedactor.redact(json) as JsonObject

        assertEquals(JsonPrimitive("***1234"), out["vin"])
        assertEquals(JsonPrimitive("***5678"), out["VINNumber"])
        assertEquals(JsonPrimitive("id:0042"), out["vehicleId"])
        assertEquals(JsonPrimitive("id:0043"), out["msgId"])
        assertEquals(JsonPrimitive("id:0045"), out["deviceID"])
        assertEquals(redacted, out["accessToken"])
        assertEquals(JsonPrimitive("id:0044"), out["loose"])
        assertEquals(JsonPrimitive("***1234"), out["shapeCode"])
        assertEquals(JsonPrimitive("a***@***"), out["contact"])
        assertEquals(redacted, out["auth"])
        assertEquals(redacted, out["plate"])
        assertEquals(redacted, out["GPSLat"])
    }

    /** CA2 (S1.2, S1.4): ids del módem y de la línea, nombres, y un id que es un objeto. */
    @Test
    fun redactsModemIdsAndNames() {
        val values = listOf("TESTTMU00000001", "000000000000011") + listOf("000000000000022", "000000033") +
            listOf("TESTSERIAL0004", "Ana Prueba", "Prueba")
        val json = parse(
            """
            {
              "tmuNum": "${values[0]}",
              "imei": "${values[1]}",
              "iccid": "${values[2]}",
              "msisdn": "${values[3]}",
              "serialNo": "${values[4]}",
              "uuid": "00000000-0000-0000-0000-000000000046",
              "ownerName": "${values[5]}",
              "firstName": "${values[6]}",
              "vehicleId": { "inner": "TESTINNER" }
            }
            """,
        ) as JsonObject

        val out = RawJsonRedactor.redact(json) as JsonObject
        val text = RawJsonRedactor.toRedactedText(json)

        for (value in values + "TESTINNER" + "000000000046") assertFalse("valor en claro", text.contains(value))
        assertEquals(redacted, out["vehicleId"])
        assertEquals(redacted, out["ownerName"])
        assertEquals(redacted, out["firstName"])
        assertEquals(JsonPrimitive("id:0046"), out["uuid"])
        assertTrue((out["tmuNum"] as JsonPrimitive).isString)
    }

    /** CA2 (S1.3): las formas se buscan dentro de un texto y solo se sustituye el trozo. */
    @Test
    fun redactsShapesInsideText() {
        val json = parse(
            """
            {
              "note": "Coche TEST0000000001234 de ana@example.com con id 00000000-0000-0000-0000-000000000047.",
              "pair": "1.234567,-2.345678",
              "where": "en 1.234567; -2.345678 hoy"
            }
            """,
        ) as JsonObject

        val out = RawJsonRedactor.redact(json) as JsonObject

        assertEquals(JsonPrimitive("Coche ***1234 de a***@*** con id id:0047."), out["note"])
        assertEquals(redacted, out["pair"])
        assertEquals(JsonPrimitive("en ${RawJsonRedactor.REDACTED} hoy"), out["where"])
    }

    /** CA2: claves corrientes, números y una fecha compacta quedan intactos. */
    @Test
    fun keepsOrdinaryKeys() {
        val json = parse(
            """
            {
              "Total": 600, "Alert": 0, "Altered": 1, "Fluid": { "Warning": 0 }, "Valid": true, "Unit": 1,
              "Odometer": 12345.6, "Date": "20200101130000", "time": "20200101130000.000", "vehicleName": "Modelo",
              "Row1": { "Driver": { "Open": 0 } }, "list": [ 1, "texto", null ]
            }
            """,
        )

        assertEquals(json, RawJsonRedactor.redact(json))
    }

    /** CA3: un JSON de más de MAX_CHARS se recorta. */
    @Test
    fun truncatesLargeOutput() {
        val big = JsonArray(List(300) { JsonPrimitive("x".repeat(1_000)) })

        val text = RawJsonRedactor.toRedactedText(big)

        assertTrue(text.endsWith("… (recortado)"))
        assertTrue(text.length <= RawJsonRedactor.MAX_CHARS + 20)
        assertTrue(RawJsonRedactor.toRedactedText(JsonArray(listOf(JsonPrimitive(1)))).length < 100)
    }

    /** CA3: arrays anidados, null y primitivos sueltos no lanzan. */
    @Test
    fun neverThrows() {
        val samples: List<JsonElement> = listOf(
            JsonNull,
            JsonPrimitive(1),
            JsonPrimitive("texto"),
            JsonPrimitive(true),
            JsonArray(listOf(JsonArray(listOf(JsonNull, JsonArray(emptyList()))))),
            JsonObject(emptyMap()),
            parse("""{"vin":null,"vehicleId":null,"accessToken":null,"name":null,"Location":null,"vin2":[1]}"""),
            parse("""{"vin":12,"pin":{"a":1},"email":"sin-arroba","nickname":"a@b.c"}"""),
        )
        for (sample in samples) {
            RawJsonRedactor.redact(sample)
            assertTrue(RawJsonRedactor.toRedactedText(sample).isNotEmpty())
        }
        val odd = RawJsonRedactor.redact(samples[7]) as JsonObject
        assertEquals(redacted, odd["vin"])
        assertEquals(redacted, odd["pin"])
        assertEquals(redacted, odd["email"])
        assertEquals(JsonPrimitive("a***@***"), odd["nickname"])
    }

    /** CA3b (S2): 10 000 niveles → `<redactado>` a partir de MAX_DEPTH, sin StackOverflowError. */
    @Test
    fun boundsDepth() {
        var deep: JsonElement = JsonPrimitive("hoja")
        repeat(10_000) { i -> deep = if (i % 2 == 0) JsonObject(mapOf("n" to deep)) else JsonArray(listOf(deep)) }

        val out = RawJsonRedactor.redact(deep)

        var level = 1
        var current: JsonElement = out
        while (true) {
            current = when (val node = current) {
                is JsonObject -> node.getValue("n")
                is JsonArray -> node[0]
                is JsonPrimitive -> break
            }
            level++
        }
        assertEquals(RawJsonRedactor.MAX_DEPTH + 1, level)
        assertEquals(redacted, current)
        val text = RawJsonRedactor.toRedactedText(deep)
        assertTrue(text.contains(RawJsonRedactor.REDACTED))
        assertFalse(text.contains("hoja"))
    }

    private fun parse(text: String): JsonElement = Json.parseToJsonElement(text.trimIndent())

    private companion object {
        const val LAT = "41.987654"
        const val LON = "-3.123456"
        const val ALT = "654.321"
    }
}
