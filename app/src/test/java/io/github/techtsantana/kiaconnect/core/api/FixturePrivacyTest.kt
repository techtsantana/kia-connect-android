package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Vigila que las fixtures no lleven datos personales ni identificadores con forma real (§C.4 del
 * plan de la v1). Los mensajes de fallo dicen fichero (relativo a `fixtures/`), detector y
 * posición, nunca el valor encontrado: los informes de CI son públicos.
 */
class FixturePrivacyTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun fixturesDirIsNotEmpty() {
        val dir = Fixtures.dir()
        val count = dir.walkTopDown().count { it.isFile }
        assertTrue("hay $count ficheros en fixtures/; se esperaban al menos $MIN_FIXTURES", count >= MIN_FIXTURES)
    }

    @Test
    fun fixturesContainNoPersonalData() {
        val dir = Fixtures.dir()
        assertTrue("hay menos de $MIN_FIXTURES ficheros en fixtures/", dir.walkTopDown().count { it.isFile } >= MIN_FIXTURES)
        val findings = scanDirectory(dir)
        assertTrue("posibles datos personales en fixtures/:\n" + findings.joinToString("\n"), findings.isEmpty())
    }

    @Test
    fun detectorsCatchSamples() {
        for (wmi in KIA_WMIS) {
            assertTrue("WMI $wmi", WMI in detectorsIn(wmi + "B".repeat(14)))
        }
        assertTrue(VIN in detectorsIn("X" + "B".repeat(16)))
        assertTrue(PLATE in detectorsIn("1234" + "BCD"))
        assertTrue(PLATE in detectorsIn("matrícula 1234-" + "BCD"))
        assertTrue(EMAIL in detectorsIn("a" + "@" + "b.es"))
        assertTrue(JWT in detectorsIn("ey" + "J"))

        val realLooking = listOf("f".repeat(8), "f".repeat(4), "f".repeat(4), "f".repeat(4), "f".repeat(12)).joinToString("-")
        assertTrue(UUID in detectorsIn(realLooking))
        assertTrue("UUID precedido de guion", UUID in detectorsIn("x-" + realLooking))
        // Forma de UUID pero no la ficticia completa (…0000000000NN).
        assertTrue(UUID in detectorsIn("00000000-0000-0000-0000-1" + "00000000001"))

        for (sample in listOf("""{"Latitude": 1.5}""", """{"lon": "x"}""", """{"LNG": 2}""", """{"coord": {"lat": 0.1}}""")) {
            assertEquals(sample, 1, scanTree(Json.parseToJsonElement(sample), "$").size)
        }
        assertEquals(1, scanTree(Json.parseToJsonElement("""{"longitude": [0]}"""), "$").size)
        assertEquals(0, scanTree(Json.parseToJsonElement("""{"Latitude": 0.0, "lon": 0, "Altitude": 7}"""), "$").size)
    }

    @Test
    fun whitelistedVinIsAllowed() {
        assertEquals(emptyList<String>(), detectorsIn("TESTVIN0000001234"))
        assertEquals(emptyList<String>(), detectorsIn("TESTVIN0000005678"))
        assertEquals(emptyList<String>(), detectorsIn("00000000-0000-0000-0000-000000000001"))
    }

    @Test
    fun walksSubdirectoriesAndAnyExtension() {
        val nested = File(tmp.newFolder("sub", "deeper"), "muestra.txt")
        nested.writeText("captura " + "ey" + "J" + "\n", Charsets.UTF_8)

        val findings = scanDirectory(tmp.root)

        assertEquals(1, findings.size)
        assertEquals("sub/deeper/muestra.txt", findings[0].file)
        assertEquals(JWT, findings[0].detector)
        assertTrue(!findings[0].toString().contains(tmp.root.absolutePath))
    }

    @Test
    fun unparsableJsonFails() {
        File(tmp.root, "roto.json").writeText("{\"a\": ", Charsets.UTF_8)

        val findings = scanDirectory(tmp.root)

        assertEquals(listOf(Finding("roto.json", UNPARSABLE_JSON, "-")), findings)
    }

    @Test
    fun findingDoesNotCarryTheValue() {
        File(tmp.root, "x.json").writeText("""{"lat": 41.5, "mail": "a@b.es"}""", Charsets.UTF_8)

        val report = scanDirectory(tmp.root).joinToString("\n")

        assertTrue(report.contains("x.json"))
        assertTrue(!report.contains("41.5"))
        assertTrue(!report.contains("a@b.es"))
    }
}

// --- Detectores (internos al test) -----------------------------------------------------------------

internal const val MIN_FIXTURES = 7

internal const val VIN = "VIN"
internal const val WMI = "WMI de Kia"
internal const val PLATE = "matrícula"
internal const val EMAIL = "email"
internal const val JWT = "JWT"
internal const val UUID = "UUID no ficticio"
internal const val COORDINATES = "coordenadas"
internal const val UNPARSABLE_JSON = "JSON ilegible"

internal val KIA_WMIS = listOf("KNA", "KNC", "KND", "KNE", "U5Y", "U6Y", "3KP", "5XX", "5XY", "MZB")

internal val VIN_WHITELIST = setOf("TESTVIN0000001234", "TESTVIN0000005678")

private val VIN_REGEX = Regex("(?<![A-Za-z0-9])[A-HJ-NPR-Z0-9]{17}(?![A-Za-z0-9])")
private val WMI_REGEX = Regex("(" + KIA_WMIS.joinToString("|") + ")[A-HJ-NPR-Z0-9]{14}")
private val PLATE_REGEX = Regex("(?<![0-9])[0-9]{4}[ -]?[BCDFGHJKLMNPRSTVWXYZ]{3}(?![A-Z])")
private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
private val JWT_REGEX = Regex("eyJ")

// Cota izquierda sin guion (hallazgo S9 de la pasada 🛡plan r2): un UUID precedido de "-" también se detecta.
private val UUID_REGEX = Regex(
    "(?<![0-9a-fA-F])[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}(?![0-9a-fA-F])",
)
private val FICTITIOUS_UUID = Regex("00000000-0000-0000-0000-0000000000[0-9]{2}")

private val COORDINATE_KEYS = setOf("lat", "lon", "lng", "latitude", "longitude")

/** Un hallazgo: fichero relativo a la raíz escaneada, detector y posición. Nunca el valor. */
internal data class Finding(val file: String, val detector: String, val position: String) {
    override fun toString(): String = "$file: $detector en $position"
}

/** Detectores de texto que casan en [text], con su desplazamiento. */
internal fun scanText(text: String): List<Pair<String, Int>> {
    val hits = mutableListOf<Pair<String, Int>>()
    VIN_REGEX.findAll(text).filter { it.value !in VIN_WHITELIST }.forEach { hits += VIN to it.range.first }
    WMI_REGEX.findAll(text).forEach { hits += WMI to it.range.first }
    PLATE_REGEX.findAll(text).forEach { hits += PLATE to it.range.first }
    EMAIL_REGEX.findAll(text).forEach { hits += EMAIL to it.range.first }
    JWT_REGEX.findAll(text).forEach { hits += JWT to it.range.first }
    UUID_REGEX.findAll(text).filterNot { FICTITIOUS_UUID.matches(it.value) }.forEach { hits += UUID to it.range.first }
    return hits
}

internal fun detectorsIn(text: String): List<String> = scanText(text).map { it.first }.distinct()

/**
 * Coordenadas en el árbol: cualquier valor bajo una clave lat/lon/lng/latitude/longitude (sin
 * distinguir mayúsculas) que no sea el número 0. Devuelve la ruta JSON de cada hallazgo.
 */
internal fun scanTree(element: JsonElement, path: String): List<String> = when (element) {
    is JsonObject -> element.entries.flatMap { (key, value) ->
        val childPath = "$path.$key"
        val own = if (key.lowercase() in COORDINATE_KEYS && !isZero(value)) listOf(childPath) else emptyList()
        own + scanTree(value, childPath)
    }
    is JsonArray -> element.flatMapIndexed { index, value -> scanTree(value, "$path[$index]") }
    is JsonPrimitive -> emptyList()
}

private fun isZero(value: JsonElement): Boolean {
    val primitive = value as? JsonPrimitive ?: return false
    if (primitive is JsonNull || primitive.isString) return false
    return primitive.contentOrNull?.toDoubleOrNull() == 0.0
}

/** Recorre [root] de forma recursiva, con cualquier extensión. */
internal fun scanDirectory(root: File): List<Finding> {
    val findings = mutableListOf<Finding>()
    root.walkTopDown().filter { it.isFile }.sortedBy { it.path }.forEach { file ->
        val relative = file.relativeTo(root).invariantSeparatorsPath
        val text = file.readText(Charsets.UTF_8)
        scanText(text).forEach { (detector, offset) -> findings += Finding(relative, detector, lineAndColumn(text, offset)) }
        if (file.extension.lowercase() == "json") {
            val tree = try {
                Json.parseToJsonElement(text)
            } catch (e: Exception) {
                // La excepción puede llevar un trozo del fichero: no se guarda.
                null
            }
            if (tree == null) {
                findings += Finding(relative, UNPARSABLE_JSON, "-")
            } else {
                scanTree(tree, "$").forEach { findings += Finding(relative, COORDINATES, it) }
            }
        }
    }
    return findings
}

private fun lineAndColumn(text: String, offset: Int): String {
    val before = text.substring(0, offset)
    val line = before.count { it == '\n' } + 1
    val column = offset - before.lastIndexOf('\n')
    return "línea $line, columna $column"
}
