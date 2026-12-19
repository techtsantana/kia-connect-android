package io.github.techtsantana.kiaconnect.ui.profile

import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import io.github.techtsantana.kiaconnect.core.auth.SigningProfileParser
import java.io.IOException

/** Como mucho se leen 4 × MAX_CHARS bytes del fichero (el parser rechaza después lo que pase de MAX_CHARS). */
private const val MAX_FILE_BYTES = 4 * SigningProfileParser.MAX_CHARS

/**
 * Lee el fichero elegido con «Abrir fichero…» (SAF, sin permiso persistente). No es `suspend`: la pantalla la llama con
 * `Dispatchers.IO`. Captura `IOException` y cualquier `RuntimeException` (SecurityException, o lo que lance un
 * `ContentProvider` de terceros elegido en SAF; S-i2), sin guardarlas ni imprimirlas → null (UNREADABLE). Al no ser
 * `suspend`, capturar `RuntimeException` aquí no se traga ninguna cancelación de corrutinas.
 */
internal fun readUri(resolver: ContentResolver, uri: Uri): TextRead? = try {
    resolver.openInputStream(uri)?.use { BoundedTextReader.read(it, MAX_FILE_BYTES) }
} catch (e: IOException) {
    null
} catch (e: RuntimeException) {
    null
}

/**
 * El texto del primer elemento del portapapeles, sin convertir URIs ni intents en texto. Solo se llama desde el
 * `onClick` de «Pegar del portapapeles» (S2): nunca al componer ni al volver a la pantalla.
 */
internal fun clipboardText(context: Context): CharSequence? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).text
}

/** Borra el portapapeles (API 28+). En API 26-27 no se puede: false, y la pantalla pide al usuario que lo borre. */
internal fun clearClipboard(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
    clipboard.clearPrimaryClip()
    return true
}
