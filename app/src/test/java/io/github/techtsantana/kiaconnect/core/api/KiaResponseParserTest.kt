package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class KiaResponseParserTest {

    private fun <T> successOf(result: ApiResult<T>): T {
        assertTrue("se esperaba Success", result is ApiResult.Success)
        return (result as ApiResult.Success).value
    }

    private fun failureOf(result: ApiResult<*>): ApiError {
        assertTrue("se esperaba Failure", result is ApiResult.Failure)
        return (result as ApiResult.Failure).error
    }

    @Test
    fun parsesVehicleListAndSkipsEntriesWithoutId() {
        val vehicles = successOf(KiaResponseParser.parseVehicles(Fixtures.read("vehicles.json")))

        assertEquals(2, vehicles.size)
        val first = vehicles[0]
        assertEquals("00000000-0000-0000-0000-000000000001", first.vehicleId)
        assertEquals("Coche de prueba", first.nickname)
        assertEquals("TEST MODEL", first.vehicleName)
        assertEquals("TESTVIN0000001234", first.vin)
        assertEquals("HV", first.typeCode)
        assertEquals(EngineType.HEV, first.engineType)
        assertEquals(VehicleDetails("2020", "2020-01-01"), first.details)
        assertEquals(1, first.ccs2ProtocolSupport)
        assertEquals("00000000-0000-0000-0000-000000000002", vehicles[1].vehicleId)
    }

    @Test
    fun missingOptionalVehicleFieldsAreNull() {
        val second = successOf(KiaResponseParser.parseVehicles(Fixtures.read("vehicles.json")))[1]

        assertEquals("GN", second.typeCode)
        assertEquals(EngineType.ICE, second.engineType)
        assertNull(second.ccs2ProtocolSupport)
        assertEquals(VehicleDetails(null, "2020-01-01"), second.details)
    }

    /** CA13 de #36: la ficha solo lleva año y fecha; la fecha pierde la hora y lo que no casa queda en null. */
    @Test
    fun vehicleDetailsAreNormalized() {
        fun details(fields: String): VehicleDetails? {
            val body = """{"retCode":"S","resMsg":{"vehicles":[{"vehicleId":"00000000-0000-0000-0000-000000000001"$fields}]}}"""
            return successOf(KiaResponseParser.parseVehicles(body)).single().details
        }
        assertEquals(VehicleDetails("2021", "2022-02-28"), details(""","year":"2021","regDate":"2022-02-28 10:11:12.123" """))
        assertEquals(VehicleDetails("1999", "2022-02-28"), details(""","year":1999,"regDate":"2022-02-28T10:11:12Z" """))
        // Sin datos sigue habiendo ficha: null queda para la guardada antes de #36.
        assertEquals(VehicleDetails(null, null), details(""))
        assertEquals(VehicleDetails(null, null), details(""","year":null,"regDate":{"a":1}"""))

        val badYears = "1899 2100 20 20211 2021a \u0662\u0660\u0662\u0661".split(' ') + listOf("", " 2021", "2021\n")
        for (year in badYears) assertNull(VehicleDetails(year, null).normalized().modelYear)
        val badDates = "20220228 2022-02-30 2022-13-01 28/02/2022 2022-2-28 \u0662\u0660\u0662\u0662-02-28".split(' ') + listOf("", " 2022-02-28")
        for (date in badDates) assertNull(date, VehicleDetails(null, date).normalized().registeredOn)

        val clean = VehicleDetails("2021", "2022-02-28 10:11").normalized()
        assertEquals(clean, clean.normalized())
    }

    @Test
    fun engineTypeCodes() {
        assertEquals(EngineType.ICE, EngineType.fromTypeCode("GN"))
        assertEquals(EngineType.HEV, EngineType.fromTypeCode("HV"))
        assertEquals(EngineType.PHEV, EngineType.fromTypeCode("PHEV"))
        assertEquals(EngineType.PHEV, EngineType.fromTypeCode("PE"))
        assertEquals(EngineType.EV, EngineType.fromTypeCode("EV"))
        assertEquals(EngineType.UNKNOWN, EngineType.fromTypeCode("XX"))
        assertEquals(EngineType.UNKNOWN, EngineType.fromTypeCode(null))
    }

    @Test
    fun unknownJsonIsPreservedInRaw() {
        val status = successOf(KiaResponseParser.parseCarStatus(Fixtures.read("carstatus_latest_hev.json")))
        assertEquals(1, JsonPaths.int(JsonPaths.path(status.raw, "ZzUnknownBlock.Foo")))
        assertTrue(status.raw.containsKey("Location"))

        val vehicle = successOf(KiaResponseParser.parseVehicles(Fixtures.read("vehicles.json")))[0]
        assertTrue(vehicle.raw.containsKey("detailInfo"))
        assertEquals("TEST-TMU-0001", JsonPaths.string(vehicle.raw["tmuNum"]))
    }

    @Test
    fun envelopeErrorsAreTyped() {
        assertEquals(
            ApiError.server(ServerErrorKind.RATE_LIMIT, "F", "5091", null),
            failureOf(KiaResponseParser.parseCarStatus(Fixtures.read("error_rate_limit.json"))),
        )
        assertEquals(
            ApiError.server(ServerErrorKind.AUTH, null, null, null),
            failureOf(KiaResponseParser.parseVehicles(Fixtures.read("error_token_expired.json"))),
        )
        assertEquals(
            ApiError.server(ServerErrorKind.AUTH, null, null, null),
            failureOf(KiaResponseParser.parseVehicles("""{"error":"Key not authorized: token has expired"}""")),
        )
        assertEquals(
            ApiError.server(ServerErrorKind.UNKNOWN, null, null, null),
            failureOf(KiaResponseParser.parseVehicles("""{"error":"otra cosa"}""")),
        )
        assertEquals(
            ApiError.server(ServerErrorKind.AUTH, "S", null, 200),
            failureOf(
                KiaResponseParser.parseVehicles("""{"retCode":"S","retMsg":"Received unexpected statusCode"}""", 200),
            ),
        )
        assertEquals(
            ApiError.Malformed(MalformedReason.NOT_JSON, null),
            failureOf(KiaResponseParser.parseVehicles("no es json")),
        )
        assertEquals(
            ApiError.Malformed(MalformedReason.NOT_AN_OBJECT, null),
            failureOf(KiaResponseParser.parseVehicles("[]")),
        )
        assertEquals(
            ApiError.Malformed(MalformedReason.UNKNOWN_ENVELOPE, null),
            failureOf(KiaResponseParser.parseCarStatus("{}")),
        )
        val noPayload = """{"retCode":"S","resMsg":{}}"""
        assertEquals(
            ApiError.Malformed(MalformedReason.MISSING_PAYLOAD, null),
            failureOf(KiaResponseParser.parseVehicles(noPayload)),
        )
        assertEquals(
            ApiError.Malformed(MalformedReason.MISSING_PAYLOAD, null),
            failureOf(KiaResponseParser.parseCarStatus(noPayload)),
        )
        assertEquals(
            ApiError.Http(500),
            failureOf(KiaResponseParser.parseCarStatus(Fixtures.read("carstatus_latest_minimal.json"), 500)),
        )
        assertEquals(
            ApiError.server(ServerErrorKind.UNKNOWN, "F", "1234", null),
            failureOf(KiaResponseParser.parseVehicles("""{"retCode":"F","resCode":"1234","resMsg":"x"}""")),
        )
        // Un error de envoltorio gana al estado HTTP.
        assertEquals(
            ApiError.server(ServerErrorKind.RATE_LIMIT, "F", "5091", 429),
            failureOf(KiaResponseParser.parseVehicles(Fixtures.read("error_rate_limit.json"), 429)),
        )
        // Lista vacía: éxito.
        assertEquals(
            emptyList<Vehicle>(),
            successOf(KiaResponseParser.parseVehicles("""{"retCode":"S","resMsg":{"vehicles":[]}}""")),
        )
        // Con 2xx explícito el envoltorio correcto sigue siendo éxito.
        successOf(KiaResponseParser.parseCarStatus(Fixtures.read("carstatus_latest_minimal.json"), 200))
    }

    @Test
    fun weirdTypesNeverThrow() {
        val hev = Json.parseToJsonElement(Fixtures.read("carstatus_latest_hev.json"))
        val weirdLeaves: List<JsonElement> = listOf(
            JsonArray(listOf(JsonPrimitive(1))),
            JsonObject(mapOf("x" to JsonPrimitive(true))),
            JsonPrimitive("abc"),
            JsonNull,
            Json.parseToJsonElement("1e999"),
            Json.parseToJsonElement("1".repeat(30)),
            JsonPrimitive("NaN"),
            JsonPrimitive(-1),
        )
        val vehicle = JsonPaths.path(hev, "resMsg.state.Vehicle") as JsonObject
        for (leaf in weirdLeaves) {
            // Se sustituye cada valor primitivo de state.Vehicle, sin tocar el envoltorio.
            assertAcceptable(KiaResponseParser.parseCarStatus(wrapState(replaceLeaves(vehicle, leaf))))
        }
        // Objetos donde hay números y arrays donde hay objetos, bajo cada bloque de state.Vehicle.
        val objectsAsArrays = JsonObject(vehicle.mapValues { (_, block) -> objectsToArrays(block) })
        assertAcceptable(KiaResponseParser.parseCarStatus(wrapState(objectsAsArrays)))
        // Cada bloque de primer nivel sustituido por un número.
        val blocksAsNumbers = JsonObject(vehicle.mapValues { JsonPrimitive(1) })
        assertAcceptable(KiaResponseParser.parseCarStatus(wrapState(blocksAsNumbers)))

        // Lista de vehículos con tipos raros: entradas que no son objetos y vehicleId numérico.
        val weirdList = """{"retCode":"S","resMsg":{"vehicles":[1,"x",null,[],{"vehicleId":7},""" +
            """{"vehicleId":null},{"vehicleId":{"a":1}},{"vehicleId":"00000000-0000-0000-0000-000000000003",""" +
            """"type":[1],"nickname":{"a":1},"ccuCCS2ProtocolSupport":"1","year":2020}]}}"""
        val vehicles = successOf(KiaResponseParser.parseVehicles(weirdList))
        assertEquals(1, vehicles.size)
        assertEquals(EngineType.UNKNOWN, vehicles[0].engineType)
        assertNull(vehicles[0].nickname)
        assertNull(vehicles[0].ccs2ProtocolSupport)
        assertEquals(VehicleDetails("2020", null), vehicles[0].details)

        // resMsg o vehicles con otro tipo: MISSING_PAYLOAD.
        assertEquals(
            ApiError.Malformed(MalformedReason.MISSING_PAYLOAD, null),
            failureOf(KiaResponseParser.parseVehicles("""{"retCode":"S","resMsg":{"vehicles":{}}}""")),
        )
        assertEquals(
            ApiError.Malformed(MalformedReason.MISSING_PAYLOAD, null),
            failureOf(KiaResponseParser.parseCarStatus("""{"retCode":"S","resMsg":[1]}""")),
        )
        assertEquals(
            ApiError.Malformed(MalformedReason.MISSING_PAYLOAD, null),
            failureOf(KiaResponseParser.parseCarStatus("""{"retCode":"S","resMsg":{"state":{"Vehicle":[]}}}""")),
        )
    }

    private fun assertAcceptable(result: ApiResult<*>) {
        val ok = result is ApiResult.Success ||
            (result as ApiResult.Failure).error == ApiError.Malformed(MalformedReason.UNEXPECTED_SHAPE, null)
        assertTrue("resultado inesperado: ${result::class.simpleName}", ok)
    }

    private fun wrapState(vehicle: JsonElement): String =
        """{"retCode":"S","resCode":"0000","resMsg":{"state":{"Vehicle":$vehicle}}}"""

    /** Copia de [element] con cada valor primitivo cambiado por [leaf]. */
    private fun replaceLeaves(element: JsonElement, leaf: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(element.mapValues { (_, value) -> replaceLeaves(value, leaf) })
        is JsonArray -> JsonArray(element.map { replaceLeaves(it, leaf) })
        is JsonPrimitive -> leaf
    }

    /** Copia de [element] con cada objeto cambiado por un array de sus valores y cada primitivo por un objeto. */
    private fun objectsToArrays(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonArray(element.values.map { objectsToArrays(it) })
        is JsonArray -> JsonArray(element.map { objectsToArrays(it) })
        is JsonPrimitive -> JsonObject(mapOf("v" to element))
    }

    @Test
    fun modelToStringRedactsIdentifiersAndOmitsRaw() {
        val vehicle = Vehicle(
            vehicleId = "00000000-0000-0000-0000-000000000001",
            nickname = "Coche de prueba",
            vehicleName = "TEST MODEL",
            vin = "TESTVIN0000001234",
            typeCode = "HV",
            engineType = EngineType.HEV,
            details = VehicleDetails("2020", "2020-01-01"),
            ccs2ProtocolSupport = 1,
            raw = JsonObject(emptyMap()),
        )
        val text = vehicle.toString()
        assertTrue(text.contains("***1234"))
        assertTrue(text.contains("id:0001"))
        assertFalse(text.contains("TESTVIN000000"))
        assertFalse(text.contains("00000000-0000"))
        assertFalse(text.contains("2020"))
        assertEquals("VehicleDetails(<redactado>)", vehicle.details.toString())

        val status = successOf(KiaResponseParser.parseCarStatus(Fixtures.read("carstatus_latest_hev.json")))
        val statusText = status.toString()
        assertTrue(statusText.contains("raw=<omitido>"))
        assertFalse(statusText.contains("ZzUnknownBlock"))
        assertFalse(statusText.contains("Latitude"))

        // Lo mismo dentro del resultado.
        val listText = KiaResponseParser.parseVehicles(Fixtures.read("vehicles.json")).toString()
        assertFalse(listText.contains("TESTVIN000000"))
        assertFalse(listText.contains("detailInfo"))
    }

    @Test
    fun deviceRegistrationReturnsDeviceId() {
        val deviceId = successOf(KiaResponseParser.parseDeviceRegistration(Fixtures.read("notifications_register.json"), 200))

        assertEquals("00000000-0000-0000-0000-000000000010", deviceId)
    }

    @Test
    fun deviceRegistrationServerErrorIsFailure() {
        val error = failureOf(
            KiaResponseParser.parseDeviceRegistration("""{"retCode": "F", "resCode": "4002", "resMsg": "x"}""", 200),
        )

        assertTrue(error is ApiError.Server)
    }

    @Test
    fun deviceRegistrationRejectsBadDeviceId() {
        val error = failureOf(
            KiaResponseParser.parseDeviceRegistration("""{"retCode": "S", "resMsg": {"deviceId": "con espacio y más"}}"""),
        )

        assertEquals(ApiError.Malformed(MalformedReason.MISSING_PAYLOAD, null), error)
    }

    // --- #7: ubicación y sobre del despertar (CA18, CA20) -----------------------------------------------------

    @Test
    fun parkLocationShapes() {
        val flat = successOf(KiaResponseParser.parseParkLocation(Fixtures.read("location_park.json"), 200))
        assertNull(flat.latitude)
        assertNull(flat.longitude)
        // 13:00 en Europe/Berlin (invierno) = 12:00 UTC.
        assertEquals(Instant.parse("2020-01-01T12:00:00Z"), flat.time)

        val nested = successOf(KiaResponseParser.parseParkLocation(Fixtures.read("location_park_gpsdetail.json")))
        assertNull(nested.latitude)
        // 10:30 en Europe/Berlin (verano) = 08:30 UTC.
        assertEquals(Instant.parse("2020-07-15T08:30:00Z"), nested.time)
        // S10: raw es el objeto de ubicación (gpsDetail), no resMsg.
        assertEquals(setOf("coord", "head", "speed", "time"), nested.raw.keys)

        val inline = successOf(
            KiaResponseParser.parseParkLocation("""{"retCode":"S","resMsg":{"coord":{"lat":1.25,"lon":2.5},"time":"x"}}"""),
        )
        assertEquals(1.25, inline.latitude!!, 0.0)
        assertEquals(2.5, inline.longitude!!, 0.0)
        assertNull(inline.time)

        // gpsDetail vacío: se usa resMsg (como upstream).
        val emptyDetail = successOf(
            KiaResponseParser.parseParkLocation("""{"retCode":"S","resMsg":{"gpsDetail":{},"coord":{"lat":1.25,"lon":2.5}}}"""),
        )
        assertEquals(1.25, emptyDetail.latitude!!, 0.0)
        assertEquals(setOf("gpsDetail", "coord"), emptyDetail.raw.keys)
        // Solo una coordenada: las dos null.
        val half = successOf(KiaResponseParser.parseParkLocation("""{"retCode":"S","resMsg":{"coord":{"lat":1.25}}}"""))
        assertNull(half.latitude)
        assertNull(half.longitude)
        assertEquals(
            ApiError.server(ServerErrorKind.RATE_LIMIT, "F", "BK02", null),
            failureOf(KiaResponseParser.parseParkLocation(Fixtures.read("error_rate_limit_bk02.json"))),
        )
    }

    @Test
    fun parkLocationToStringRedacts() {
        val body = """{"retCode":"S","resMsg":{"coord":{"lat":1.25,"lon":2.5},"time":"20200101130000"}}"""
        val result = KiaResponseParser.parseParkLocation(body)

        for (text in listOf(successOf(result).toString(), result.toString())) {
            assertFalse(text.contains("1.25"))
            assertFalse(text.contains("2.5"))
            assertFalse(text.contains("coord"))
            assertTrue(text.contains("<redactado>"))
        }
    }

    /** #8: la hora de aparcamiento tampoco sale en el toString. */
    @Test
    fun parkLocationToStringHidesTime() {
        val time = Instant.parse("2020-01-01T12:00:00Z")
        val located = ParkLocation(1.25, 2.5, time, JsonObject(emptyMap()))
        val noTime = ParkLocation(null, null, null, JsonObject(emptyMap()))

        val text = located.toString()
        assertFalse(text.contains(time.toString()))
        assertFalse(text.contains("2020"))
        assertEquals("ParkLocation(position=<redactado>, time=<redactado>, raw=<omitido>)", text)
        assertEquals("ParkLocation(position=null, time=null, raw=<omitido>)", noTime.toString())
    }

    @Test
    fun ackEnvelope() {
        assertEquals(Unit, successOf(KiaResponseParser.parseAck(Fixtures.read("ccs2_wake_ack.json"), 200)))
        assertEquals(
            ApiError.server(ServerErrorKind.UNKNOWN, "F", "1234", null),
            failureOf(KiaResponseParser.parseAck("""{"retCode":"F","resCode":"1234","msgId":"x"}""")),
        )
        assertEquals(
            ApiError.server(ServerErrorKind.AUTH, "F", "7501", 401),
            failureOf(KiaResponseParser.parseAck("""{"retCode":"F","resCode":"7501"}""", 401)),
        )
        assertEquals(ApiError.Http(500), failureOf(KiaResponseParser.parseAck(Fixtures.read("ccs2_wake_ack.json"), 500)))
        assertEquals(ApiError.Malformed(MalformedReason.NOT_JSON, null), failureOf(KiaResponseParser.parseAck("no es json")))
        assertEquals(ApiError.Malformed(MalformedReason.UNKNOWN_ENVELOPE, null), failureOf(KiaResponseParser.parseAck("{}")))
    }
}