package io.github.techtsantana.kiaconnect.core.read

import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleDetails
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA16: la ficha del vehículo elegido se guarda sin VIN ni raw y se recupera igual. */
class SelectedVehicleCodecTest {

    private val full = Vehicle(
        vehicleId = VEHICLE_ID,
        nickname = "Coche de prueba",
        vehicleName = "Modelo de prueba",
        vin = VIN,
        typeCode = "HV",
        engineType = EngineType.HEV,
        details = VehicleDetails(modelYear = "2024", registeredOn = "2024-01-01"),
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
    }

    @Test
    fun encodedHasNoVin() {
        val encoded = SelectedVehicleCodec.encode(full)

        assertFalse(encoded.contains(VIN))
        assertFalse(encoded.contains("2024"))
        val keys = (Json.parseToJsonElement(encoded) as JsonObject).keys
        assertEquals(setOf("v", "vehicleId", "nickname", "vehicleName", "typeCode", "ccs2"), keys)
    }

    @Test
    fun decodedVehicleHasNoVinAndEmptyRaw() {
        val decoded = SelectedVehicleCodec.decode(SelectedVehicleCodec.encode(full))!!

        assertNull(decoded.vin)
        assertNull(decoded.details)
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
        for (version in listOf("2", "0", "\"1\"", "1.5", "null")) {
            assertNull(version, SelectedVehicleCodec.decode("""{"v":$version,"vehicleId":"$VEHICLE_ID"}"""))
        }
    }

    @Test
    fun rejectsUnknownKey() {
        assertNull(SelectedVehicleCodec.decode("""{"v":1,"vehicleId":"$VEHICLE_ID","vin":"$VIN"}"""))
        assertNull(SelectedVehicleCodec.decode("""{"v":1,"vehicleId":"$VEHICLE_ID","raw":{}}"""))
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
        for (vehicle in listOf(full, odd, full.copy(nickname = null, vehicleName = null, typeCode = null, ccs2ProtocolSupport = null))) {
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
