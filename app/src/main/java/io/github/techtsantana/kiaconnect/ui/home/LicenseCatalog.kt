package io.github.techtsantana.kiaconnect.ui.home

/** Un componente de la app, su licencia y el fichero de `assets/licenses/` con el texto. */
internal data class LicenseEntry(val component: String, val license: String, val file: String)

/** Esqueleto para las pruebas de #10: todavía sin entradas. */
internal object LicenseCatalog {
    const val DIR = "licenses"

    val entries: List<LicenseEntry> = emptyList()

    fun path(entry: LicenseEntry): String = "$DIR/${entry.file}"

    fun paragraphs(text: String): List<String> = listOf(text)
}
