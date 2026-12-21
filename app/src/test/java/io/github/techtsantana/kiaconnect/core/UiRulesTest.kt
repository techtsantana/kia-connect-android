package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CA10 de #8 y CA24-CA25b de #9: reglas sobre las fuentes de la UI que un test de ViewModel no ve. Lee `src/main` con
 * la propiedad de sistema `kia.mainDir`. Los mensajes dan rutas y patrones, nunca contenido.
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

    /** Decisión 3 de #8: nada de la UI en estado restaurable; en login, perfil y datos del coche (S4 de #9), ni rememberSaveable. */
    @Test
    fun noSavedSecrets() {
        val ui = File(javaRoot(), UI)

        for (pattern in listOf("rememberTextFieldState", "SavedStateHandle")) {
            assertEquals(pattern, emptyList<String>(), filesContaining(ui, pattern))
        }
        for (dir in listOf("login", "profile", "home")) {
            assertTrue("No existe ui/$dir", File(ui, dir).isDirectory)
            assertEquals("$dir: rememberSaveable", emptyList<String>(), filesContaining(File(ui, dir), "rememberSaveable"))
        }
    }

    /** Los ViewModel, RouteScopes, BoundedTextReader y los formateadores de #9 y #21 se prueban en JVM: sin `android.*`. */
    @Test
    fun viewModelsArePure() {
        val ui = File(javaRoot(), UI)
        val named = setOf("RouteScopes.kt", "BoundedTextReader.kt") + setOf("StatusFormat.kt", "TripsFormat.kt") +
            setOf("BudgetFormat.kt", "ForcePreview.kt") + "GeoUri.kt" + setOf("AppColors.kt", "DashboardFormat.kt") +
            setOf("CarDiagram.kt", "ChartFormat.kt")
        val pure = sources(ui).filter { it.name.endsWith("ViewModel.kt") || it.name in named }
        assertTrue("Faltan ViewModels o formateadores en ui/", pure.size >= 11)
        assertTrue("Faltan formateadores en ui/", pure.map { it.name }.containsAll(named))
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

    /**
     * Decisión 6 y S5 de #8: ninguna vía de navegador ni de URL, en el código, en el manifiesto ni en `res/`. Única
     * excepción, con nombre (decisión 7 y S5 de #9): la vista `geo:` de MapsLauncher.kt, con una lista blanca explícita
     * de pares (fichero, patrón).
     */
    @Test
    fun noBrowser() {
        val main = mainDir()
        val root = javaRoot()
        // Nunca tres nombres alfanuméricos seguidos: la regla kia-fingerprint-triplet de gitleaks los marcaría.
        val forbidden = listOf("LocalUriHandler", "openUri") + listOf("CustomTabs", "WebView") +
            listOf("LinkAnnotation", "parseUri") + listOf("coerceToText", "takePersistableUriPermission") +
            listOf("\"android.intent.action", "PendingIntent") + listOf("sendBroadcast", "startService")
        val hits = forbidden.flatMap { pattern -> filesContaining(root, pattern).map { "$it: $pattern" } }
        assertEquals(emptyList<String>(), hits)

        // `startActivit` es un prefijo: cubre startActivity(, startActivities y startActivityForResult.
        val allowed = listOf("startActivit", "ACTION_VIEW", "Intent.ACTION_", "Intent(", "Uri.parse(")
            .associateWith { setOf(MAPS_LAUNCHER) }
        val outside = allowed.flatMap { (pattern, files) ->
            (filesContaining(root, pattern) - files).map { "$it: $pattern" }
        }
        assertEquals(emptyList<String>(), outside)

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

    /**
     * CA24 de #9 (S5, P2-3): MapsLauncher.kt solo abre una vista `geo:` que construye GeoUri, sin destinatario fijado,
     * sin extras ni permisos de URI, y la captura no usa la excepción. Solo LocationScreen.kt lo llama, y con
     * coordenadas: la firma no recibe un `String`.
     */
    @Test
    fun mapsLauncherOnlyGeo() {
        val root = javaRoot()
        val text = read(root, MAPS_LAUNCHER)

        assertTrue("$MAPS_LAUNCHER sin GeoUri.of(", text.contains("GeoUri.of("))
        assertEquals("$MAPS_LAUNCHER: startActivity(", 1, count(text, "startActivity("))
        assertEquals("$MAPS_LAUNCHER: Intent(", 1, count(text, "Intent("))
        assertEquals("$MAPS_LAUNCHER: Intent.ACTION_", 1, count(text, "Intent.ACTION_"))
        assertEquals("$MAPS_LAUNCHER: Intent.ACTION_VIEW", 1, count(text, "Intent.ACTION_VIEW"))
        assertTrue("$MAPS_LAUNCHER: startActivity sin la vista", text.contains("Intent(Intent.ACTION_VIEW, Uri.parse("))
        val banned = listOf("http", "www.", "ACTION_SEND") + listOf("createChooser", "putExtra") +
            listOf("resolveActivity", "setPackage") + listOf("setComponent", "addFlags") + listOf("setFlags", "FLAG_GRANT")
        for (pattern in banned) assertTrue("$MAPS_LAUNCHER contiene $pattern", !text.contains(pattern))

        assertTrue("$MAPS_LAUNCHER sin catch", text.contains("catch (e: ActivityNotFoundException)"))
        assertEquals("$MAPS_LAUNCHER: catch", 1, count(text, "catch ("))
        for (leak in listOf("e.message", "e.toString", "printStackTrace", "throw e", "Log.")) {
            assertTrue("$MAPS_LAUNCHER usa la excepción: $leak", !text.contains(leak))
        }

        assertEquals(listOf(LOCATION_SCREEN), filesContaining(root, "openInMaps(") - MAPS_LAUNCHER)
        val start = text.indexOf("fun openInMaps(")
        assertTrue("$MAPS_LAUNCHER no define openInMaps", start >= 0)
        val signature = text.substring(start, text.indexOf(')', start) + 1)
        assertTrue("openInMaps recibe un String", !signature.contains("String"))
        assertEquals("$MAPS_LAUNCHER: fun", 1, count(text, "fun "))
    }

    /**
     * CA25 de #9 (S3): el JSON de Kia sin redactar no llega a la UI. En `ui/`, la palabra `raw` (también en `run { raw }`,
     * `with(x) { raw }` o `::raw`) solo aparece en VehicleDataViewModel.kt y en líneas que pasan por RawJsonRedactor;
     * `RawEntry(` solo se construye allí; y `Json {` solo existe en `core/`.
     */
    @Test
    fun rawOnlyThroughRedactor() {
        val root = javaRoot()
        val ui = File(root, UI)
        val word = Regex("""\braw\b""")

        val files = sources(ui).filter { word.containsMatchIn(it.readText(Charsets.UTF_8)) }
            .map { it.relativeTo(root).invariantSeparatorsPath }
        assertEquals(listOf(DATA_VIEW_MODEL), files)
        val lines = read(root, DATA_VIEW_MODEL).lines().withIndex().filter { word.containsMatchIn(it.value) }
        assertTrue("$DATA_VIEW_MODEL no usa RawJsonRedactor", lines.isNotEmpty())
        for ((index, line) in lines) {
            assertTrue("$DATA_VIEW_MODEL:${index + 1}: raw sin RawJsonRedactor", line.contains("RawJsonRedactor."))
        }

        assertEquals(listOf(DATA_VIEW_MODEL), filesContaining(ui, "RawEntry(").map { "$UI/$it" })
        val json = filesContaining(root, "Json {").filterNot { it.startsWith(PACKAGE + "core/") }
        assertEquals(emptyList<String>(), json)
    }

    /**
     * CA11 de #21 (S4): Inicio admite capturas, así que sus ficheros solo leen el estado del coche: ni la ubicación, ni
     * los viajes, ni las estadísticas, ni el JSON de Kia, ni «Abrir en mapas».
     */
    @Test
    fun overviewShowsOnlyStatus() {
        val home = File(javaRoot(), "$UI/home")
        val files = listOf("DashboardScreen.kt", "Cards.kt") + listOf("CarDiagramView.kt", "DashboardFormat.kt") +
            listOf("CarDiagram.kt", "HomeNavigationBar.kt")
        // Nunca tres nombres alfanuméricos seguidos: la regla kia-fingerprint-triplet de gitleaks los marcaría.
        val forbidden = listOf(".location", ".monthTrips") + listOf(".dayTrips", ".history") +
            listOf(".rawEntries", "openInMaps(") + listOf(".raw", "ParkLocation") + listOf("MonthTrips", "DayTrips") +
            listOf("DrivingHistory", "RawEntry")
        val hits = files.flatMap { name ->
            val file = File(home, name)
            assertTrue("No existe ui/home/$name", file.isFile)
            val text = file.readText(Charsets.UTF_8)
            forbidden.filter { it in text }.map { "ui/home/$name: $it" }
        }
        assertEquals(emptyList<String>(), hits)
    }

    /**
     * CA12 de #21 (S3): sin librerías de iconos; cada icono es un vector local de Material Symbols con su origen, solo
     * `<vector>` y `<path>`, y sin el atributo `android:tint`.
     */
    @Test
    fun iconsAreLocalVectors() {
        val root = javaRoot()
        assertEquals(emptyList<String>(), filesContaining(root, "androidx.compose.material.icons"))
        val project = mainDir().parentFile?.parentFile?.parentFile
            ?: throw AssertionError("No se encuentra la raíz del proyecto desde $PROPERTY")
        for (path in listOf("app/build.gradle.kts", "gradle/libs.versions.toml")) {
            val file = File(project, path)
            assertTrue("No existe $path", file.isFile)
            assertTrue("$path: material-icons", !file.readText(Charsets.UTF_8).contains("material-icons"))
        }

        val drawable = File(mainDir(), "res/drawable")
        val icons = drawable.listFiles { f -> f.name.startsWith("ic_") && f.name.endsWith(".xml") }.orEmpty()
            .filter { it.name != "ic_launcher_foreground.xml" }
        assertTrue("Faltan iconos en res/drawable", icons.size >= 25)
        val element = Regex("""<\s*([A-Za-z_][\w:.-]*)""")
        for (icon in icons) {
            val text = icon.readText(Charsets.UTF_8)
            for (needle in listOf("Material Symbols", "Apache-2.0")) assertTrue("${icon.name} sin $needle", text.contains(needle))
            // El comentario de origen dice «sin android:tint»: el atributo se busca fuera de los comentarios.
            val markup = text.replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), "")
            assertTrue("${icon.name}: android:tint", !markup.contains("android:tint"))
            val tags = element.findAll(markup).map { it.groupValues[1] }.toSet()
            assertEquals("${icon.name}: elementos", setOf("vector", "path"), tags)
        }
    }

    /**
     * S1 de #21: ninguna transición animada entre secciones en `ui/`. La marca `FLAG_SECURE` cambia en la composición que
     * pinta la sección nueva; con una animación, el contenido protegido seguiría a la vista mientras sale.
     */
    @Test
    fun noAnimatedSectionTransitions() {
        val ui = File(javaRoot(), UI)
        val forbidden = listOf("Crossfade", "AnimatedContent") + listOf("AnimatedVisibility", "animateContentSize")
        val hits = forbidden.flatMap { pattern -> filesContaining(ui, pattern).map { "$it: $pattern" } }
        assertEquals(emptyList<String>(), hits)
    }

    private fun count(text: String, needle: String): Int = text.split(needle).size - 1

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
        const val MAPS_LAUNCHER = "$UI/home/MapsLauncher.kt"
        const val LOCATION_SCREEN = "$UI/home/LocationScreen.kt"
        const val DATA_VIEW_MODEL = "$UI/home/VehicleDataViewModel.kt"

        /** Declaraciones de espacio de nombres de Android (`xmlns:android="http://schemas.android.com/…"`). */
        val XMLNS = Regex("""xmlns:[A-Za-z0-9_]+="http://schemas\.android\.com/[^"]*"""")
    }
}
