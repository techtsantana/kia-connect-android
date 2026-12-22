package io.github.techtsantana.kiaconnect.core

import io.github.techtsantana.kiaconnect.core.auth.ProfileField
import io.github.techtsantana.kiaconnect.data.net.KiaEuEndpoints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CA7 de #10: lo que lee cualquiera (README, documentación, notas de la versión, textos de la app y licencias) no nombra
 * los campos del perfil de firma ni los hosts de Kia. Los mensajes dan el fichero y el nombre del enum o del origen,
 * nunca el valor. Un fichero que todavía no existe no falla.
 */
class PublicDocsTest {

    @Test
    fun noProfileFields() {
        // `format` y `version` son palabras comunes.
        val fields = ProfileField.entries - setOf(ProfileField.FORMAT, ProfileField.VERSION)
        val hits = userFiles().flatMap { file ->
            val text = file.readText(Charsets.UTF_8)
            fields.filter { Regex("""\b${Regex.escape(it.jsonKey)}\b""").containsMatchIn(text) }
                .map { "${pathOf(file)}: ProfileField.${it.name}" }
        }
        assertEquals(emptyList<String>(), hits)
    }

    @Test
    fun noKiaHostsInDocs() {
        val hosts = mapOf(
            "idpBase" to KiaEuEndpoints.PRODUCTION.idpBase.host,
            "cciBase" to KiaEuEndpoints.PRODUCTION.cciBase.host,
            "ccapiBase" to KiaEuEndpoints.PRODUCTION.ccapiBase.host,
        )
        val docs = File(projectDir(), "docs").walkTopDown().filter { it.isFile }.toList()
        assertTrue("docs/ está vacío", docs.isNotEmpty())
        val roots = listOf("AGENTS.md", "THIRD_PARTY_NOTICES.md").map { File(projectDir(), it) }.filter { it.isFile }
        val hits = (userFiles() + roots + docs).distinct().flatMap { file ->
            val text = file.readText(Charsets.UTF_8)
            hosts.filter { text.contains(it.value, ignoreCase = true) }.map { "${pathOf(file)}: ${it.key}" }
        }
        assertEquals(emptyList<String>(), hits)
    }

    /** Los documentos para usuarios, los textos de la app y las licencias empaquetadas. */
    private fun userFiles(): List<File> {
        val project = projectDir()
        val named = listOf("README.md", "docs/desarrollo.md") + listOf("docs/publicar-version.md", STRINGS)
        val releases = File(project, "docs/releases").listFiles { f -> f.extension == "md" }.orEmpty()
        val adr = File(project, "docs/adr").listFiles { f -> f.name.startsWith("0011-") && f.extension == "md" }.orEmpty()
        val assets = File(project, "app/src/main/assets").walkTopDown().filter { it.isFile }
        val files = named.map { File(project, it) }.filter { it.isFile } + releases + adr + assets
        assertTrue("No se encuentra $STRINGS", files.any { pathOf(it) == STRINGS })
        return files
    }

    private fun pathOf(file: File): String = file.relativeTo(projectDir()).invariantSeparatorsPath

    private fun projectDir(): File {
        val main = System.getProperty("kia.mainDir")
            ?: throw AssertionError("Falta la propiedad de sistema kia.mainDir (la fija app/build.gradle.kts)")
        return File(main).parentFile?.parentFile?.parentFile
            ?: throw AssertionError("No se encuentra la raíz del proyecto desde kia.mainDir")
    }

    private companion object {
        const val STRINGS = "app/src/main/res/values/strings.xml"
    }
}
