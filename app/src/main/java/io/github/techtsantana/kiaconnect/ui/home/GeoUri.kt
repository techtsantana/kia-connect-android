package io.github.techtsantana.kiaconnect.ui.home

import java.util.Locale

/** La URI `geo:` de «Abrir en mapas» (#9). Kotlin puro: la usa MapsLauncher, que es el único que abre algo. */
object GeoUri {
    private const val MAX_LATITUDE = 90.0
    private const val MAX_LONGITUDE = 180.0

    /**
     * "geo:%.6f,%.6f?q=%.6f,%.6f" con `Locale.ROOT`; null si falta un valor, si no es finito o si está fuera de
     * [-90,90] / [-180,180]. Sin etiqueta: el nombre del coche no sale a la app de mapas.
     */
    fun of(latitude: Double?, longitude: Double?): String? {
        if (latitude == null || longitude == null) return null
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (latitude !in -MAX_LATITUDE..MAX_LATITUDE || longitude !in -MAX_LONGITUDE..MAX_LONGITUDE) return null
        return String.format(Locale.ROOT, "geo:%.6f,%.6f?q=%.6f,%.6f", latitude, longitude, latitude, longitude)
    }
}
