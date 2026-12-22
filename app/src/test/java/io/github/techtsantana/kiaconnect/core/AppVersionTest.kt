package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** CA1 de #10: `versionCode` sale de `versionName` (ADR-0011). Lee `app/build.gradle.kts`: Gradle no lo comprueba. */
class AppVersionTest {

    /** MAYOR × 10000 + MENOR × 100 + PARCHE, con MENOR y PARCHE de 0 a 99, y sin sufijo. */
    @Test
    fun versionCodeFollowsVersionName() {
        val build = buildFile()
        val name = Regex("""(?m)^\s*versionName\s*=\s*"([^"]*)"""").findAll(build).map { it.groupValues[1] }.toList()
        val code = Regex("""(?m)^\s*versionCode\s*=\s*(\d+)\s*$""").findAll(build).map { it.groupValues[1].toInt() }.toList()
        assertEquals("versionName en app/build.gradle.kts", 1, name.size)
        assertEquals("versionCode en app/build.gradle.kts", 1, code.size)

        val parts = Regex("""(\d+)\.(\d{1,2})\.(\d{1,2})""").matchEntire(name.single())
        assertTrue("versionName no es X.Y.Z: ${name.single()}", parts != null)
        val (major, minor, patch) = parts!!.destructured
        assertEquals("versionCode de ${name.single()}", major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt(), code.single())
    }

    private fun buildFile(): String {
        val main = System.getProperty("kia.mainDir")
            ?: throw AssertionError("Falta la propiedad de sistema kia.mainDir (la fija app/build.gradle.kts)")
        val file = File(main).parentFile?.parentFile?.let { File(it, "build.gradle.kts") }
        if (file == null || !file.isFile) throw AssertionError("No se encuentra app/build.gradle.kts desde kia.mainDir")
        return file.readText(Charsets.UTF_8)
    }
}
