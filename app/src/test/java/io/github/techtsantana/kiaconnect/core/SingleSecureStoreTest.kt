package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * CA25 de #6 (pendiente 1 de ADR-0003): en `src/main` solo `AppContainer.kt` llama a la fábrica del almacén, así
 * que hay una sola instancia de SecureStore por proceso. Los mensajes dan rutas, nunca contenido.
 */
class SingleSecureStoreTest {

    @Test
    fun onlyAppContainerCreatesTheStore() {
        val root = javaRoot()
        val call = "SecureStoreFactory" + ".create("

        val callers = root.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java") }
            .filter { file -> file.readText(Charsets.UTF_8).contains(call) }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .toList()

        assertEquals(listOf("io/github/techtsantana/kiaconnect/AppContainer.kt"), callers)
        val appContainer = File(root, "io/github/techtsantana/kiaconnect/AppContainer.kt").readText(Charsets.UTF_8)
        assertEquals(1, appContainer.split(call).size - 1)
    }

    private fun javaRoot(): File {
        val path = System.getProperty(PROPERTY)
            ?: throw AssertionError("Falta la propiedad de sistema $PROPERTY (la fija app/build.gradle.kts)")
        val dir = File(path, "java")
        if (!dir.isDirectory) throw AssertionError("El directorio java de $PROPERTY no existe")
        return dir
    }

    private companion object {
        const val PROPERTY = "kia.mainDir"
    }
}
