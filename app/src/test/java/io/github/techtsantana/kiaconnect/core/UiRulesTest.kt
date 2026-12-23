package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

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
            setOf("CarDiagram.kt", "ChartFormat.kt") + "AppLayout.kt" + setOf("CarSceneModel.kt", "CarSceneSupport.kt") +
            setOf("LevelBands.kt", "CarEnvironment.kt") + "LicenseCatalog.kt" +
            setOf("UnusedFieldsFormat.kt", "VehicleDetailsFormat.kt") + setOf("TripsSummaryFormat.kt", "ConsumptionFormat.kt") +
            "HistoryFormat.kt"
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
     * `RawEntry(` solo se construye allí; y `Json {` solo existe en `core/`. Ajuste de #27: el identificador del recurso
     * del modelo del coche, `R.raw.car_v1`, no es el JSON de Kia y no cuenta (solo ese literal exacto).
     */
    @Test
    fun rawOnlyThroughRedactor() {
        val root = javaRoot()
        val ui = File(root, UI)
        val word = Regex("""\braw\b""")

        val files = sources(ui).filter { word.containsMatchIn(it.readText(Charsets.UTF_8).replace(CAR_MODEL_RES, "")) }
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
     * los viajes, ni las estadísticas, ni el JSON de Kia, ni «Abrir en mapas». Del historial de lecturas (#38), solo el modo
     * y la hora del último dato: ni la serie ni un valor.
     */
    @Test
    fun overviewShowsOnlyStatus() {
        val home = File(javaRoot(), "$UI/home")
        val files = listOf("DashboardScreen.kt", "Cards.kt") + listOf("CarDiagramView.kt", "DashboardFormat.kt") +
            listOf("CarDiagram.kt", "HomeNavigationBar.kt") + "Gauges.kt" + listOf("CarView.kt", "CarScene.kt") +
            listOf("CarSceneModel.kt", "CarSceneSupport.kt") + listOf("LevelBands.kt", "CarEnvironment.kt") +
            "HistoryCards.kt"
        val hits = files.flatMap { name ->
            val file = File(home, name)
            assertTrue("No existe ui/home/$name", file.isFile)
            notForOverview(file.readText(Charsets.UTF_8)).map { "ui/home/$name: $it" }
        }
        assertEquals(emptyList<String>(), hits)

        // Que la regla detecta cada vía por la que lo guardado llegaría a Inicio (#38).
        val bad = listOf("data.savedSeries.value", "data.history.value") + "import a.SavedReading" + "val h: ReadingHistory" +
            "val v: HistoryView" + "HistoryFormat.last(v, n, z)"
        for (line in bad) assertEquals(line, 1, notForOverview(line).size)
        assertEquals(emptyList<String>(), notForOverview("data.savingMode; data.lastSavedAt; HomeSection.HISTORY"))
    }

    private fun notForOverview(source: String): List<String> {
        // Nunca tres nombres alfanuméricos seguidos: la regla kia-fingerprint-triplet de gitleaks los marcaría.
        val forbidden = listOf(".location", ".monthTrips") + listOf(".dayTrips", ".history") +
            listOf(".rawEntries", "openInMaps(") + listOf(".raw", "ParkLocation") + listOf("MonthTrips", "DayTrips") +
            listOf("DrivingHistory", "RawEntry") + listOf(".previousMonth", ".openedDays") +
            listOf("TripsSummaryFormat", "ConsumptionFormat") +
            listOf(".savedSeries", "SavedReading") + listOf("ReadingHistory", "HistoryView") + "HistoryFormat"
        // Ajuste de #27: el recurso del modelo del coche (`R.raw.car_v1`) no es el JSON de Kia.
        val text = source.replace(CAR_MODEL_RES, "")
        return forbidden.filter { it in text }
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
        // 24 desde #27: se quitó ic_range (la autonomía va en el anillo de combustible).
        assertTrue("Faltan iconos en res/drawable", icons.size >= 24)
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

    /**
     * CA5 de #27 (E6): la escala sale del ancho disponible (`LocalLayoutSpec`), no del tamaño de la pantalla de la
     * configuración.
     */
    @Test
    fun noScreenConfigurationSizes() {
        val ui = File(javaRoot(), UI)
        val forbidden = listOf("screenWidthDp", "screenHeightDp") + "LocalConfiguration"
        val hits = forbidden.flatMap { pattern -> filesContaining(ui, pattern).map { "$it: $pattern" } }
        assertEquals(emptyList<String>(), hits)
    }

    /** CA5 de #27 (E4): ningún tamaño de letra fuera de `ui/theme/`, salvo la cifra de los anillos con su tope. */
    @Test
    fun typographyOnlyInTheme() {
        val ui = File(javaRoot(), UI)
        val sp = Regex("""\d+(\.\d+)?\.sp\b""")
        val hits = sources(ui).filterNot { it.relativeTo(ui).invariantSeparatorsPath.startsWith("theme/") }.flatMap { file ->
            val name = file.relativeTo(ui).invariantSeparatorsPath
            val text = file.readText(Charsets.UTF_8)
            val sizes = if (sp.containsMatchIn(text)) listOf("$name: .sp") else emptyList()
            val allowed = if (name == "home/Gauges.kt") "fontSize = heroTextSize()" else null
            val fontSizes = text.lines().filter { "fontSize =" in it && (allowed == null || allowed !in it) }
                .map { "$name: fontSize =" }
            sizes + fontSizes
        }
        assertEquals(emptyList<String>(), hits)
        assertTrue("Gauges.kt sin heroTextSize()", read(File(javaRoot(), UI), "home/Gauges.kt").contains("fontSize = heroTextSize()"))
    }

    /**
     * CA12 de #27 (S1): las animaciones solo en Inicio, nada infinito, y los componentes animados solo se usan desde
     * Inicio. Las secciones protegidas no se animan nunca.
     */
    @Test
    fun animationsOnlyInOverview() {
        val ui = File(javaRoot(), UI)
        val animated = listOf(Regex("""animate[A-Z]"""), Regex("""Animatable\(""")) +
            listOf(Regex("""\btween\("""), Regex("""\bspring\(""")) + listOf(Regex("""\bkeyframes\b"""), Regex("""updateTransition""")) +
            listOf(Regex("""repeatable\("""), Regex("""withFrame(Nanos|Millis)"""))
        val files = sources(ui).filter { file -> animated.any { it.containsMatchIn(file.readText(Charsets.UTF_8)) } }
            .map { it.relativeTo(ui).invariantSeparatorsPath }.toSet()
        assertTrue("Animaciones fuera de Inicio: ${files - ANIMATED_FILES}", (files - ANIMATED_FILES).isEmpty())

        val infinite = listOf("rememberInfiniteTransition", "InfiniteTransition") + listOf("infiniteRepeatable", "withInfiniteAnimationFrame")
        val hits = infinite.flatMap { pattern -> filesContaining(ui, pattern).map { "$it: $pattern" } }
        assertEquals(emptyList<String>(), hits)

        assertEquals(listOf("home/DashboardScreen.kt"), filesContaining(ui, "GaugeRing(") - "home/Gauges.kt")
        assertEquals(listOf("home/DashboardScreen.kt"), filesContaining(ui, "CarView(") - "home/CarView.kt")
        assertEquals(listOf("home/CarView.kt"), filesContaining(ui, "CarScene(") - "home/CarScene.kt")
    }

    /**
     * CA23 de #27 (S11): Filament solo en CarScene.kt, con TextureView, render bajo demanda y limpieza; una sola entrada
     * al parser de glTF, y solo con el modelo empaquetado.
     */
    @Test
    fun filamentOnlyInCarScene() {
        val root = javaRoot()
        assertEquals(listOf(CAR_SCENE), filesContaining(root, "com.google.android.filament"))
        val banned = listOf("SurfaceView", "addResourceData") + listOf("ModelViewer", "KTX1Loader")
        assertEquals(emptyList<String>(), banned.flatMap { p -> filesContaining(root, p).map { "$it: $p" } })

        val text = read(root, CAR_SCENE)
        for (needed in listOf("TextureView", "DisposableEffect") + "engine.destroy()") {
            assertTrue("$CAR_SCENE sin $needed", text.contains(needed))
        }
        // postFrameCallback solo en una función que consulta RenderScheduler.
        assertEquals("$CAR_SCENE: postFrameCallback", 1, count(text, "postFrameCallback("))
        val at = text.indexOf("postFrameCallback(")
        val function = text.substring(text.lastIndexOf("fun ", at), at)
        assertTrue("postFrameCallback sin consultar el planificador", function.contains("scheduler.wantsFrame()"))

        assertEquals(listOf(CAR_SCENE), filesContaining(root, "createAsset("))
        assertEquals("$CAR_SCENE: createAsset(", 1, count(text, "createAsset("))
        val raws = sources(root).flatMap { file ->
            Regex("""openRawResource\(([^)]*)\)""").findAll(file.readText(Charsets.UTF_8)).map { it.groupValues[1] }.toList()
        }
        assertEquals(listOf(CAR_MODEL_RES), raws)
        for (pattern in listOf("createInstancedAsset", "FileInputStream") + listOf("assets.open", "Uri")) {
            assertTrue("$CAR_SCENE contiene $pattern", !text.contains(pattern))
        }
        assertEquals(listOf("File(context.noBackupFilesDir, \"car3d_pending\")"), FILE_CALL.findAll(text).map { callsOf(text.substring(it.range.first), "File(").first() }.toList())
        assertEquals("$CAR_SCENE: File(", 1, FILE_CALL.findAll(text).count())
    }

    /**
     * CA29 de #27 (S13): la marca de arranque es un fichero vacío: solo se crea, se consulta y se borra. Fuera de
     * CarScene.kt, ningún fichero de `ui/` crea ni escribe ficheros. `File(` con límite de palabra: `importFromFile(` no cuenta.
     */
    @Test
    fun carSceneGuardOnlyMarks() {
        val root = javaRoot()
        val text = read(root, CAR_SCENE)
        val start = text.indexOf("internal object CarSceneGuard")
        assertTrue("$CAR_SCENE sin CarSceneGuard", start >= 0)
        val guard = text.substring(start, text.indexOf("\n}\n", start))
        val fileOps = Regex("""\.(\w+)\(""").findAll(guard).map { it.groupValues[1] }
            .filter { it in setOf("createNewFile", "exists", "delete") || it.startsWith("write") || it.startsWith("read") || it.endsWith("Stream") }
            .toSet()
        assertEquals(setOf("createNewFile", "exists", "delete"), fileOps)
        for (pattern in listOf("writeText", "writeBytes") + listOf("outputStream", "FileOutputStream")) {
            assertTrue("$CAR_SCENE contiene $pattern", !text.contains(pattern))
        }
        val ui = File(root, UI)
        val outside = sources(ui).filter { it.name != "CarScene.kt" }.flatMap { file ->
            val content = file.readText(Charsets.UTF_8)
            val hits = listOf("createNewFile", "writeText") + listOf("writeBytes", "outputStream")
            hits.filter { content.contains(it) }.map { "${file.name}: $it" } +
                (if (FILE_CALL.containsMatchIn(content)) listOf("${file.name}: File(") else emptyList())
        }
        assertEquals(emptyList<String>(), outside)
    }

    /**
     * CA23 de #27: los `catch` de CarScene.kt son de los fallos de arranque del motor (más el `IOException` de crear la
     * marca, ajuste de #27) y no usan la excepción.
     */
    @Test
    fun carSceneCatchesInitFailures() {
        val text = read(javaRoot(), CAR_SCENE)
        val caught = Regex("""catch \((\w+): (\w+)\)""").findAll(text).map { it.groupValues[2] }.toList()
        assertTrue("$CAR_SCENE sin catch", caught.isNotEmpty())
        assertEquals(count(text, "catch ("), caught.size)
        val allowed = setOf("UnsatisfiedLinkError", "IllegalStateException") + setOf("RuntimeException", "IOException")
        assertEquals(emptyList<String>(), caught.filterNot { it in allowed })
        assertTrue("$CAR_SCENE sin UnsatisfiedLinkError", "UnsatisfiedLinkError" in caught)
        // S19: IOException solo dentro de CarSceneGuard (crear la marca), en ningún otro sitio del fichero.
        val guardStart = text.indexOf("internal object CarSceneGuard")
        assertTrue("$CAR_SCENE sin CarSceneGuard", guardStart >= 0)
        val guardEnd = text.indexOf("\n}\n", guardStart)
        val ioCatches = Regex("""catch \(\w+: IOException\)""").findAll(text).map { it.range.first }.toList()
        for (at in ioCatches) assertTrue("$CAR_SCENE: IOException fuera de CarSceneGuard", at in guardStart..guardEnd)
        for (leak in listOf("e.message", "e.toString", "printStackTrace", "throw e", "Log.") + listOf("e.cause", "(e)")) {
            assertTrue("$CAR_SCENE usa la excepción: $leak", !text.contains(leak))
        }
    }

    /**
     * Revisión de #27 (hallazgo 1): en CarScene.kt la marca de arranque solo se borra después de que el driver haya
     * ejecutado lo enviado. La última sentencia de código antes de cada `CarSceneGuard.clear(` es `engine.flushAndWait()`
     * (primer frame) o `engine.destroy()` (cierre del motor, que también espera al driver).
     */
    @Test
    fun carSceneMarkClearedAfterDriver() {
        val lines = read(javaRoot(), CAR_SCENE).lines()
        val clears = lines.withIndex().filter { it.value.contains("CarSceneGuard.clear(") }
        assertEquals("$CAR_SCENE: CarSceneGuard.clear(", 2, clears.size)
        val previous = clears.map { (index, _) ->
            lines.subList(0, index).map { it.trim() }.last { it.isNotEmpty() && !it.startsWith("//") }
        }
        assertEquals(setOf("engine.flushAndWait()", "engine.destroy()"), previous.toSet())
        val ui = File(javaRoot(), UI)
        assertEquals(listOf("home/CarScene.kt", "home/SettingsScreen.kt"), filesContaining(ui, "CarSceneGuard.clear("))
    }

    /**
     * CA6 de #10: cada `Builder` y cada `ToneMapper` de Filament se guarda en `nativeOwners` al crearlo, y la lista llega al
     * `CarRenderer`. Sin otra referencia, el recolector podría finalizarlos durante un `build()` y el motor leería memoria
     * nativa ya liberada.
     */
    @Test
    fun nativeOwnersRetained() {
        val text = code(read(javaRoot(), CAR_SCENE))
        val created = Regex("""\w+\.Builder\([^)]*\)|ToneMapper\.\w+\(\)""").findAll(text).toList()
        assertTrue("$CAR_SCENE: objetos nativos encontrados: ${created.size}", created.size >= 6)
        val loose = created.filterNot { text.startsWith(".also { nativeOwners += it }", it.range.last + 1) }.map { it.value }
        assertEquals("$CAR_SCENE: sin retener en nativeOwners", emptyList<String>(), loose)

        val renderers = Regex("""(?<!class )\bCarRenderer\(""").findAll(text)
            .map { callsOf(text.substring(it.range.first), "CarRenderer(").first() }.toList()
        assertTrue("$CAR_SCENE no crea CarRenderer", renderers.isNotEmpty())
        assertTrue("$CAR_SCENE: CarRenderer sin nativeOwners", renderers.all { Regex("""\bnativeOwners\b""").containsMatchIn(it) })
    }

    /**
     * CA11 de #30 (S4, S7): el entorno del coche sale de `CarEnvironment`, sin ficheros ni decodificadores, y se crea una
     * sola vez, dentro de `build(`, con la marca de arranque puesta.
     */
    @Test
    fun carSceneEnvironmentIsProcedural() {
        val root = javaRoot()
        val text = read(root, CAR_SCENE)
        for (once in listOf("Texture.Builder()", ".setImage(") + ".reflections(") {
            assertEquals("$CAR_SCENE: $once", 1, count(text, once))
        }
        val start = text.indexOf("fun build(")
        assertTrue("$CAR_SCENE sin build(", start >= 0)
        val end = text.indexOf("\n        }\n", start)
        for (inside in listOf("Texture.Builder()", ".setImage(") + ".reflections(") {
            assertTrue("$CAR_SCENE: $inside fuera de build(", text.indexOf(inside) in start..end)
        }
        val upload = text.indexOf(".setImage(")
        val loop = text.lastIndexOf("for (level in", upload)
        assertTrue("$CAR_SCENE: .setImage( fuera del bucle de niveles", loop in start..upload)
        assertTrue("$CAR_SCENE: la textura no sale de CarEnvironment", text.substring(loop, upload).contains("CarEnvironment.faces("))
        val forbidden = listOf("Skybox", "KTX") + listOf("decodeStream", "BitmapFactory") + listOf("Bitmap", "setExternalImage") +
            listOf("importTexture", "Stream(")
        assertEquals(emptyList<String>(), forbidden.filter { it in text }.map { "$CAR_SCENE: $it" })

        val environment = read(root, "$UI/home/CarEnvironment.kt")
        val imports = environment.lines().filter { it.startsWith("import ") }
        assertTrue("CarEnvironment.kt sin imports", imports.isNotEmpty())
        assertEquals(emptyList<String>(), imports.filterNot { it.startsWith("import kotlin.math.") })
        assertTrue("CarEnvironment.kt: android.", !environment.contains("android."))
    }

    /**
     * CA23 de #30 (S20): sin lectura el coche se ve normal, y lo único que avisa es el rótulo. Tiene que pintarse justo antes
     * del coche, y el coche solo cuenta como leído si hay lectura.
     */
    @Test
    fun unreadCarHasNotice() {
        val home = File(javaRoot(), "$UI/home")
        val dashboard = code(read(home, "DashboardScreen.kt"))
        val notice = "DashboardFormat.carNotice(current)?.let { EmptyState(it) }"
        assertEquals("DashboardScreen.kt: rótulo del coche", 1, count(dashboard, notice))
        val car = dashboard.indexOf("CarView(")
        val before = dashboard.substring(0, maxOf(car, 0)).trimEnd()
        assertTrue("DashboardScreen.kt: el rótulo no va justo antes de CarView(", before.endsWith(notice))

        val view = code(read(home, "CarView.kt"))
        assertEquals("CarView.kt: CarSceneModel.looks(", 1, count(view, "CarSceneModel.looks("))
        val call = callsOf(view, "CarSceneModel.looks(").single()
        assertTrue("CarView.kt: hasReading", call.contains("hasReading = readingKey != null"))
        assertTrue("CarView.kt: looks sin pasar por hasReading", !view.contains("CarSceneModel.look("))
    }

    /** El código sin los comentarios de línea ni los de bloque. */
    private fun code(text: String): String =
        text.replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("""(?m)^\s*//.*$"""), "")

    /** CA26 de #27 (S5): `res/` solo con los directorios permitidos; `raw/` solo el modelo y `font/` solo la fuente. */
    @Test
    fun resDirsAreClosed() {
        val res = File(mainDir(), "res")
        val dirs = res.listFiles { f -> f.isDirectory }.orEmpty().map { it.name }.toSet()
        val allowed = setOf("drawable", "mipmap-anydpi", "values") + setOf("values-night", "xml") + setOf("font", "raw")
        assertEquals(emptySet<String>(), dirs - allowed)
        assertEquals(listOf("car_v1.glb"), File(res, "raw").list().orEmpty().sorted())
        assertEquals(listOf("outfit_variable.ttf"), File(res, "font").list().orEmpty().sorted())
    }

    /**
     * CA5 de #10 (S9): los únicos assets son los textos de licencia, y solo se abren desde LicensesScreen.kt por el
     * catálogo. Los textos llevan direcciones web, por eso no están en `res/` ([noBrowser]).
     */
    @Test
    fun assetsAreClosed() {
        val assets = File(mainDir(), "assets")
        assertEquals(listOf("licenses"), assets.list().orEmpty().sorted())
        val files = File(assets, "licenses").listFiles().orEmpty()
        assertTrue("assets/licenses está vacío", files.isNotEmpty())
        assertEquals(emptyList<String>(), files.filterNot { it.isFile && it.extension == "txt" }.map { it.name })

        val root = javaRoot()
        assertEquals(listOf(LICENSES_SCREEN), filesContaining(root, "assets.open("))
        val screen = read(root, LICENSES_SCREEN)
        assertEquals("$LICENSES_SCREEN: assets.open(", 1, count(screen, "assets.open("))
        assertEquals("$LICENSES_SCREEN: ruta fuera del catálogo", 1, count(screen, "assets.open(LicenseCatalog.path("))
        for (pattern in listOf("openFd(", "openNonAssetFd(")) {
            assertEquals(pattern, emptyList<String>(), filesContaining(root, pattern))
        }
    }

    /** CA25 de #27: de Filament, solo los dos artefactos fijados; ninguna envoltura ni variante. */
    @Test
    fun onlyPinnedNativeDependencies() {
        val project = projectDir()
        val catalog = File(project, "gradle/libs.versions.toml").readText(Charsets.UTF_8)
        val filament = catalog.lines().filter { it.contains("com.google.android.filament") }
        val names = filament.map { Regex("""name\s*=\s*"([^"]+)"""").find(it)?.groupValues?.get(1) }
        assertEquals(listOf("filament-android", "gltfio-android"), names.sortedBy { it })
        for (line in filament) assertTrue("Filament sin version.ref fijada", line.contains("version.ref = \"filament\""))
        assertTrue("Versión de Filament", Regex("""(?m)^filament\s*=\s*"1\.82\.0"\s*$""").containsMatchIn(catalog))
        for (path in listOf("app/build.gradle.kts", "gradle/libs.versions.toml")) {
            val text = File(project, path).readText(Charsets.UTF_8)
            for (pattern in listOf("sceneview", "filament-utils") + listOf("-lite", "io.github.sceneview")) {
                assertTrue("$path: $pattern", !text.contains(pattern))
            }
            assertTrue("$path: fuel", !Regex("""\bfuel\b""").containsMatchIn(text))
        }
    }

    /** CA13 de #27 (S3): la fuente es un fichero local con la huella fijada; nada de fuentes descargables. */
    @Test
    fun fontIsPinnedLocal() {
        val font = File(mainDir(), "res/font/outfit_variable.ttf")
        assertTrue("No existe res/font/outfit_variable.ttf", font.isFile)
        val digest = MessageDigest.getInstance("SHA-256").digest(font.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals(FONT_SHA256, digest)

        val project = projectDir()
        val notices = File(project, "THIRD_PARTY_NOTICES.md").readText(Charsets.UTF_8)
        for (needle in listOf("outfit_variable.ttf", "OFL-1.1") + FONT_SHA256) {
            assertTrue("THIRD_PARTY_NOTICES.md sin $needle", notices.contains(needle))
        }
        for (path in listOf("app/build.gradle.kts", "gradle/libs.versions.toml")) {
            val text = File(project, path).readText(Charsets.UTF_8)
            for (pattern in listOf("ui-text-google-fonts", "GoogleFont")) assertTrue("$path: $pattern", !text.contains(pattern))
        }
        assertEquals(emptyList<String>(), filesContaining(File(javaRoot(), UI), "GoogleFont"))
    }

    /**
     * CA1 de #29 (causa raíz del texto negro de Q-T27): una superficie con `containerColor` propio declara también su
     * `contentColor`. Con un fondo que no está en el esquema (transparente o translúcido), `contentColorFor` no encuentra
     * pareja y el texto hereda el `LocalContentColor` de fuera. El nombre va con límite por la izquierda: `GlassCard(` no
     * cuenta como `Card(`. Hueco conocido: un `Surface(color = …)` sin `containerColor` no se mira (lo cubre la red de
     * [themeProvidesContentColor]).
     */
    @Test
    fun surfacesDeclareContentColor() {
        val ui = File(javaRoot(), UI)
        // Nunca tres nombres alfanuméricos seguidos: la regla kia-fingerprint-triplet de gitleaks los marcaría.
        val names = listOf("Scaffold", "Card") + listOf("OutlinedCard", "ElevatedCard") + listOf("Surface", "NavigationBar")
        var withContainer = 0
        val hits = sources(ui).flatMap { file ->
            val text = file.readText(Charsets.UTF_8)
            val path = file.relativeTo(ui).invariantSeparatorsPath
            names.flatMap { name ->
                Regex("""(?<![A-Za-z0-9_])$name\(""").findAll(text)
                    .map { callsOf(text.substring(it.range.first), "$name(").first() }
                    .filter { "containerColor" in it }
                    .onEach { withContainer++ }
                    .filter { "contentColor" !in it }
                    .map { "$path: $name(" }
                    .toList()
            }
        }
        assertEquals(emptyList<String>(), hits)
        // Que la regla no pase en vacío: hoy hay cuatro superficies con fondo propio (Scaffold, la tarjeta de cristal, la
        // barra inferior y la fila de vehículo).
        assertTrue("surfacesDeclareContentColor no encuentra superficies", withContainer >= 4)
    }

    /** CA2 de #29: el tema fija el color de contenido por defecto; ningún texto hereda el negro de Compose. */
    @Test
    fun themeProvidesContentColor() {
        val theme = read(File(javaRoot(), UI), "theme/Theme.kt")
        assertTrue("theme/Theme.kt sin LocalContentColor provides", theme.contains("LocalContentColor provides"))
    }

    /**
     * CA12 de #36 (S3): los nombres de campo recibidos describen el equipamiento del coche. Lista blanca: el dato solo se
     * lee en su pantalla, y el tipo solo se nombra ahí y en su formateador.
     */
    @Test
    fun unusedFieldsOnlyInTheirScreen() {
        val root = javaRoot()
        val files = sources(File(root, UI)).associate { it.relativeTo(root).invariantSeparatorsPath to it.readText(Charsets.UTF_8) }
        assertTrue("$UNUSED_SCREEN no lee el dato", Regex("""\bunusedFields\b""").containsMatchIn(files.getValue(UNUSED_SCREEN)))
        assertEquals(emptyList<String>(), unusedFieldsOutside(files))

        // Que la regla detecta: el dato o el tipo en otra pantalla, y el dato en el formateador.
        val other = "$UI/home/StatusScreen.kt"
        assertEquals(listOf("$other: unusedFields"), unusedFieldsOutside(files + (other to "Text(view.status.unusedFields.toString())")))
        assertEquals(listOf("$other: UnusedFields"), unusedFieldsOutside(files + (other to "fun show(fields: UnusedFields)")))
        assertEquals(listOf("$UNUSED_FORMAT: unusedFields"), unusedFieldsOutside(files + (UNUSED_FORMAT to "status.unusedFields")))
    }

    private fun unusedFieldsOutside(files: Map<String, String>): List<String> {
        val allowed = mapOf("unusedFields" to setOf(UNUSED_SCREEN), "UnusedFields" to setOf(UNUSED_SCREEN, UNUSED_FORMAT))
        return allowed.flatMap { (name, places) ->
            val word = Regex("""\b$name\b""")
            files.filter { (path, text) -> path !in places && word.containsMatchIn(text) }.map { "${it.key}: $name" }
        }
    }

    /**
     * CA12 de #36: ni los nombres de campo ni la vista en crudo se pueden seleccionar, copiar ni compartir; desde #38,
     * tampoco lo guardado en el móvil.
     */
    @Test
    fun fieldNamesCannotLeave() {
        val root = javaRoot()
        for (path in listOf(UNUSED_SCREEN, RAW_SCREEN) + listOf(HISTORY_SCREEN, HISTORY_CARDS)) {
            assertEquals(path, emptyList<String>(), waysOut(read(root, path)))
        }

        // Que la regla detecta cada vía.
        val bad = listOf("SelectionContainer { Text(name) }", "LocalClipboardManager.current") +
            listOf("ClipData.newPlainText(a, b)", "BasicTextField(state)")
        for (line in bad) assertEquals(line, 1, waysOut(line).size)
    }

    private fun waysOut(text: String): List<String> =
        (listOf("SelectionContainer", "Clipboard") + listOf("ClipData", "TextField")).filter { it in text }

    /** CA11 de #29: ningún color literal en `ui/` fuera de `ui/theme/`; los colores salen de la paleta. */
    @Test
    fun noHardcodedColorsOutsideTheme() {
        val ui = File(javaRoot(), UI)
        val forbidden = listOf("Color(0x", "Color.Black") + listOf("Color.White", "Color.Gray") +
            listOf("Color.DarkGray", "Color.LightGray")
        val hits = sources(ui).filterNot { it.relativeTo(ui).invariantSeparatorsPath.startsWith("theme/") }.flatMap { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.filter { it in text }.map { "${file.relativeTo(ui).invariantSeparatorsPath}: $it" }
        }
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

    private fun projectDir(): File = mainDir().parentFile?.parentFile?.parentFile
        ?: throw AssertionError("No se encuentra la raíz del proyecto desde $PROPERTY")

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
        const val CAR_SCENE = "$UI/home/CarScene.kt"
        const val LICENSES_SCREEN = "$UI/home/LicensesScreen.kt"
        const val UNUSED_SCREEN = "$UI/home/UnusedFieldsScreen.kt"
        const val UNUSED_FORMAT = "$UI/home/UnusedFieldsFormat.kt"
        const val RAW_SCREEN = "$UI/home/RawJsonScreen.kt"
        const val HISTORY_SCREEN = "$UI/home/HistoryScreen.kt"
        const val HISTORY_CARDS = "$UI/home/HistoryCards.kt"
        const val CAR_MODEL_RES = "R.raw.car_v1"
        const val FONT_SHA256 = "fc7287273e66929776e2ba54f144fe699080bec29f61bf649d70d871468aeade"

        /** Únicos ficheros de `ui/` con animaciones (#27): Inicio. */
        val ANIMATED_FILES = setOf("home/DashboardScreen.kt", "home/Gauges.kt") + "home/CarView.kt"

        /** `File(` como llamada, no como sufijo de otro nombre (`importFromFile(`). */
        val FILE_CALL = Regex("""(?<![A-Za-z0-9_])File\(""")

        /** Declaraciones de espacio de nombres de Android (`xmlns:android="http://schemas.android.com/…"`). */
        val XMLNS = Regex("""xmlns:[A-Za-z0-9_]+="http://schemas\.android\.com/[^"]*"""")
    }
}
