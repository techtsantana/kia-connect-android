package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Fija que el almacén cifrado (`files/datastore/…`, bajo `root`) no sale del móvil por copia de
 * seguridad ni por transferencia, y que el manifiesto solo pide INTERNET (CA14 de #4, CA23 de #6). Lee los XML de
 * `src/main` con la propiedad de sistema `kia.mainDir` (`app/build.gradle.kts`).
 */
class BackupRulesTest {

    @Test
    fun backupIsDisabled() {
        val application = elements(manifest(), "application").single()

        assertEquals("false", application.getAttributeNS(ANDROID_NS, "allowBackup"))
        assertEquals("@xml/data_extraction_rules", application.getAttributeNS(ANDROID_NS, "dataExtractionRules"))
        assertEquals("@xml/backup_rules", application.getAttributeNS(ANDROID_NS, "fullBackupContent"))
    }

    @Test
    fun extractionRulesExcludeRoot() {
        val extraction = parse(File(mainDir(), "res/xml/data_extraction_rules.xml"))
        for (section in listOf("cloud-backup", "device-transfer")) {
            val sections = elements(extraction, section)
            assertEquals(section, 1, sections.size)
            assertTrue("$section no excluye root", excludesRoot(sections.single()))
        }

        val backup = parse(File(mainDir(), "res/xml/backup_rules.xml"))
        assertTrue("backup_rules no excluye root", excludesRoot(backup.documentElement))
    }

    @Test
    fun onlyInternetPermission() {
        val document = manifest()

        val permissions = elements(document, "uses-permission").map { it.getAttributeNS(ANDROID_NS, "name") }
        assertEquals(listOf("android.permission.INTERNET"), permissions)
        assertEquals(0, elements(document, "uses-permission-sdk-23").size)

        val application = elements(document, "application").single()
        assertEquals(".KiaConnectApp", application.getAttributeNS(ANDROID_NS, "name"))
        assertEquals("@xml/network_security_config", application.getAttributeNS(ANDROID_NS, "networkSecurityConfig"))
        assertTrue(application.getAttributeNS(ANDROID_NS, "usesCleartextTraffic") != "true")
    }

    private fun excludesRoot(parent: Element): Boolean {
        val excludes = parent.getElementsByTagName("exclude")
        return (0 until excludes.length).map { excludes.item(it) as Element }
            .any { it.getAttribute("domain") == "root" && it.getAttribute("path") == "." }
    }

    private fun manifest(): Document = parse(File(mainDir(), "AndroidManifest.xml"))

    private fun elements(document: Document, tag: String): List<Element> {
        val nodes = document.getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun parse(file: File): Document {
        if (!file.isFile) throw AssertionError("No existe ${file.name} bajo $PROPERTY")
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        return factory.newDocumentBuilder().parse(file)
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
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
