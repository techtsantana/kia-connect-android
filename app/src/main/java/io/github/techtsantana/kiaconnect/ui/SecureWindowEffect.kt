package io.github.techtsantana.kiaconnect.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect

/**
 * Pone o quita `FLAG_SECURE` en la ventana de la Activity según [enabled] (#8, S6). Es el ÚNICO sitio de `src/main`
 * que nombra la marca y solo lo llama KiaConnectRoot (UiRulesTest.secureWindowIsCentral): la decisión es de
 * `AppViewModel` (`Screen.secureWindow`), así que no depende del orden de los efectos de cada pantalla.
 *
 * `SideEffect` corre al aplicar cada composición, antes de dibujar ese fotograma; solo toca la ventana si cambia.
 */
@Composable
fun SecureWindowEffect(enabled: Boolean) {
    val window = LocalActivity.current?.window
    SideEffect {
        if (window == null) return@SideEffect
        val secure = (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (enabled && !secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else if (!enabled && secure) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
