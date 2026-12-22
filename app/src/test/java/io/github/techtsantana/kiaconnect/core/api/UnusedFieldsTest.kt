package io.github.techtsantana.kiaconnect.core.api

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

/** CA8, CA9 y CA10 de #36, con estados inventados. */
class UnusedFieldsTest {

    @Test
    fun listsOnlyUnusedPaths() {
        val fields = of(
            """{"Drivetrain":{"Odometer":1,"FuelSystem":{"FuelLevel":2,"Pressure":3}},""" +
                """"Cabin":{"FineDust":{"Level":4},"ArmRest":null,"Seat":{"Row3":[{"Left":5,"Right":null},{"Left":6,"Vent":7}]}},""" +
                """"Body":{"Trailer":{},"Lights":[]},""" +
                """"Green":{"Plug":{"State":8}},"Location":{"GeoCoord":{"Latitude":0.0},"TimeStamp":{"Year":2020}}}""",
        )
        assertEquals(
            mapOf(
                FieldGroup.UNKNOWN to listOf("Body.Lights", "Body.Trailer") + listOf("Cabin.FineDust.Level", "Cabin.Seat.Row3[].Left") +
                    listOf("Cabin.Seat.Row3[].Vent", "Drivetrain.FuelSystem.Pressure"),
                FieldGroup.ELECTRIC to listOf("Green.Plug.State"),
                FieldGroup.LOCATION to listOf("Location.GeoCoord.Latitude"),
            ),
            fields.names,
        )
        assertEquals(0, fields.hidden)
        assertFalse(fields.truncated)

        // Todas las rutas que usa la app, y nada más: no sobra ninguna.
        val used = StatusPath.entries.fold(JsonObject(emptyMap())) { tree, entry -> with(tree, entry.path.split('.')) }
        assertEquals(UnusedFields(emptyMap(), 0, false), UnusedFields.of(used))

        // Y en el mapper: la fixture trae un campo de la batería de tracción, la posición, `Offset` y una clave desconocida.
        val hev = (KiaResponseParser.parseCarStatus(Fixtures.read("carstatus_latest_hev.json")) as ApiResult.Success).value.unusedFields
        assertEquals(listOf("Offset"), hev.names[FieldGroup.UNKNOWN])
        assertEquals(listOf("Green.BatteryManagement.BatteryRemain.Ratio"), hev.names[FieldGroup.ELECTRIC])
        assertEquals(3, hev.names[FieldGroup.LOCATION]?.size)
        assertEquals(1, hev.hidden)
    }

    @Test
    fun keysThatMayCarryDataAreHidden() {
        val keys = "TESTVIN0000001234 1234BCD test@test.invalid 00000000-0000-0000-0000-000000000001 Dec22 TestUser 612345".split(' ')
        val inner = """{"Fuel":{"Level":1}}"""
        val fields = of(
            """{"Cabin":{"Seat":{"Temp":1},${keys.joinToString(",") { "\"$it\":$inner" }}},"Fuel\n":1,"Tel34":null}""",
        )
        assertEquals(mapOf(FieldGroup.UNKNOWN to listOf("Cabin.Seat.Temp")), fields.names)
        assertEquals(keys.size + 1, fields.hidden)
        assertFalse(fields.truncated)

        // La misma clave oculta en varios elementos de un array es un solo campo.
        assertEquals(1, of("""{"Cabin":[{"Dec22":1},{"Dec22":2},{"Dec22":3}]}""").hidden)
    }

    @Test
    fun neverExposesValues() {
        val marks = "MarcaUno MarcaDos MarcaTres 987654".split(' ')
        val status = Ccs2StatusMapper.map(
            Json.parseToJsonElement(
                """{"Cabin":{"FineDust":"${marks[0]}","Seat":["${marks[1]}"],"${marks[2]}":1},"Green":{"Range":${marks[3]}}}""",
            ) as JsonObject,
        )
        val fields = status.unusedFields
        assertEquals(listOf("Cabin.FineDust", "Cabin.Seat[]"), fields.names[FieldGroup.UNKNOWN])
        assertEquals("UnusedFields(names=3, hidden=1, truncated=false)", fields.toString())
        val published = fields.names.toString() + fields + status
        for (mark in marks) assertFalse("un valor o una clave oculta sale", published.contains(mark))
        assertFalse(status.toString().contains("FineDust"))
    }

    @Test
    fun respectsLimits() {
        // 100 niveles de objetos y de arrays: ni desborda la pila ni enseña lo que queda demasiado hondo.
        val objects = nested(100) { JsonObject(mapOf("Fuel" to it)) }
        val arrays = JsonObject(mapOf("Cabin" to nested(100) { JsonArray(listOf(it)) }))
        for (deep in listOf(objects as JsonObject, arrays)) {
            assertEquals(UnusedFields(emptyMap(), 1, false), UnusedFields.of(deep))
        }
        // El nivel 12 entra y el 13 no; un array cuenta como un nivel.
        val twelve = nested(12) { JsonObject(mapOf("Fuel" to it)) } as JsonObject
        assertEquals(1, UnusedFields.of(twelve).names[FieldGroup.UNKNOWN]?.size)
        val elevenArrays = JsonObject(mapOf("Cabin" to nested(11) { JsonArray(listOf(it)) }))
        assertEquals(1, UnusedFields.of(elevenArrays).names[FieldGroup.UNKNOWN]?.size)
        assertEquals(1, UnusedFields.of(JsonObject(mapOf("Cabin" to elevenArrays))).hidden)

        // 1000 nombres válidos distintos, y 1000 ocultos: se detiene en 400.
        val words = "Air Alarm Alert Arm Auto Axle Battery Blower Body Brake".split(' ')
        val many = words.flatMap { a -> words.flatMap { b -> words.map { c -> "$a$b$c" } } }.toSet()
        assertEquals(1000, many.size)
        val named = UnusedFields.of(JsonObject(many.associateWith { JsonPrimitive(1) }))
        assertEquals(400, named.names.values.sumOf { it.size })
        assertTrue(named.truncated)
        assertEquals(named.names[FieldGroup.UNKNOWN]?.sorted(), named.names[FieldGroup.UNKNOWN])
        val hidden = UnusedFields.of(JsonObject((1000..1999).associate { "Test$it" to JsonPrimitive(1) }))
        assertEquals(UnusedFields(emptyMap(), 400, true), hidden)
    }

    /** N2: las hojas conocidas, nulas o repetidas no suman; el recorrido llega al final y no se da por cortado. */
    @Test
    fun respectsLimitsWithManyUncountedLeaves() {
        val item = JsonObject(mapOf("Level" to JsonPrimitive(1), "State" to JsonNull))
        val tree = JsonObject(
            mapOf(
                "Cabin" to JsonObject(mapOf("Seat" to JsonArray(List(50_000) { item }), "Vent" to JsonArray(List(50_000) { JsonNull }))),
                "Drivetrain" to JsonObject(mapOf("Odometer" to JsonPrimitive(1))),
                "Winter" to JsonPrimitive(1),
            ),
        )
        val expected = mapOf(FieldGroup.UNKNOWN to listOf("Cabin.Seat[].Level", "Winter"))
        assertEquals(UnusedFields(expected, 0, false), UnusedFields.of(tree))
    }

    private fun of(json: String): UnusedFields = UnusedFields.of(Json.parseToJsonElement(json) as JsonObject)

    /** Un 1 dentro de [levels] envoltorios. */
    private fun nested(levels: Int, wrap: (JsonElement) -> JsonElement): JsonElement =
        (1..levels).fold(JsonPrimitive(1) as JsonElement) { inner, _ -> wrap(inner) }

    /** [tree] con un 1 en la ruta [segments]. */
    private fun with(tree: JsonObject, segments: List<String>): JsonObject {
        val head = segments.first()
        val value = if (segments.size == 1) {
            JsonPrimitive(1)
        } else {
            with(tree[head] as? JsonObject ?: JsonObject(emptyMap()), segments.drop(1))
        }
        return JsonObject(tree + (head to value))
    }
}
