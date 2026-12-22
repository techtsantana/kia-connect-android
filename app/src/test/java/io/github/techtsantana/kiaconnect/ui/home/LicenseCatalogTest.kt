package io.github.techtsantana.kiaconnect.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * CA2 y CA3 de #10: los textos de licencia de la app, los de THIRD_PARTY_NOTICES.md y el catálogo dicen lo mismo, y cada
 * texto es el de su fuente (huella fijada). Al cambiar un texto se vuelve a la fuente, no a la copia. Los mensajes dan
 * ficheros, no el texto.
 */
class LicenseCatalogTest {

    @Test
    fun textsMatchNotices() {
        val blocks = fencedBlocks(notices())
        assertTrue("THIRD_PARTY_NOTICES.md sin bloques de texto", blocks.isNotEmpty())
        val texts = assets().filter { it.name != APP_LICENSE }.associate { it.name to normalized(it.readText(Charsets.UTF_8)) }

        assertEquals("Textos sin bloque en los avisos", emptyList<String>(), texts.filter { it.value !in blocks }.keys.sorted())
        val extra = blocks.withIndex().filter { it.value !in texts.values }.map { "bloque ${it.index + 1}" }
        assertEquals("Bloques de los avisos sin fichero", emptyList<String>(), extra)
        assertEquals("Bloques repetidos en los avisos", blocks.toSet().size, blocks.size)
    }

    @Test
    fun appLicenseMatchesRepo() {
        val asset = File(licensesDir(), APP_LICENSE)
        assertTrue("No existe $APP_LICENSE", asset.isFile)
        val same = normalized(File(projectDir(), "LICENSE").readText(Charsets.UTF_8)) == normalized(asset.readText(Charsets.UTF_8))
        assertTrue("$APP_LICENSE no es igual a LICENSE", same)
    }

    @Test
    fun componentsMatchNotices() {
        val lines = notices().lines()
        val start = lines.indexOf("## Componentes")
        assertTrue("THIRD_PARTY_NOTICES.md sin «## Componentes»", start >= 0)
        val table = lines.drop(start + 1).dropWhile { !it.startsWith("|") }.takeWhile { it.startsWith("|") }
        val rows = table.drop(2).map { row ->
            val cells = row.trim().trim('|').split("|").map { it.trim() }
            assertEquals("Columnas de la tabla «Componentes»", 3, cells.size)
            LicenseEntry(cells[0], cells[1], cells[2].trim('`'))
        }
        assertTrue("Tabla «Componentes» vacía", rows.isNotEmpty())
        assertEquals(rows, LicenseCatalog.entries)
    }

    @Test
    fun assetsArePinned() {
        val notices = notices()
        val actual = assets().associate { it.name to sha256(it.readText(Charsets.UTF_8).replace("\r\n", "\n")) }
        assertEquals(PINNED.toSortedMap(), actual.toSortedMap())
        val missing = PINNED.filter { it.value !in notices }.keys.sorted()
        assertEquals("Huellas que faltan en THIRD_PARTY_NOTICES.md", emptyList<String>(), missing)
    }

    @Test
    fun everyAssetIsUsed() {
        assertEquals(LicenseCatalog.entries.map { it.file }.toSortedSet(), assets().map { it.name }.toSortedSet())
        for (entry in LicenseCatalog.entries) {
            assertEquals("licenses/${entry.file}", LicenseCatalog.path(entry))
        }
    }

    @Test
    fun releaseModulesHaveComponent() {
        val file = File(projectDir(), MODULES)
        assertTrue("No existe $MODULES", file.isFile)
        val rows = file.readText(Charsets.UTF_8).lines().filter { it.isNotEmpty() }.map { it.split("\t") }
        assertTrue("$MODULES está vacío", rows.isNotEmpty())
        val malformed = rows.withIndex().filter { it.value.size != 2 }.map { "línea ${it.index + 1}" }
        assertEquals("$MODULES: líneas sin dos columnas", emptyList<String>(), malformed)
        val components = LicenseCatalog.entries.map { it.component }.toSet()
        val unknown = rows.filter { it[1] !in components }.map { "${it[0]}: ${it[1]}" }
        assertEquals("$MODULES: componentes que no están en el catálogo", emptyList<String>(), unknown)
    }

    @Test
    fun paragraphsKeepAllText() {
        assertEquals(listOf("uno\n  dos", "tres"), LicenseCatalog.paragraphs("\n\nuno\n  dos\n \n\n\ntres\n"))
        assertEquals(listOf("uno", "dos"), LicenseCatalog.paragraphs("uno\r\n\r\ndos\r\n"))
        assertEquals(emptyList<String>(), LicenseCatalog.paragraphs("\n \n"))
        val files = assets()
        assertTrue("No hay textos en assets/licenses", files.isNotEmpty())
        for (file in files) {
            val text = file.readText(Charsets.UTF_8)
            val paragraphs = LicenseCatalog.paragraphs(text)
            assertTrue("${file.name}: párrafo vacío", paragraphs.none { it.isBlank() })
            val kept = paragraphs.flatMap { it.lines() }
            assertTrue("${file.name}: se pierde texto", kept == text.lines().filter { it.isNotBlank() })
        }
    }

    /** El contenido de los bloques cercados con tres acentos graves. */
    private fun fencedBlocks(markdown: String): List<String> {
        val blocks = mutableListOf<String>()
        var current: MutableList<String>? = null
        for (line in markdown.lines()) {
            val open = current
            when {
                line.startsWith(FENCE) && open == null -> current = mutableListOf()
                line.startsWith(FENCE) && open != null -> {
                    blocks += normalized(open.joinToString("\n"))
                    current = null
                }
                open != null -> open += line
            }
        }
        assertTrue("THIRD_PARTY_NOTICES.md: bloque sin cerrar", current == null)
        return blocks
    }

    /** Sin CRLF ni espacios al final de cada línea ni del texto. */
    private fun normalized(text: String): String = text.lines().joinToString("\n") { it.trimEnd() }.trimEnd()

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun assets(): List<File> = licensesDir().listFiles().orEmpty().sortedBy { it.name }

    private fun licensesDir(): File = File(mainDir(), "assets/licenses")

    private fun notices(): String = File(projectDir(), "THIRD_PARTY_NOTICES.md").readText(Charsets.UTF_8).replace("\r\n", "\n")

    private fun projectDir(): File = mainDir().parentFile?.parentFile?.parentFile
        ?: throw AssertionError("No se encuentra la raíz del proyecto desde kia.mainDir")

    private fun mainDir(): File = File(
        System.getProperty("kia.mainDir")
            ?: throw AssertionError("Falta la propiedad de sistema kia.mainDir (la fija app/build.gradle.kts)"),
    )

    private companion object {
        const val APP_LICENSE = "app-mit.txt"
        const val MODULES = ".github/release-modules.txt"
        const val FENCE = "```"

        /** SHA-256 de cada texto, calculado sobre su fuente (THIRD_PARTY_NOTICES.md, «Origen y huella de los textos»). */
        val PINNED = mapOf(
            "apache-2.0.txt" to
                "cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30",
            "app-mit.txt" to
                "130beac601f9d6145ecbf8422234cd31e5f4edf02845b39b17f8f8ae43a8f1b6",
            "boost-1.0.txt" to
                "8d8291caf1cee26d23acf3eb67c9f9a2d58f1c681b16a4fbe8cbfb9e3c0b5a9b",
            "filament-core-bsd.txt" to
                "b2ff53e7115b0cf7a8ba3506670443efaa3a478a7c4e2dfb92ee3eb10e506cec",
            "filament-core-mit.txt" to
                "efdd57392508c5ce84da8935229ef06001714338e6ea08de0f2e9f8e3b2699a9",
            "filament-libs-mit.txt" to
                "abd4ebb492f2fbf914e9d4a3dad091f8908ad109bb691c37d30c38c6441d26e5",
            "hyundai-kia-connect-api-mit.txt" to
                "e3d86673be79a3233029d67ed9ea62a2b8d2b510743df719475c39fcd5d93e0b",
            "kotlin-notices.txt" to
                "3aac14e7811dcb218f7cf4cfe3406ef54a3181c58140536cb8e0dce9b3b44120",
            "libwebp-bsd.txt" to
                "539a3056e91045310d356cd26b91c4b2dddc08bab15f79426b7e0c83eff5c1df",
            "mikktspace-zlib.txt" to
                "9ae731b25215baa2b2d6047bf537fb2312f2003a6a05d3d4552010455b1e9fb0",
            "outfit-ofl-1.1.txt" to
                "c676351bf8576b9aba743cd5eaa8c0e7ee0d51f805d720447b4df4ddb6a2e416",
            "protobuf-bsd.txt" to
                "79be5e7cc8614583cdb15e4f5230887325677439a4c26c57994e64cb05c62519",
            "public-suffix-list-mpl-2.0.txt" to
                "9c920e78b180aa46898b9f0b15dd01ffc65798d5bae6d7b219483f6d6502cfea",
            "spirv-headers-mit.txt" to
                "96edbe52ad48e33f07bf4a492a6a7a265a9ec89f044b8651d6115d4d1ff1a74b",
            "stb.txt" to
                "296bf9398cd1c82620d19cd623db6b880e31a266df7183141d49e486fc30c8da",
            "threetenbp-bsd.txt" to
                "d1bc53b493a3ab387b42717ed5c4b1976a5048996f81154278100bff86d39331",
            "unicode-3.0.txt" to
                "b4c0ae8ef04f7059f96ce5bbe0467f9fe6f6d81bbe13517701dfeb961fb4d0b6",
            "zstandard-bsd.txt" to
                "7055266497633c9025b777c78eb7235af13922117480ed5c674677adc381c9d8",
        )
    }
}
