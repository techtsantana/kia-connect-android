package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * CA23 de #6: sin tráfico en claro, solo las anclas del sistema, sin `debug-overrides` ni `domain-config`, y el
 * manifiesto apunta al fichero. Lee `src/main` con la propiedad de sistema `kia.mainDir`.
 */
class NetworkSecurityConfigTest {

    @Test
    fun cleartextOffSystemAnchorsOnly() {
        val config = parse(File(mainDir(), "res/xml/network_security_config.xml"))

        val base = elements(config, "base-config").single()
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        val certificates = elements(config, "certificates")
        assertEquals(1, certificates.size)
        assertEquals("system", certificates.single().getAttribute("src"))
        assertEquals(1, elements(config, "trust-anchors").size)
        assertEquals(0, elements(config, "debug-overrides").size)
        assertEquals(0, elements(config, "domain-config").size)
        assertEquals(0, elements(config, "pin-set").size)
    }

    @Test
    fun manifestReferencesConfig() {
        val manifest = parse(File(mainDir(), "AndroidManifest.xml"))
        val application = elements(manifest, "application").single()

        assertEquals("@xml/network_security_config", application.getAttributeNS(ANDROID_NS, "networkSecurityConfig"))
        assertTrue(application.getAttributeNS(ANDROID_NS, "usesCleartextTraffic") != "true")
    }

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
