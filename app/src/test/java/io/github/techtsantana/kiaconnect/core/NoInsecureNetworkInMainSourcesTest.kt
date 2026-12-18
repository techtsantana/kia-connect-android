package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CA24 de #6: en `src/main` no hay gestores de confianza propios, verificadores de host, fábricas de socket,
 * interceptores de log ni URL `http://` en el código Kotlin. Los mensajes dan ruta y línea, nunca el contenido.
 */
class NoInsecureNetworkInMainSourcesTest {

    @Test
    fun mainSourcesHaveNoInsecureNetwork() {
        val root = javaRoot()
        val files = root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.sortedBy { it.path }.toList()
        assertTrue("no se encuentran fuentes en src/main/java", files.size >= MIN_SOURCES)

        val findings = files.flatMap { file ->
            val relative = file.relativeTo(root).invariantSeparatorsPath
            file.readLines(Charsets.UTF_8).flatMapIndexed { index, line ->
                detectorsIn(line).map { "$relative:${index + 1}: $it" }
            }
        }

        assertTrue("red insegura en src/main:\n" + findings.joinToString("\n"), findings.isEmpty())
    }

    @Test
    fun detectorsCatchSamples() {
        // Muestras construidas en ejecución para que este fichero no se parezca a lo que busca.
        val samples = listOf(
            "object : X509" + "TrustManager {",
            "val tm: Trust" + "Manager = x",
            "Hostname" + "Verifier { _, _ -> true }",
            ".hostname" + "Verifier(x)",
            ".sslSocket" + "Factory(f, tm)",
            "HttpLogging" + "Interceptor()",
            "val u = \"http" + "://ejemplo\"",
        )
        for ((index, sample) in samples.withIndex()) {
            assertTrue("no se detecta la muestra n.º $index", detectorsIn(sample).isNotEmpty())
        }
        assertTrue(PATTERNS.all { pattern -> samples.any { pattern.containsMatchIn(it) } })

        for (clean in listOf("val u = \"https" + "://ejemplo\"", "TrustedThing()")) {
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

    private fun detectorsIn(line: String): List<String> =
        PATTERNS.filter { it.containsMatchIn(line) }.map { "patrón ${PATTERNS.indexOf(it)}" }

    private companion object {
        const val PROPERTY = "kia.mainDir"
        const val MIN_SOURCES = 10

        val PATTERNS = listOf(
            Regex("TrustManager"),
            Regex("HostnameVerifier"),
            Regex("hostnameVerifier\\("),
            Regex("sslSocketFactory\\("),
            Regex("HttpLoggingInterceptor"),
            Regex("\"http://"),
        )
    }
}
