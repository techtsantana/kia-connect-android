package io.github.techtsantana.kiaconnect.core.api

import java.io.File

/**
 * Lee las fixtures de `app/src/test/resources/fixtures/` a partir de la propiedad de sistema
 * `kia.fixturesDir`, que fija `app/build.gradle.kts`. Los mensajes de fallo nunca llevan la ruta
 * absoluta: los informes de CI son públicos.
 */
internal object Fixtures {

    const val PROPERTY = "kia.fixturesDir"

    fun dir(): File {
        val path = System.getProperty(PROPERTY)
            ?: throw AssertionError("Falta la propiedad de sistema $PROPERTY (la fija app/build.gradle.kts)")
        val dir = File(path)
        if (!dir.isDirectory) throw AssertionError("El directorio de $PROPERTY no existe")
        return dir
    }

    fun read(name: String): String {
        val file = File(dir(), name)
        if (!file.isFile) throw AssertionError("No existe la fixture $name")
        return file.readText(Charsets.UTF_8)
    }
}
