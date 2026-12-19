package io.github.techtsantana.kiaconnect.ui.home

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri

/**
 * «Abrir en mapas» (#9): la única excepción, con nombre y revisada, a UiRulesTest.noBrowser. La regla
 * UiRulesTest.mapsLauncherOnlyGeo fija este fichero: la URI la construye aquí GeoUri (los llamadores pasan coordenadas,
 * nunca una URI), es una vista `geo:` sin etiqueta y sin destinatario fijado, y se respeta la app de mapas
 * predeterminada del usuario. Sin consulta previa de apps: si no hay ninguna, se avisa.
 *
 * Al pulsar, la posición sale hacia la app de mapas que tenga registrado `geo:` (y esa app puede enviarla a su servicio):
 * lo dice el aviso de la pantalla. true si se abrió una app de mapas.
 */
fun openInMaps(activity: Activity, latitude: Double?, longitude: Double?): Boolean {
    val uri = GeoUri.of(latitude, longitude) ?: return false
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
    return try {
        activity.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
