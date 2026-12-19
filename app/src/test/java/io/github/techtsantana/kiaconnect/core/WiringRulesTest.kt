package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CA31-CA32 de #7: el presupuesto está cableado y no hay trabajo en segundo plano; CA9 de #8: la sesión no se expone;
 * CA4 de #9: tampoco el presupuesto ni el lector. Lee `src/main` con la propiedad de
 * sistema `kia.mainDir`. Los mensajes dan rutas y patrones, nunca contenido.
 */
class WiringRulesTest {

    @Test
    fun budgetIsWired() {
        val root = javaRoot()

        assertEquals(listOf(CORE_AUTH + "RequestGate.kt"), filesContaining(root, "UNLIMITED"))
        assertEquals(listOf(APP_CONTAINER), filesContaining(root, "LimitsStoreFactory" + ".create("))
        assertEquals(listOf(CORE_BUDGET + "ForceRefreshGuard.kt"), filesContaining(root, "PrepaidPermit" + "("))

        val container = File(root, APP_CONTAINER).readText(Charsets.UTF_8)
        assertEquals(1, container.split("LimitsStoreFactory" + ".create(").size - 1)
        for (api in listOf("KiaAuthApi", "KiaReadApi")) {
            val call = Regex("""\b$api\(([^)]*)\)""").find(container)
            assertTrue("$api no se construye en AppContainer", call != null)
            val args = call!!.groupValues[1].split(',').map { it.trim() }
            assertTrue("$api no recibe budget", "budget" in args)
        }
        assertTrue("SessionManager sin LoginThrottle", Regex("""LoginThrottle\(limitsStore""").containsMatchIn(container))
    }

    /** CA9 de #8 (S7 de #7): la sesión no sale de AppContainer y la UI no nombra el núcleo de la sesión ni el almacén. */
    @Test
    fun sessionIsNotExposed() {
        val root = javaRoot()
        val container = File(root, APP_CONTAINER).readText(Charsets.UTF_8)

        assertTrue("AppContainer sin private val session", container.contains("private val session"))
        assertTrue("AppContainer expone val session", !Regex("""(?m)^\s*val session\b""").containsMatchIn(container))
        assertEquals(listOf(APP_CONTAINER), filesContaining(root, "session" + ".logout("))

        val ui = File(root, PACKAGE + "ui")
        assertTrue("No existe ui/", ui.isDirectory)
        // Nunca tres nombres alfanuméricos seguidos: la regla kia-fingerprint-triplet de gitleaks los marcaría.
        val forbidden = listOf("SessionManager", "AccountSecrets") + listOf("SecureStore", "AppContainer")
        val hits = ui.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.flatMap { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.filter { text.contains(it) }.map { "${file.relativeTo(root).invariantSeparatorsPath}: $it" }
        }.toList()
        assertEquals(emptyList<String>(), hits)
    }

    /**
     * CA4 y CA25b de #9 (S8): el presupuesto y el lector no salen de AppContainer. Toda declaración `val`/`var` de
     * `budget` o `reader` lleva `private` delante, en la misma línea; ni `fun budget`/`fun reader` ni un `get()` que los
     * devuelva. La UI los usa solo por AppGateway.
     */
    @Test
    fun coreIsNotExposed() {
        val container = File(javaRoot(), APP_CONTAINER).readText(Charsets.UTF_8)

        for (name in listOf("budget", "reader")) {
            val declarations = Regex("""(?m)^(.*)\b(val|var)\s+$name\b""").findAll(container).toList()
            assertEquals("$APP_CONTAINER: declaraciones de $name", 1, declarations.size)
            for (declaration in declarations) {
                val before = declaration.groupValues[1]
                assertTrue("$APP_CONTAINER: $name sin private", Regex("""\bprivate\s+$""").containsMatchIn(before))
                assertTrue("$APP_CONTAINER: $name con otra visibilidad", !Regex("""\b(public|internal|protected)\b""").containsMatchIn(before))
            }
            assertTrue("$APP_CONTAINER: fun $name", !Regex("""\bfun\s+(`)?$name\b""").containsMatchIn(container))
            assertTrue(
                "$APP_CONTAINER: get() que devuelve $name",
                !Regex("""\bget\(\)\s*(=\s*|\{\s*return\s+)$name\b""").containsMatchIn(container),
            )
        }
    }

    @Test
    fun noBackgroundWork() {
        val root = mainDir()
        // Nunca tres nombres alfanuméricos seguidos: la regla kia-fingerprint-triplet de gitleaks los marcaría.
        val forbidden = listOf(
            "WorkManager", "AlarmManager", "androidx.work",
            "JobScheduler", "JobService", ": Service(",
            "BroadcastReceiver", "scheduleAtFixedRate", "Timer(",
            "ScheduledExecutorService",
        )
        val sources = File(root, "java").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.toList()
        assertTrue("No hay fuentes bajo $PROPERTY", sources.isNotEmpty())
        val hits = sources.flatMap { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.filter { text.contains(it) }.map { "${file.relativeTo(root).invariantSeparatorsPath}: $it" }
        }
        assertEquals(emptyList<String>(), hits)

        val manifest = File(root, "AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue("El manifiesto declara un <service>", !manifest.contains("<service"))
        assertTrue("El manifiesto declara un <receiver>", !manifest.contains("<receiver"))
    }

    private fun filesContaining(root: File, needle: String): List<String> = root.walkTopDown()
        .filter { it.isFile && it.extension in setOf("kt", "java") }
        .filter { it.readText(Charsets.UTF_8).contains(needle) }
        .map { it.relativeTo(root).invariantSeparatorsPath }
        .sorted()
        .toList()

    private fun javaRoot(): File {
        val dir = File(mainDir(), "java")
        if (!dir.isDirectory) throw AssertionError("El directorio java de $PROPERTY no existe")
        return dir
    }

    private fun mainDir(): File {
        val path = System.getProperty(PROPERTY)
            ?: throw AssertionError("Falta la propiedad de sistema $PROPERTY (la fija app/build.gradle.kts)")
        val dir = File(path)
        if (!dir.isDirectory) throw AssertionError("El directorio de $PROPERTY no existe")
        return dir
    }

    private companion object {
        const val PROPERTY = "kia.mainDir"
        const val PACKAGE = "io/github/techtsantana/kiaconnect/"
        const val APP_CONTAINER = PACKAGE + "AppContainer.kt"
        const val CORE_AUTH = PACKAGE + "core/auth/"
        const val CORE_BUDGET = PACKAGE + "core/budget/"
    }
}
