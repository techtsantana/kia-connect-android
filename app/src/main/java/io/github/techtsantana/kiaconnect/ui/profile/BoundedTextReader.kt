package io.github.techtsantana.kiaconnect.ui.profile

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** Resultado de leer un fichero de texto acotado (#8). El texto no sale en `toString`. */
sealed interface TextRead {
    data class Ok(val text: String) : TextRead {
        override fun toString(): String = "Ok(<redactado>)"
    }

    data object TooLarge : TextRead

    data object NotText : TextRead
}

/** Lectura acotada del perfil de firma (#8), en Kotlin puro. */
object BoundedTextReader {
    private const val BUFFER = 4096

    /**
     * Lee como mucho `maxBytes + 1` bytes; si hay más de [maxBytes] → TooLarge. UTF-8 estricto (`REPORT`) → NotText si
     * no es válido. Quita un BOM inicial. No cierra el stream. No guarda ninguna excepción.
     */
    fun read(input: InputStream, maxBytes: Int): TextRead {
        val limit = maxBytes + 1
        val bytes = ByteArray(limit)
        var total = 0
        while (total < limit) {
            val n = input.read(bytes, total, minOf(BUFFER, limit - total))
            if (n < 0) break
            total += n
        }
        if (total > maxBytes) return TextRead.TooLarge
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = try {
            decoder.decode(ByteBuffer.wrap(bytes, 0, total)).toString()
        } catch (e: CharacterCodingException) {
            return TextRead.NotText
        }
        return TextRead.Ok(if (text.firstOrNull()?.code == BOM) text.substring(1) else text)
    }

    private const val BOM = 0xFEFF
}
