package io.github.techtsantana.kiaconnect.core.read

import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleDetails
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA16 de #8 y CA14 de #36: la ficha del vehículo elegido se guarda sin VIN ni raw y se recupera igual. */
class SelectedVehicleCodecTest {

    private val full = Vehicle(
        vehicleId = VEHICLE_ID,
        nickname = "Coche de prueba",
        vehicleName = "Modelo de prueba",
        vin = VIN,
        typeCode = "HV",
        engineType = EngineType.HEV,
        details = VehicleDetails(modelYear = "2024", registeredOn = "2023-12-31 10:11:12.123"),
        ccs2ProtocolSupport = 1,
        raw = JsonObject(mapOf("vin" to JsonPrimitive(VIN), "vehicleId" to JsonPrimitive(VEHICLE_ID))),
    )

    @Test
    fun roundTrip() {
        val decoded = SelectedVehicleCodec.decode(SelectedVehicleCodec.encode(full))

        assertNotNull(decoded)
        decoded!!
        assertEquals(VEHICLE_ID, decoded.vehicleId)
        assertEquals("Coche de prueba", decoded.nickname)
        assertEquals("Modelo de prueba", decoded.vehicleName)
        assertEquals("HV", decoded.typeCode)
        assertEquals(EngineType.HEV, decoded.engineType)
        assertEquals(1, decoded.ccs2ProtocolSupport)
        assertEquals(VehicleDetails("2024", "2023-12-31"), decoded.details)
    }

    @Test
    fun encodedHasNoVin() {
        val encoded = SelectedVehicleCodec.encode(full)

        assertFalse(encoded.contains(VIN))
        assertFalse("lleva la hora", encoded.contains("10:11"))
        val root = Json.parseToJsonElement(encoded) as JsonObject
        assertEquals(setOf("v", "vehicleId", "nickname", "vehicleName", "typeCode", "ccs2") + "details", root.keys)
        assertEquals(JsonPrimitive(2), root["v"])
        val details = root["details"] as JsonObject
        assertEquals(mapOf("year" to JsonPrimitive("2024"), "regDate" to JsonPrimitive("2023-12-31")), details.toMap())

        val without = Json.parseToJsonElement(SelectedVehicleCodec.encode(full.copy(details = null))) as JsonObject
        assertEquals(root.keys, without.keys)
        assertEquals(JsonNull, without["details"])
    }

    @Test
    fun decodedVehicleHasNoVinAndEmptyRaw() {
        val decoded = SelectedVehicleCodec.decode(SelectedVehicleCodec.encode(full))!!

        assertNull(decoded.vin)
        assertTrue(decoded.raw.isEmpty())
    }

    @Test
    fun rejectsBadId() {
        for (id in listOf("", "con espacio", "a/b", "x".repeat(65))) {
            assertNull(id, SelectedVehicleCodec.decode("""{"v":1,"vehicleId":"$id"}"""))
        }
        assertNull(SelectedVehicleCodec.decode("""{"v":1,"vehicleId":1}"""))
        assertNull(SelectedVehicleCodec.decode("""{"v":1}"""))
        assertNotNull(SelectedVehicleCodec.decode("""{"v":1,"vehicleId":"$VEHICLE_ID"}"""))
    }

    @Test
    fun rejectsUnknownVersion() {
        for (version in listOf("3", "0", "\"1\"", "1.5", "null")) {
            assertNull(version, SelectedVehicleCodec.decode("""{"v":$version,"vehicleId":"$VEHICLE_ID"}"""))
        }
    }

    @Test
    fun rejectsUnknownKey() {
        assertNull(SelectedVehicleCodec.decode("""{"v":1,"vehicleId":"$VEHICLE_ID","vin":"$VIN"}"""))
        assertNull(SelectedVehicleCodec.decode("""{"v":1,"vehicleId":"$VEHICLE_ID","raw":{}}"""))
        // v2 (#36): cerrado también dentro de `details`; y en una v1, `details` es una clave desconocida.
        val good = """"details":{"year":"2024","regDate":"2023-12-31"}"""
        assertNotNull(SelectedVehicleCodec.decode("""{"v":2,"vehicleId":"$VEHICLE_ID",$good}"""))
        assertNull(SelectedVehicleCodec.decode("""{"v":2,"vehicleId":"$VEHICLE_ID",$good,"vin":"$VIN"}"""))
        assertNull(SelectedVehicleCodec.decode("""{"v":2,"vehicleId":"$VEHICLE_ID","details":{"year":"2024","vin":"$VIN"}}"""))
        assertNull(SelectedVehicleCodec.decode("""{"v":1,"vehicleId":"$VEHICLE_ID",$good}"""))
        assertNull(SelectedVehicleCodec.decode("""{"v":1,"vehicleId":"$VEHICLE_ID","details":null}"""))
    }

    @Test
    fun rejectsBadOptionalFields() {
        val base = """"v":1,"vehicleId":"$VEHICLE_ID""""
        for (extra in listOf(
            """"nickname":""""",
            """"nickname":5""",
            """"vehicleName":"${"n".repeat(101)}"""",
            """"typeCode":"hv"""",
            """"ccs2":100""",
            """"ccs2":-1""",
            """"ccs2":"1"""",
        )) {
            assertNull(extra, SelectedVehicleCodec.decode("{$base,$extra}"))
        }
    }

    /** Un valor de `details` que no sea igual a su versión saneada invalida la ficha. */
    @Test
    fun rejectsBadDetails() {
        for (details in listOf(
            "1",
            "[]",
            """{"year":2024}""",
            """{"year":"24"}""",
            """{"regDate":"2023-12-31 10:11"}""",
            """{"regDate":"2023-02-30"}""",
            """{"regDate":""}""",
        )) {
            assertNull(details, SelectedVehicleCodec.decode("""{"v":2,"vehicleId":"$VEHICLE_ID","details":$details}"""))
        }
    }

    /** CA14 de #36: una ficha guardada por la 0.1.0 sigue valiendo, sin ficha del coche. */
    @Test
    fun readsV1WithoutDetails() {
        val v1 = """{"v":1,"vehicleId":"$VEHICLE_ID","nickname":"Coche de prueba","vehicleName":"Modelo de prueba",""" +
            """"typeCode":"HV","ccs2":1}"""

        val decoded = SelectedVehicleCodec.decode(v1)

        assertEquals(SelectedVehicleCodec.minimal(full.copy(details = null)), decoded)
        assertNull(decoded!!.details)
        // La ruta de Home se compara con la mínima: leerla no cambia el dueño de la visita.
        assertEquals(decoded, SelectedVehicleCodec.minimal(decoded))
    }

    /** CA14 de #36: con todo al máximo y comillas, que ocupan el doble, sigue cabiendo en el tope de lectura. */
    @Test
    fun worstCaseFits() {
        val worst = full.copy(
            vehicleId = "x".repeat(64),
            nickname = "\"".repeat(150),
            vehicleName = "\\".repeat(150),
            typeCode = "ABCDEFGH",
            ccs2ProtocolSupport = 99,
        )
        val encoded = SelectedVehicleCodec.encode(worst)

        assertTrue("largo ${encoded.length}", encoded.length <= 1024)
        assertEquals(SelectedVehicleCodec.minimal(worst), SelectedVehicleCodec.decode(encoded))
    }

    @Test
    fun rejectsTooLong() {
        val padded = """{"v":1,"vehicleId":"$VEHICLE_ID"}""" + " ".repeat(1024)

        assertNull(SelectedVehicleCodec.decode(padded))
    }

    @Test
    fun rejectsNotJson() {
        for (text in listOf("", "no es json", "[]", "\"texto\"", "{")) {
            assertNull(text, SelectedVehicleCodec.decode(text))
        }
    }

    @Test
    fun trimsLongNames() {
        val long = full.copy(nickname = "n".repeat(150), vehicleName = "m".repeat(101))

        val decoded = SelectedVehicleCodec.decode(SelectedVehicleCodec.encode(long))!!

        assertEquals("n".repeat(100), decoded.nickname)
        assertEquals("m".repeat(100), decoded.vehicleName)
    }

    @Test
    fun minimalEqualsRoundTrip() {
        val odd = full.copy(nickname = "", vehicleName = "a\u0000b", typeCode = "raro", ccs2ProtocolSupport = 500)
        val variants = listOf(full.copy(details = null), full.copy(details = VehicleDetails(null, null))) +
            full.copy(details = VehicleDetails("raro", "2023-02-30"))
        for (vehicle in variants + listOf(full, odd, full.copy(nickname = null, vehicleName = null, typeCode = null, ccs2ProtocolSupport = null))) {
            val minimal = SelectedVehicleCodec.minimal(vehicle)

            assertEquals(SelectedVehicleCodec.decode(SelectedVehicleCodec.encode(vehicle)), minimal)
            assertNull(minimal.vin)
            assertTrue(minimal.raw.isEmpty())
        }
    }

    private companion object {
        const val VEHICLE_ID = "00000000-0000-0000-0000-000000000001"
        const val VIN = "TESTVIN0000001234"
    }
}
