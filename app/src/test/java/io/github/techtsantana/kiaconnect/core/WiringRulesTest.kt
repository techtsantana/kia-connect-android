package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CA31-CA32 de #7: el presupuesto está cableado y no hay trabajo en segundo plano; CA9 de #8: la sesión no se expone;
 * CA4 de #9: tampoco el presupuesto ni el lector; CA26 de #38: quién guarda el historial de lecturas. Lee `src/main` con la propiedad de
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
        val forbidden = listOf("SessionManager", "AccountSecrets") + listOf("SecureStore", "AppContainer") +
            listOf("ReadingHistoryCodec", "ReadingRecorder")
        val hits = ui.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.flatMap { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.filter { text.contains(it) }.map { "${file.relativeTo(root).invariantSeparatorsPath}: $it" }
        }.toList()
        assertEquals(emptyList<String>(), hits)
    }

    /**
     * CA4 y CA25b de #9 (S8): el presupuesto y el lector no salen de AppContainer; desde #38, tampoco `recorder`. Toda
     * declaración `val`/`var` de esos nombres lleva `private` delante, en la misma línea; ni `fun budget`/`fun reader` ni un `get()` que los
     * devuelva. La UI los usa solo por AppGateway.
     */
    @Test
    fun coreIsNotExposed() {
        val container = File(javaRoot(), APP_CONTAINER).readText(Charsets.UTF_8)

        for (name in listOf("budget", "reader") + "recorder") {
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

    /** CA26 de #38: solo ReadingRecorder guarda lecturas, y solo SessionManager escribe la entrada. */
    @Test
    fun historyHasOneWriter() {
        val sources = sources()
        for ((call, allowed) in HISTORY_CALLS) {
            assertEquals(call, allowed, calling(sources, call))
            val bad = PACKAGE + "ui/Malo.kt" to "class Malo { suspend fun f() = x." + call.substringAfterLast('.') + "a) }"
            if (!call.startsWith("reader.")) assertTrue(call, bad.first in calling(sources + bad, call))
        }
        val direct = PACKAGE + "ui/Malo.kt" to "suspend fun f() = reader.cachedStatus(vehicle)"
        assertTrue(direct.first in calling(sources + direct, "reader.cachedStatus("))
        val entry = PACKAGE + "ui/Malo.kt" to "val e = SecureEntry.READING_HISTORY"
        assertEquals(HISTORY_ENTRY_USERS, containing(sources, "SecureEntry.READING_HISTORY"))
        assertTrue(entry.first in containing(sources + entry, "SecureEntry.READING_HISTORY"))
    }

    /** CA19 y CA26 de #38: un dato guardado no puede hacerse pasar por un estado leído ni por la 12 V de la lectura forzada. */
    @Test
    fun savedReadingIsNotStatus() {
        val sources = sources()
        val status = listOf(PACKAGE + "core/api/Ccs2StatusMapper.kt", PACKAGE + "core/api/VehicleStatus.kt")
        assertEquals(status, building(sources, "VehicleStatus"))
        // En su fichero, solo la declaración y el texto de su toString.
        val own = sources.single { it.first == status.last() }.second
        assertEquals(2, Regex("\\bVehicleStatus\\(").findAll(own).count())
        assertEquals(listOf(CORE_BUDGET + "ForceRefreshGuard.kt"), building(sources, "BatterySnapshot"))

        val bad = PACKAGE + "core/read/Malo.kt" to "val a = BatterySnapshot(b, c); val d = VehicleStatus(e)"
        assertTrue(bad.first in building(sources + bad, "BatterySnapshot"))
        assertTrue(bad.first in building(sources + bad, "VehicleStatus"))

        val readers = sources.filter { it.first.startsWith(CORE_BUDGET) || it.first.startsWith(PACKAGE + "core/read/") }
        assertTrue(readers.isNotEmpty())
        assertEquals(emptyList<String>(), containing(readers, "SavedReading"))
    }

    /** Ruta y texto de cada fuente de `src/main/java`. */
    private fun sources(): List<Pair<String, String>> {
        val root = javaRoot()
        return root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }
            .map { it.relativeTo(root).invariantSeparatorsPath to it.readText(Charsets.UTF_8) }
            .sortedBy { it.first }
            .toList()
    }

    /** Ficheros que llaman a [call]; su declaración (`fun …`) no cuenta. */
    private fun calling(sources: List<Pair<String, String>>, call: String): List<String> {
        val pattern = Regex("(?<!fun )\\b" + Regex.escape(call))
        return sources.filter { pattern.containsMatchIn(it.second) }.map { it.first }
    }

    private fun containing(sources: List<Pair<String, String>>, text: String): List<String> =
        sources.filter { text in it.second }.map { it.first }

    private fun building(sources: List<Pair<String, String>>, type: String): List<String> {
        val pattern = Regex("\\b$type\\(")
        return sources.filter { pattern.containsMatchIn(it.second) }.map { it.first }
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
        const val RECORDER = PACKAGE + "core/readings/ReadingRecorder.kt"
        const val SESSION_MANAGER = CORE_AUTH + "SessionManager.kt"

        /** Cada llamada y los únicos ficheros que la hacen. */
        val HISTORY_CALLS = mapOf(
            "reader.cachedStatus(" to listOf(RECORDER),
            "reader.forceRefresh(" to listOf(RECORDER),
            "updateReadingHistory(" to listOf(RECORDER),
            "resetReadingHistory(" to listOf(RECORDER),
            "saveReadingHistory(" to listOf(SESSION_MANAGER),
            "forgetReadingHistory(" to listOf(SESSION_MANAGER),
        )
        val HISTORY_ENTRY_USERS = listOf(SESSION_MANAGER, PACKAGE + "core/secure/AccountSecrets.kt")
    }
}
