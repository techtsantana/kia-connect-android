package io.github.techtsantana.kiaconnect.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.ByteArrayInputStream
import java.io.InputStream
import org.junit.Test

/** CA14: lectura acotada, UTF-8 estricto y sin BOM. */
class BoundedTextReaderTest {

    @Test
    fun readsAscii() {
        assertEquals(TextRead.Ok("""{"a":1}"""), read("""{"a":1}""".toByteArray(), 100))
    }

    @Test
    fun stripsBom() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "{}".toByteArray()

        assertEquals(TextRead.Ok("{}"), read(bytes, 100))
    }

    @Test
    fun exactlyMaxIsOk() {
        val text = "x".repeat(64)

        assertEquals(TextRead.Ok(text), read(text.toByteArray(), 64))
    }

    @Test
    fun overMaxIsTooLarge() {
        val stream = CountingStream(1_000_000)

        assertEquals(TextRead.TooLarge, BoundedTextReader.read(stream, 64))
        assertTrue("leídos ${stream.served}", stream.served <= 65)
    }

    @Test
    fun malformedUtf8IsNotText() {
        assertEquals(TextRead.NotText, read(byteArrayOf(0x7B, 0xC3.toByte(), 0x28, 0x7D), 100))
        assertEquals(TextRead.NotText, read(byteArrayOf(0xFF.toByte(), 0xFE.toByte()), 100))
    }

    @Test
    fun emptyIsOkEmpty() {
        assertEquals(TextRead.Ok(""), read(ByteArray(0), 100))
        assertEquals("Ok(<redactado>)", TextRead.Ok("secreto").toString())
    }

    private fun read(bytes: ByteArray, max: Int): TextRead = BoundedTextReader.read(ByteArrayInputStream(bytes), max)

    /** Stream de [size] bytes 'a' que cuenta cuántos ha entregado. */
    private class CountingStream(private val size: Int) : InputStream() {
        var served = 0
            private set

        override fun read(): Int {
            if (served >= size) return -1
            served++
            return 'a'.code
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (served >= size) return -1
            val n = minOf(len, size - served)
            b.fill('a'.code.toByte(), off, off + n)
            served += n
            return n
        }
    }
}
