package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JsonPathsTest {

    // Valores de CA8. Los números sin comillas se construyen parseando, como llegan de la API.
    private fun lit(json: String): JsonElement = Json.parseToJsonElement(json)

    private val zero = lit("0")
    private val one = lit("1")
    private val two = lit("2")
    private val yes = lit("true")
    private val no = lit("false")
    private val quotedZero = JsonPrimitive("0")
    private val decimal = lit("22.0")
    private val quotedDecimal = JsonPrimitive("22.0")
    private val off = JsonPrimitive("OFF")
    private val nullValue: JsonElement = JsonNull
    private val anObject = lit("""{"a":1}""")
    private val anArray = lit("[1,2]")
    private val abc = JsonPrimitive("abc")
    private val huge = lit("1e999")
    private val thirtyDigits = lit("1".repeat(30))

    private val tree = lit("""{"A":{"B":{"C":5}},"L":[{"x":1},{"x":2}],"O":{"k":3}}""")

    // --- path ---

    @Test fun pathWalksObjects() = assertEquals(lit("5"), JsonPaths.path(tree, "A.B.C"))

    @Test fun pathIndexesArrays() = assertEquals(lit("2"), JsonPaths.path(tree, "L.1.x"))

    @Test fun pathIndexOnObjectIsNull() = assertNull(JsonPaths.path(tree, "O.0"))

    @Test fun pathOutOfBoundsIsNull() = assertNull(JsonPaths.path(tree, "L.5.x"))

    @Test fun pathNegativeIndexIsNull() = assertNull(JsonPaths.path(tree, "L.-1.x"))

    @Test fun pathMissingIsNull() = assertNull(JsonPaths.path(tree, "A.Z.C"))

    @Test fun pathThroughPrimitiveIsNull() = assertNull(JsonPaths.path(tree, "A.B.C.D"))

    @Test fun pathOnNullRootIsNull() = assertNull(JsonPaths.path(null, "A"))

    // --- bool ---

    @Test fun boolValues() {
        assertEquals(false, JsonPaths.bool(zero))
        assertEquals(true, JsonPaths.bool(one))
        assertEquals(true, JsonPaths.bool(two))
        assertEquals(true, JsonPaths.bool(yes))
        assertEquals(false, JsonPaths.bool(no))
        assertNull(JsonPaths.bool(quotedZero))
        assertEquals(true, JsonPaths.bool(decimal))
        assertNull(JsonPaths.bool(quotedDecimal))
        assertNull(JsonPaths.bool(off))
        assertNull(JsonPaths.bool(nullValue))
        assertNull(JsonPaths.bool(anObject))
        assertNull(JsonPaths.bool(anArray))
        assertNull(JsonPaths.bool(null))
        assertNull(JsonPaths.bool(abc))
        assertNull(JsonPaths.bool(huge))
    }

    // --- flag ---

    @Test fun flagValues() {
        assertEquals(false, JsonPaths.flag(zero))
        assertEquals(true, JsonPaths.flag(one))
        assertNull(JsonPaths.flag(two))
        assertEquals(true, JsonPaths.flag(yes))
        assertEquals(false, JsonPaths.flag(no))
        assertNull(JsonPaths.flag(quotedZero))
        assertNull(JsonPaths.flag(decimal))
        assertNull(JsonPaths.flag(quotedDecimal))
        assertNull(JsonPaths.flag(off))
        assertNull(JsonPaths.flag(nullValue))
        assertNull(JsonPaths.flag(anObject))
        assertNull(JsonPaths.flag(anArray))
        assertNull(JsonPaths.flag(null))
        assertNull(JsonPaths.flag(abc))
        assertNull(JsonPaths.flag(huge))
        assertNull(JsonPaths.flag(thirtyDigits))
    }

    // --- onOffState ---

    @Test fun onOffStateValues() {
        assertEquals(false, JsonPaths.onOffState(zero))
        assertEquals(true, JsonPaths.onOffState(one))
        assertEquals(false, JsonPaths.onOffState(two))
        assertNull(JsonPaths.onOffState(lit("3")))
        assertNull(JsonPaths.onOffState(yes))
        assertNull(JsonPaths.onOffState(no))
        assertNull(JsonPaths.onOffState(quotedZero))
        assertNull(JsonPaths.onOffState(decimal))
        assertNull(JsonPaths.onOffState(quotedDecimal))
        assertNull(JsonPaths.onOffState(off))
        assertNull(JsonPaths.onOffState(nullValue))
        assertNull(JsonPaths.onOffState(anObject))
        assertNull(JsonPaths.onOffState(anArray))
        assertNull(JsonPaths.onOffState(null))
        assertNull(JsonPaths.onOffState(abc))
        assertNull(JsonPaths.onOffState(huge))
        assertNull(JsonPaths.onOffState(thirtyDigits))
    }

    // --- int ---

    @Test fun intValues() {
        assertEquals(0, JsonPaths.int(zero))
        assertEquals(1, JsonPaths.int(one))
        assertEquals(2, JsonPaths.int(two))
        assertNull(JsonPaths.int(yes))
        assertNull(JsonPaths.int(no))
        assertNull(JsonPaths.int(quotedZero))
        assertEquals(22, JsonPaths.int(decimal))
        assertEquals(100, JsonPaths.int(lit("100.0")))
        assertNull(JsonPaths.int(lit("22.5")))
        assertNull(JsonPaths.int(quotedDecimal))
        assertNull(JsonPaths.int(off))
        assertNull(JsonPaths.int(nullValue))
        assertNull(JsonPaths.int(anObject))
        assertNull(JsonPaths.int(anArray))
        assertNull(JsonPaths.int(null))
        assertNull(JsonPaths.int(abc))
        assertNull(JsonPaths.int(huge))
        assertNull(JsonPaths.int(thirtyDigits))
        assertEquals(-3, JsonPaths.int(lit("-3")))
    }

    @Test fun truncatedIntValues() {
        assertEquals(75, JsonPaths.truncatedInt(lit("75.6")))
        assertEquals(90, JsonPaths.truncatedInt(lit("90")))
        assertNull(JsonPaths.truncatedInt(JsonPrimitive("75")))
        assertNull(JsonPaths.truncatedInt(abc))
        assertNull(JsonPaths.truncatedInt(huge))
        assertNull(JsonPaths.truncatedInt(thirtyDigits))
        assertNull(JsonPaths.truncatedInt(nullValue))
    }

    // --- double ---

    @Test fun doubleValues() {
        assertEquals(0.0, JsonPaths.double(zero))
        assertEquals(1.0, JsonPaths.double(one))
        assertEquals(2.0, JsonPaths.double(two))
        assertNull(JsonPaths.double(yes))
        assertNull(JsonPaths.double(no))
        assertEquals(0.0, JsonPaths.double(quotedZero))
        assertEquals(22.0, JsonPaths.double(decimal))
        assertEquals(22.0, JsonPaths.double(quotedDecimal))
        assertNull(JsonPaths.double(off))
        assertNull(JsonPaths.double(nullValue))
        assertNull(JsonPaths.double(anObject))
        assertNull(JsonPaths.double(anArray))
        assertNull(JsonPaths.double(null))
        assertNull(JsonPaths.double(abc))
        assertNull(JsonPaths.double(huge))
        assertNull(JsonPaths.double(JsonPrimitive("NaN")))
        // 30 dígitos es un número finito válido (1.1e29): double lo acepta; int no (arriba).
        assertEquals(1.1111111111111111e29, JsonPaths.double(thirtyDigits)!!, 1e15)
    }

    // --- string ---

    @Test fun stringValues() {
        assertEquals("0", JsonPaths.string(zero))
        assertEquals("1", JsonPaths.string(one))
        assertEquals("0", JsonPaths.string(quotedZero))
        assertEquals("22.0", JsonPaths.string(decimal))
        assertEquals("22.0", JsonPaths.string(quotedDecimal))
        assertEquals("OFF", JsonPaths.string(off))
        assertNull(JsonPaths.string(nullValue))
        assertNull(JsonPaths.string(anObject))
        assertNull(JsonPaths.string(anArray))
        assertNull(JsonPaths.string(null))
        assertEquals("abc", JsonPaths.string(abc))
    }

    @Test fun primitivesBuiltInCodeBehaveLikeParsedOnes() {
        assertEquals(true, JsonPaths.bool(JsonPrimitive(1)))
        assertEquals(false, JsonPaths.flag(JsonPrimitive(false)))
        assertEquals(7, JsonPaths.int(JsonPrimitive(7)))
        assertNull(JsonPaths.bool(JsonArray(listOf(JsonPrimitive(1)))))
        assertNull(JsonPaths.int(JsonObject(mapOf("x" to JsonPrimitive(1)))))
    }
}
