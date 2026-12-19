package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CA10 de #8: reglas sobre las fuentes de la UI que un test de ViewModel no ve. Lee `src/main` con la propiedad de
 * sistema `kia.mainDir`. Los mensajes dan rutas y patrones, nunca contenido.
 *
 * Nunca tres nombres alfanuméricos seguidos en una lista literal: la regla kia-fingerprint-triplet de gitleaks los
 * marcaría.
 */
class UiRulesTest {

    /** S6: la marca de ventana segura solo en SecureWindowEffect.kt, y el efecto solo se usa en KiaConnectRoot. */
    @Test
    fun secureWindowIsCentral() {
        val root = javaRoot()

        assertEquals(listOf(SECURE_EFFECT), filesContaining(root, "FLAG_SECURE"))
        assertEquals(listOf(ROOT), filesContaining(root, EFFECT_CALL) - SECURE_EFFECT)
        val effect = read(root, SECURE_EFFECT)
        assertEquals("$SECURE_EFFECT usa el efecto además de definirlo", 1, effect.split(EFFECT_CALL).size - 1)
        assertTrue("$SECURE_EFFECT no define el efecto", effect.contains("fun $EFFECT_CALL"))
    }

    /** S1: los ViewModel de pantalla se crean en el dueño de la ruta; solo AppViewModel en el store de la Activity. */
    @Test
    fun screenViewModelsUseRouteOwner() {
        val root = javaRoot()
        val calls = callsOf(read(root, ROOT), VIEW_MODEL_CALL)
        assertTrue("$ROOT no crea ViewModels", calls.isNotEmpty())

        val activityScoped = calls.filter { "AppViewModel(" in it }
        assertEquals("$ROOT: creaciones de AppViewModel", 1, activityScoped.size)
        for (call in calls - activityScoped.toSet()) {
            assertTrue("$ROOT: $VIEW_MODEL_CALL sin viewModelStoreOwner", "viewModelStoreOwner =" in call)
        }
        assertEquals(listOf(ROOT), filesContaining(File(root, UI), VIEW_MODEL_CALL).map { "$UI/$it" })
    }

    /** Decisión 3: nada de la UI en estado restaurable; en login y perfil, ni rememberSaveable. */
    @Test
    fun noSavedSecrets() {
        val ui = File(javaRoot(), UI)

        for (pattern in listOf("rememberTextFieldState", "SavedStateHandle")) {
            assertEquals(pattern, emptyList<String>(), filesContaining(ui, pattern))
        }
        for (dir in listOf("login", "profile")) {
            assertEquals("$dir: rememberSaveable", emptyList<String>(), filesContaining(File(ui, dir), "rememberSaveable"))
        }
    }

    /** Los ViewModel, RouteScopes y BoundedTextReader se prueban en JVM: sin `android.*`. */
    @Test
    fun viewModelsArePure() {
        val ui = File(javaRoot(), UI)
        val pure = sources(ui).filter {
            it.name.endsWith("ViewModel.kt") || it.name == "RouteScopes.kt" || it.name == "BoundedTextReader.kt"
        }
        assertTrue("No hay ViewModels en ui/", pure.size >= 5)
        val hits = pure.filter { Regex("""(?m)^import android\.""").containsMatchIn(it.readText(Charsets.UTF_8)) }
            .map { it.relativeTo(ui).invariantSeparatorsPath }
        assertEquals(emptyList<String>(), hits)
    }

    /**
     * S-i2: `readUri` (no `suspend`) captura `IOException` y `RuntimeException`, sin guardar, imprimir ni relanzar la
     * excepción: un `ContentProvider` de terceros no puede cerrar la app con una traza que lleve la URI.
     */
    @Test
    fun readUriCatchesProviderFailures() {
        val text = read(javaRoot(), "$UI/profile/ProfileSources.kt")
        val start = text.indexOf("fun readUri(")
        assertTrue("Falta readUri", start >= 0)
        // Hasta la siguiente declaración del fichero (su KDoc), o el final: `} catch` también empieza en la columna 0.
        val next = text.indexOf("\n/**", start)
        val body = text.substring(start, if (next > start) next else text.length)

        val line = text.substring(text.lastIndexOf('\n', start) + 1, start)
        assertTrue("readUri es suspend", !line.contains("suspend"))
        for (caught in listOf("catch (e: IOException)", "catch (e: RuntimeException)")) {
            assertTrue("readUri sin $caught", body.contains(caught))
        }
        for (leak in listOf("e.message", "e.toString", "printStackTrace", "throw e", "Log.")) {
            assertTrue("readUri usa la excepción: $leak", !body.contains(leak))
        }
        assertEquals("catch en readUri", 2, body.split("catch (").size - 1)
    }

    /** Decisión 6 y S5: ninguna vía de navegador ni de URL, en el código, en el manifiesto ni en `res/`. */
    @Test
    fun noBrowser() {
        val main = mainDir()
        val root = javaRoot()
        val forbidden = listOf(
            "LocalUriHandler",
            "openUri",
            "CustomTabs",
            "WebView",
            "LinkAnnotation",
            "startActivity(",
            "parseUri",
            "coerceToText",
            "ACTION_VIEW",
            "takePersistableUriPermission",
            "Intent.ACTION_",
        )
        val hits = forbidden.flatMap { pattern -> filesContaining(root, pattern).map { "$it: $pattern" } }
        assertEquals(emptyList<String>(), hits)

        val manifest = File(main, "AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue("El manifiesto declara <queries>", !manifest.contains("<queries"))

        val res = File(main, "res")
        assertTrue("No existe res/", res.isDirectory)
        val resHits = res.walkTopDown().filter { it.isFile }.flatMap { file ->
            val text = XMLNS.replace(file.readText(Charsets.UTF_8), "")
            listOf("http://", "https://", "www.").filter { it in text }
                .map { "${file.relativeTo(res).invariantSeparatorsPath}: $it" }
        }.toList()
        assertEquals(emptyList<String>(), resHits)
    }

    /** El texto de cada llamada `[name]…)` con los paréntesis equilibrados. */
    private fun callsOf(text: String, name: String): List<String> {
        val calls = mutableListOf<String>()
        var from = text.indexOf(name)
        while (from >= 0) {
            var depth = 0
            var end = from + name.length - 1
            while (end < text.length) {
                when (text[end]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                if (depth == 0) break
                end++
            }
            calls += text.substring(from, minOf(end + 1, text.length))
            from = text.indexOf(name, end)
        }
        return calls
    }

    private fun sources(dir: File): List<File> =
        dir.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.toList()

    private fun filesContaining(root: File, needle: String): List<String> = sources(root)
        .filter { it.readText(Charsets.UTF_8).contains(needle) }
        .map { it.relativeTo(root).invariantSeparatorsPath }
        .sorted()

    private fun read(root: File, path: String): String = File(root, path).readText(Charsets.UTF_8)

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
        const val UI = PACKAGE + "ui"
        const val ROOT = "$UI/KiaConnectRoot.kt"
        const val SECURE_EFFECT = "$UI/SecureWindowEffect.kt"
        const val EFFECT_CALL = "SecureWindowEffect("
        const val VIEW_MODEL_CALL = "viewModel("

        /** Declaraciones de espacio de nombres de Android (`xmlns:android="http://schemas.android.com/…"`). */
        val XMLNS = Regex("""xmlns:[A-Za-z0-9_]+="http://schemas\.android\.com/[^"]*"""")
    }
}
