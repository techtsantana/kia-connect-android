package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CA30 de #27 (S14): el script que genera el modelo del coche, que la CI ejecuta, solo usa biblioteca estándar sin red ni
 * procesos, y escribe en un único sitio (la rama de `--out`). Los mensajes dan el patrón, no el contenido.
 */
class CarModelScriptRulesTest {

    @Test
    fun onlyAllowedImports() {
        val text = script()
        val modules = Regex("""(?m)^\s*(?:import\s+([\w.]+(?:\s*,\s*[\w.]+)*)|from\s+([\w.]+)\s+import\b)""").findAll(text)
            .flatMap { match ->
                val names = match.groupValues[1].ifEmpty { match.groupValues[2] }
                names.split(',').map { it.trim().substringBefore(' ').substringBefore('.') }
            }.toSet()
        assertTrue("El script no importa nada", modules.isNotEmpty())
        assertEquals(emptySet<String>(), modules - ALLOWED)
        assertTrue("__import__ o importlib", !text.contains("__import__") && !text.contains("importlib"))
    }

    @Test
    fun noNetworkOrProcesses() {
        val text = script()
        val forbidden = listOf("urllib", "socket") + listOf("subprocess", "os.system") + listOf("http", "requests") +
            listOf("eval(", "exec(") +
            // S18: vías a red o procesos sin escribir os., subprocess ni import (sys está permitido).
            listOf("sys.modules", "getattr(") + listOf("setattr(", "compile(") + listOf("globals(", "vars(") + "__builtins__"
        assertEquals(emptyList<String>(), forbidden.filter { text.contains(it) })
    }

    @Test
    fun singleWrite() {
        val text = script()
        val opens = Regex("""\bopen\(([^)]*)\)""").findAll(text).map { it.groupValues[1] }.toList()
        // S18: cada open( lleva un modo literal "rb" o "wb"; un modo en una variable no pasa.
        val literalMode = Regex(""",\s*"(rb|wb)"\s*$""")
        assertTrue("El script no abre ficheros", opens.isNotEmpty())
        for (args in opens) assertTrue("open( sin modo literal \"rb\" o \"wb\"", literalMode.containsMatchIn(args))
        val writes = opens.filter { Regex("""["'][rwax+bt]*[wax+][rwax+bt]*["']""").containsMatchIn(it) }
        assertEquals("open( con modo de escritura", 1, writes.size)
        assertTrue("La escritura no es \"wb\"", writes.single().contains("\"wb\""))
        assertTrue("La escritura no es la de --out", writes.single().contains("args.out"))
        for (pattern in listOf(".write_bytes(", ".write_text(") + "shutil") {
            assertTrue("El script contiene $pattern", !text.contains(pattern))
        }
        assertTrue("El script usa os.", !Regex("""\bos\.""").containsMatchIn(text))
    }

    private fun script(): String {
        val path = System.getProperty(PROPERTY)
            ?: throw AssertionError("Falta la propiedad de sistema $PROPERTY (la fija app/build.gradle.kts)")
        val project = File(path).parentFile?.parentFile?.parentFile
            ?: throw AssertionError("No se encuentra la raíz del proyecto desde $PROPERTY")
        val file = File(project, "tools/car-model/generate_car_glb.py")
        assertTrue("No existe tools/car-model/generate_car_glb.py", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    private companion object {
        const val PROPERTY = "kia.mainDir"
        val ALLOWED = setOf("struct", "json", "math") + setOf("hashlib", "argparse") + "sys"
    }
}
