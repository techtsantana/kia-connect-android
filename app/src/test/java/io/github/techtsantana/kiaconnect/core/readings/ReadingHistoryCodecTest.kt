package io.github.techtsantana.kiaconnect.core.readings

import io.github.techtsantana.kiaconnect.core.api.DistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** CA17 y CA25 de #38: formato v1 del historial. Todos los valores son inventados. */
class ReadingHistoryCodecTest {

    private val day: LocalDate = LocalDate.of(2020, 1, 10)
    private val at = Instant.parse("2020-01-11T10:00:00Z")

    @Test
    fun roundTrip() {
        val rows = listOf(
            SavedReading(day, 10, 100.5, DistanceUnit.KM, 1_000.1, 80),
            SavedReading(day.plusDays(1), null, 0.0, DistanceUnit.MILES, null, null),
        )
        for (mode in listOf(SavingMode.ON, SavingMode.OFF)) for (seen in listOf(null, day.plusYears(1))) {
            val decoded = ReadingHistoryCodec.decode(ReadingHistoryCodec.encode(OWNER, ReadingHistory(mode, rows, at, seen)))!!
            assertEquals(OWNER, decoded.owner)
            assertEquals(mode, decoded.history.mode)
            assertEquals(at, decoded.history.lastAt)
            assertEquals(seen, decoded.history.expirySeen)
            assertEquals(rows.map { it.day }, decoded.history.readings.map { it.day })
            assertTrue(rows.zip(decoded.history.readings).all { (a, b) -> a.sameData(b) })
        }
        val empty = ReadingHistoryCodec.decode(ReadingHistoryCodec.encode(OWNER, ReadingHistory(SavingMode.OFF, emptyList(), null, null)))!!
        assertTrue(empty.history.readings.isEmpty())
        assertNull(empty.history.lastAt)
    }

    /** El texto exacto: solo una hora (la última) y ningún dato fuera de las filas. */
    @Test
    fun exactFormat() {
        val history = ReadingHistory(SavingMode.ON, listOf(SavedReading(day, 10, 100.0, DistanceUnit.KM, null, 80)), at, null)
        assertEquals(
            """{"v":1,"own":"$OWNER","on":true,"at":${at.epochSecond},"seen":null,"r":[[${day.toEpochDay()},10,100.0,1,null,80]]}""",
            ReadingHistoryCodec.encode(OWNER, history),
        )
    }

    @Test
    fun worstCaseFits() {
        val rows = (0 until ReadingRules.MAX_ROWS).map {
            SavedReading(LocalDate.of(2030, 1, 1).plusDays(it.toLong()), 100, 4_093.9, DistanceUnit.MILES, ReadingRules.MAX_ODOMETER_KM, 100)
        }
        val text = ReadingHistoryCodec.encode(OWNER, ReadingHistory(SavingMode.OFF, rows, at, day))
        assertTrue("${text.length}", text.length <= ReadingHistoryCodec.MAX_CHARS)
        assertEquals(ReadingRules.MAX_ROWS, ReadingHistoryCodec.decode(text)!!.history.readings.size)
    }

    @Test
    fun rejectsUnknown() {
        val d = day.toEpochDay()
        fun text(rows: String, at: String = "${this.at.epochSecond}", seen: String = "null", owner: String = OWNER, v: String = "1", on: String = "true") =
            """{"v":$v,"own":"$owner","on":$on,"at":$at,"seen":$seen,"r":[$rows]}"""
        val good = "[$d,10,100.0,1,1000.0,80]"
        assertNotNull(ReadingHistoryCodec.decode(text(good)))

        val bad = listOf(
            "", "{", "[]", "null",
            text(good, v = "2"),
            text(good, v = "\"1\""),
            text(good, on = "1"),
            text(good, on = "\"true\""),
            text(good, owner = "0A1B2C3D"),
            text(good, owner = "0a1b2c3"),
            text(good).dropLast(1) + ",\"x\":1}",
            text(good).replace("\"seen\":null,", ""),
            text(good, at = "null"),
            text("", at = "${at.epochSecond}"),
            text(good, at = "0"),
            text(good, at = "${Long.MAX_VALUE}"),
            text(good, at = "${Instant.MAX.epochSecond}"),
            text(good, seen = "${Long.MAX_VALUE}"),
            text(good, seen = "${LocalDate.MAX.toEpochDay()}"),
            text("$good,$good"),
            text("[${d + 1},10,null,null,null,null],$good"),
            text("[$d,10,100.0,1,1000.0]"),
            text("[$d,10,100.0,1,1000.0,80,1]"),
            text("[$d,101,null,null,null,null]"),
            text("[$d,\"10\",null,null,null,null]"),
            text("[$d,10,4095.0,1,null,null]"),
            text("[$d,10,100.0,null,null,null]"),
            text("[$d,10,null,1,null,null]"),
            text("[$d,10,100.0,3,null,null]"),
            text("[$d,10,null,null,0.0,null]"),
            text("[$d,10,null,null,1e300,null]"),
            text("[$d,null,null,null,null,null]"),
            text("[0,10,null,null,null,null]"),
            text("[${Long.MIN_VALUE},10,null,null,null,null]"),
            text((0..ReadingRules.MAX_ROWS).joinToString(",") { "[${d + it},1,null,null,null,null]" }),
            text(good) + " ".repeat(ReadingHistoryCodec.MAX_CHARS),
            "[".repeat(ReadingHistoryCodec.MAX_CHARS),
        )
        for ((index, json) in bad.withIndex()) assertNull("caso $index", ReadingHistoryCodec.decode(json))
    }

    @Test
    fun toStringsHideValues() {
        val history = ReadingHistory(SavingMode.ON, listOf(SavedReading(day, 10, null, null, null, null)), at, null)
        val stored = ReadingHistoryCodec.Stored(OWNER, history)
        assertEquals("Stored(<redactado>)", stored.toString())
        assertFalse(stored.toString().contains(OWNER))
    }

    private companion object {
        const val OWNER = "0a1b2c3d"
    }
}
