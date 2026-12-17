package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Vigila que `src/main` no tenga logs ni salidas por consola, ni en debug ni en release (CA13): hasta
 * #5, el APK debug es el que se usa. Los mensajes dan la ruta relativa a `src/main/java` y la línea,
 * nunca el contenido. La raíz llega por la propiedad de sistema `kia.mainDir` (`app/build.gradle.kts`).
 */
class NoLoggingInMainSourcesTest {

    @Test
    fun mainSourcesAreFound() {
        val count = sourceFiles(javaRoot()).size
        assertTrue("hay $count fuentes en src/main/java; se esperaban al menos $MIN_SOURCES", count >= MIN_SOURCES)
    }

    @Test
    fun mainSourcesHaveNoLogging() {
        val root = javaRoot()
        val files = sourceFiles(root)
        assertTrue("hay menos de $MIN_SOURCES fuentes en src/main/java", files.size >= MIN_SOURCES)

        val findings = files.flatMap { file ->
            val relative = file.relativeTo(root).invariantSeparatorsPath
            file.readLines(Charsets.UTF_8).flatMapIndexed { index, line ->
                detectorsIn(line).map { "$relative:${index + 1}: $it" }
            }
        }

        assertTrue("logs o salidas por consola en src/main:\n" + findings.joinToString("\n"), findings.isEmpty())
    }

    @Test
    fun detectorsCatchSamples() {
        // Muestras construidas en ejecución para que este fichero no se parezca a lo que busca.
        val samples = listOf(
            "import android.util" + ".Log",
            "Log" + ".v(tag, x)",
            "Log" + ".d(tag, x)",
            "Log" + ".i(tag, x)",
            "Log" + ".w(tag, x)",
            "Log" + ".e(tag, x)",
            "Log" + ".wtf(tag, x)",
            "Log" + ".println(1, tag, x)",
            "print" + "ln(x)",
            "print" + "(x)",
            "System" + ".out.write(1)",
            "System" + ".err.write(1)",
            "e." + "printStackTrace()",
            "Tim" + "ber.d(x)",
        )
        for (sample in samples) {
            assertTrue("no se detecta la muestra n.º ${samples.indexOf(sample)}", detectorsIn(sample).isNotEmpty())
        }
        assertTrue(PATTERNS.all { pattern -> samples.any { pattern.containsMatchIn(it) } })

        for (clean in listOf("Logger" + ".d(x)", "catalog" + ".d(x)")) {
            assertTrue("falso positivo", detectorsIn(clean).isEmpty())
        }
    }

    private fun javaRoot(): File {
        val path = System.getProperty(PROPERTY)
            ?: throw AssertionError("Falta la propiedad de sistema $PROPERTY (la fija app/build.gradle.kts)")
        val dir = File(path, "java")
        if (!dir.isDirectory) throw AssertionError("El directorio java de $PROPERTY no existe")
        return dir
    }

    private fun sourceFiles(root: File): List<File> = root.walkTopDown()
        .filter { it.isFile && it.extension in setOf("kt", "java") }
        .sortedBy { it.path }
        .toList()

    private fun detectorsIn(line: String): List<String> =
        PATTERNS.filter { it.containsMatchIn(line) }.map { "patrón ${PATTERNS.indexOf(it)}" }

    private companion object {
        const val PROPERTY = "kia.mainDir"
        const val MIN_SOURCES = 10

        val PATTERNS = listOf(
            Regex("android\\.util\\.Log"),
            Regex("\\bLog\\.(v|d|i|w|e|wtf|println)\\("),
            Regex("\\bprintln\\("),
            Regex("\\bprint\\("),
            Regex("System\\.(out|err)"),
            Regex("\\.printStackTrace\\("),
            Regex("\\bTimber\\b"),
        )
    }
}
