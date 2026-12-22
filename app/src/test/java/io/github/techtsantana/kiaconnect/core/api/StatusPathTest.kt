package io.github.techtsantana.kiaconnect.core.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CA1 y CA2 de #36: el mapper solo lee rutas de [StatusPath] y las usa todas. Lee la fuente con la propiedad de sistema
 * `kia.mainDir`. Los mensajes dan patrones y nombres del enum, nunca valores.
 */
class StatusPathTest {

    @Test
    fun mapperOnlyReadsListedPaths() {
        assertEquals(emptyList<String>(), violations(mapperSource()))

        // Que la regla detecta: el mismo mapper con cada atajo metido a mano.
        val good = mapperSource()
        val shortcuts = mapOf(
            "literal" to "val x = \"Drivetrain.Odometer\"",
            "índice" to "val x = state[key]",
            "get" to "val x = state.get(key)",
            "getValue" to "val x = state.getValue(key)",
            "JsonPaths.path" to "val x = JsonPaths.path(state, key)",
            "valueOf" to "val x = StatusPath.valueOf(key)",
        )
        for ((name, line) in shortcuts) {
            assertTrue("El comprobador no ve: $name", violations("$good\n$line\n").isNotEmpty())
        }
        // Un comentario con una ruta no cuenta.
        assertEquals(emptyList<String>(), violations("$good\n// \"Drivetrain.Odometer\"\n"))
    }

    @Test
    fun everyPathIsUsedOnce() {
        val source = code(mapperSource())
        // La tabla de campos opcionales no cuenta como lectura.
        val start = source.indexOf("val FIELD_PATHS")
        assertTrue("$MAPPER sin FIELD_PATHS", start >= 0)
        val reads = source.removeRange(start, source.indexOf("\n    )\n", start))
        val unused = StatusPath.entries.filterNot { Regex("""\bStatusPath\.${it.name}\b""").containsMatchIn(reads) }
        assertEquals("Rutas que el mapper no lee", emptyList<StatusPath>(), unused)

        val paths = StatusPath.entries.map { it.path }
        assertEquals("Rutas repetidas", emptyList<String>(), paths.groupBy { it }.filter { it.value.size > 1 }.keys.toList())
        val prefixes = paths.filter { path -> paths.any { it.startsWith("$path.") } }
        assertEquals("Rutas que son prefijo de otra", emptyList<String>(), prefixes)
        assertTrue("Rutas mal formadas", paths.all { Regex("""[A-Za-z0-9]+(\.[A-Za-z0-9]+)*""").matches(it) })
    }

    /** Atajos para leer una ruta que no esté en la lista. */
    private fun violations(source: String): List<String> {
        val text = code(source)
        val hits = mutableListOf<String>()
        val calls = text.split("JsonPaths.path(").size - 1
        if (calls != 1) hits += "JsonPaths.path(: $calls"
        val literals = Regex(""""(?:[^"\\]|\\.)*"""").findAll(text).count { it.value != "\"$ZONE\"" }
        if (literals > 0) hits += "textos literales: $literals"
        val shortcuts = listOf(Regex("""\w\["""), Regex("""\.get\(""")) + listOf(Regex("""\.getValue\("""), Regex("""\bvalueOf\("""))
        for (shortcut in shortcuts) if (shortcut.containsMatchIn(text)) hits += shortcut.pattern
        return hits
    }

    /** El código sin los comentarios de bloque ni los de línea entera. */
    private fun code(text: String): String =
        text.replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("""(?m)^\s*//.*$"""), "")

    private fun mapperSource(): String {
        val main = System.getProperty("kia.mainDir")
            ?: throw AssertionError("Falta la propiedad de sistema kia.mainDir (la fija app/build.gradle.kts)")
        val file = File(main, MAPPER)
        if (!file.isFile) throw AssertionError("No existe $MAPPER")
        return file.readText(Charsets.UTF_8).replace("\r\n", "\n")
    }

    private companion object {
        const val MAPPER = "java/io/github/techtsantana/kiaconnect/core/api/Ccs2StatusMapper.kt"
        const val ZONE = "Europe/Berlin"
    }
}
