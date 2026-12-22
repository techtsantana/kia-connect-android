package io.github.techtsantana.kiaconnect.ui.home

/** Un componente de la app, su licencia y el fichero de `assets/licenses/` con el texto. */
internal data class LicenseEntry(val component: String, val license: String, val file: String)

/**
 * Licencias de la app y de lo que lleva dentro (#10, ADR-0011). Kotlin puro, sin `android.*`. Son las filas de la tabla
 * «Componentes» de THIRD_PARTY_NOTICES.md, con el mismo orden y los mismos textos (LicenseCatalogTest): se editan a la vez.
 */
internal object LicenseCatalog {
    const val DIR = "licenses"

    val entries: List<LicenseEntry> = listOf(
        LicenseEntry("Lector KC (esta app)", "MIT", "app-mit.txt"),
        LicenseEntry("hyundai_kia_connect_api", "MIT", "hyundai-kia-connect-api-mit.txt"),
        LicenseEntry("AndroidX y Jetpack Compose", "Apache-2.0", "apache-2.0.txt"),
        LicenseEntry("Protobuf (dentro de DataStore)", "BSD-3-Clause", "protobuf-bsd.txt"),
        LicenseEntry("Kotlin y kotlinx", "Apache-2.0", "apache-2.0.txt"),
        LicenseEntry("Avisos de Kotlin y kotlinx", "NOTICE", "kotlin-notices.txt"),
        LicenseEntry("ThreeTen BP (dentro de Kotlin)", "BSD-3-Clause", "threetenbp-bsd.txt"),
        LicenseEntry("Boost (dentro de Kotlin)", "BSL-1.0", "boost-1.0.txt"),
        LicenseEntry("OkHttp y Okio", "Apache-2.0", "apache-2.0.txt"),
        LicenseEntry("Public Suffix List (dentro de OkHttp)", "MPL-2.0", "public-suffix-list-mpl-2.0.txt"),
        LicenseEntry("Datos de Unicode (dentro de OkHttp y Kotlin)", "Unicode-3.0", "unicode-3.0.txt"),
        LicenseEntry("JetBrains annotations, JSpecify y Guava", "Apache-2.0", "apache-2.0.txt"),
        LicenseEntry("Material Symbols", "Apache-2.0", "apache-2.0.txt"),
        LicenseEntry("Outfit", "OFL-1.1", "outfit-ofl-1.1.txt"),
        LicenseEntry("Filament", "Apache-2.0", "apache-2.0.txt"),
        LicenseEntry("Draco, Basis Universal y cabeceras de Vulkan (dentro de Filament)", "Apache-2.0", "apache-2.0.txt"),
        LicenseEntry(
            "cgltf, jsmn, meshoptimizer, robin-map, Vulkan Memory Allocator y SMOL-V (dentro de Filament)",
            "MIT",
            "filament-libs-mit.txt",
        ),
        LicenseEntry("FSR 1, GT7, gamut clipping y AgX (dentro de Filament)", "MIT", "filament-core-mit.txt"),
        LicenseEntry(
            "Snapdragon GSR, FXAA, trazado de rayos en pantalla e Imath (dentro de Filament)",
            "BSD",
            "filament-core-bsd.txt",
        ),
        LicenseEntry("SPIRV-Headers (dentro de Filament)", "MIT (Khronos)", "spirv-headers-mit.txt"),
        LicenseEntry("stb_image (dentro de Filament)", "Dominio público", "stb.txt"),
        LicenseEntry("libwebp (dentro de Filament)", "BSD-3-Clause", "libwebp-bsd.txt"),
        LicenseEntry("Zstandard (dentro de Filament)", "BSD-3-Clause", "zstandard-bsd.txt"),
        LicenseEntry("MikkTSpace (dentro de Filament)", "Zlib", "mikktspace-zlib.txt"),
    )

    /** La ruta dentro de `assets/`. */
    fun path(entry: LicenseEntry): String = "$DIR/${entry.file}"

    /** Los párrafos del texto, separados por líneas en blanco y sin elementos vacíos. Conserva la sangría. */
    fun paragraphs(text: String): List<String> {
        val paragraphs = mutableListOf<String>()
        val current = mutableListOf<String>()
        for (line in text.lines() + "") {
            if (line.isNotBlank()) {
                current += line
            } else if (current.isNotEmpty()) {
                paragraphs += current.joinToString("\n")
                current.clear()
            }
        }
        return paragraphs
    }
}
