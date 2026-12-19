package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/** CA5, CA6 y CA19 (InfoRow, InfoBlock) de #9: StatusFormat con las fixtures sintéticas. */
class StatusFormatTest {

    @Test
    fun sentinelsShowNoReading() {
        val blocks = StatusFormat.blocks(status("carstatus_latest_sentinels.json"))
        val rows = blocks.flatMap { it.rows }

        for (row in rows) {
            for (sentinel in listOf("255", "4095", "1023")) {
                assertFalse("${row.label}: centinela", row.value.contains(sentinel))
            }
        }
        val tires = blocks.single { it.title == "Neumáticos" }.rows.take(4)
        assertTrue(tires.all { it.value == StatusFormat.NO_READING })
        assertEquals(StatusFormat.NO_READING, value(blocks, "Autonomía total"))
        assertEquals(StatusFormat.NO_READING, value(blocks, "Autonomía eléctrica"))
        assertEquals(StatusFormat.NO_READING, value(blocks, "Nivel"))
        assertEquals("Mínima (LO)", value(blocks, "Temperatura fijada"))
    }

    @Test
    fun blocksInOrderWithUnits() {
        val blocks = StatusFormat.blocks(status("carstatus_latest_hev.json"))

        assertEquals(
            listOf("Combustible, autonomía y odómetro", "Cierres", "Luces", "Neumáticos") +
                listOf("Batería de 12 V", "Clima", "Avisos"),
            blocks.map { it.title },
        )
        assertEquals("80 %", value(blocks, "Combustible"))
        assertEquals("600 km", value(blocks, "Autonomía total"))
        assertTrue(value(blocks, "Odómetro").endsWith(" km"))
        assertTrue(value(blocks, "Consumo medio acumulado").endsWith(UNVERIFIED))
        assertEquals("2,4 bar", value(blocks, "Delantero izquierdo"))
        assertEquals("2,7 bar", value(blocks, "Trasero derecho"))
        assertEquals("90 %", value(blocks, "Nivel"))
        assertEquals("15 °C", value(blocks, "Temperatura exterior"))
        assertEquals("Apagado", value(blocks, "Temperatura fijada"))
        assertEquals("código 2", value(blocks, "Asiento del conductor"))
        assertEquals("Encendido", value(blocks, "Desempañado trasero"))
        assertEquals("Abierta", value(blocks, "Ventana delantera derecha"))
        assertEquals("Cerrado", value(blocks, "Capó"))
    }

    @Test
    fun dataTimeAndAge() {
        val now = Instant.parse("2026-12-19T12:32:00Z").toEpochMilli()
        val twoHoursAgo = Instant.ofEpochMilli(now - 2 * HOUR)

        assertEquals("19/12/2026 10:32 (hace 2 h)", StatusFormat.dataTime(twoHoursAgo, now, ZoneOffset.UTC))
        assertEquals(StatusFormat.UNKNOWN_TIME, StatusFormat.dataTime(null, now, ZoneOffset.UTC))
        assertEquals(
            "19/12/2026 13:32 (ahora)",
            StatusFormat.dataTime(Instant.ofEpochMilli(now + HOUR), now, ZoneOffset.UTC),
        )

        assertEquals("ahora", StatusFormat.age(now - 30_000, now))
        assertEquals("hace 5 min", StatusFormat.age(now - 5 * MINUTE, now))
        assertEquals("hace 3 h", StatusFormat.age(now - 3 * HOUR, now))
        assertEquals("hace 1 día", StatusFormat.age(now - 25 * HOUR, now))
        assertEquals("hace 2 días", StatusFormat.age(now - 50 * HOUR, now))
        assertEquals("ahora", StatusFormat.age(now + HOUR, now))

        assertTrue(StatusFormat.source(StatusSource.SERVER_CACHE).contains("caché del servidor"))
        assertTrue(StatusFormat.source(StatusSource.FORCED).contains("lectura forzada"))
    }

    /** CA19 (S7): InfoRow e InfoBlock no imprimen valores. */
    @Test
    fun infoRowHidesValue() {
        val row = InfoRow("Nivel", "78 %")
        val block = InfoBlock("Batería de 12 V", listOf(row, InfoRow("Aviso", "Sin aviso")))

        assertFalse(row.toString().contains("78"))
        assertEquals("InfoRow(label=Nivel, value=<redactado>)", row.toString())
        assertEquals("InfoBlock(title=Batería de 12 V, rows=2)", block.toString())
        val hev = StatusFormat.blocks(status("carstatus_latest_hev.json")).joinToString { it.toString() + it.rows }
        for (value in listOf("600", "90 %", "bar")) assertFalse(hev.contains(value))
    }

    private fun value(blocks: List<InfoBlock>, label: String): String =
        blocks.flatMap { it.rows }.first { it.label == label }.value

    private fun status(name: String): VehicleStatus =
        (KiaResponseParser.parseCarStatus(Fixtures.read(name)) as ApiResult.Success).value

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
    }
}
