package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.Ccs2StatusMapper
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/** CA5, CA6 y CA19 (InfoRow, InfoBlock) de #9: StatusFormat con las fixtures sintéticas. */
class StatusFormatTest {

    /** CA10 de #20: con PHEV, los centinelas siguen dando «sin lectura». */
    @Test
    fun sentinelsShowNoReading() {
        val blocks = StatusFormat.blocks(status("carstatus_latest_sentinels.json"), EngineType.PHEV)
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
        val blocks = StatusFormat.blocks(status("carstatus_latest_hev.json"), EngineType.HEV)

        assertEquals(
            listOf("Combustible, autonomía y odómetro", "Cierres", "Luces", "Neumáticos") +
                listOf("Batería de 12 V", "Clima", "Avisos", StatusFormat.UNAVAILABLE_TITLE),
            blocks.map { it.title },
        )
        assertEquals(
            listOf(
                InfoRow("Autonomía eléctrica", StatusFormat.NOT_APPLICABLE),
                InfoRow("Autonomía de combustión", StatusFormat.NOT_APPLICABLE),
            ),
            blocks.last().rows,
        )
        assertEquals("80 %", value(blocks, "Combustible"))
        assertEquals("600 km", value(blocks, "Autonomía total"))
        assertTrue(value(blocks, "Odómetro").endsWith(" km"))
        assertEquals("5,2 L/100 km", value(blocks, "Consumo medio acumulado"))
        assertFalse(blocks.flatMap { it.rows }.any { it.value.contains(UNVERIFIED) })
        assertEquals("2,4 bar", value(blocks, "Delantero izquierdo"))
        assertEquals("2,7 bar", value(blocks, "Trasero derecho"))
        assertEquals("90 %", value(blocks, "Nivel"))
        assertEquals("15 °C", value(blocks, "Temperatura exterior"))
        assertEquals("Apagado", value(blocks, "Temperatura fijada"))
        assertEquals("Apagado", value(blocks, "Asiento del conductor"))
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
        assertEquals("InfoBlock(title=Batería de 12 V, kind=null, rows=2)", block.toString())
        assertEquals(
            "InfoBlock(title=Batería de 12 V, kind=BATTERY_12V, rows=2)",
            block.copy(kind = BlockKind.BATTERY_12V).toString(),
        )
        val hev = StatusFormat.blocks(status("carstatus_latest_hev.json"), EngineType.UNKNOWN).joinToString { it.toString() + it.rows }
        for (value in listOf("600", "90 %", "bar")) assertFalse(hev.contains(value))
    }

    /** CA14 de #21: cada bloque de «Estado» lleva su tipo, en el mismo orden; «No disponible» solo si tiene filas. */
    @Test
    fun blocksHaveKinds() {
        val noCcs2 = StatusFormat.blocks(status("carstatus_latest_no_ccs2.json"), EngineType.ICE)
        assertEquals(
            listOf(BlockKind.ENERGY, BlockKind.LOCKS, BlockKind.LIGHTS, BlockKind.TIRES) +
                listOf(BlockKind.BATTERY_12V, BlockKind.CLIMATE, BlockKind.WARNINGS, BlockKind.UNAVAILABLE),
            noCcs2.map { it.kind },
        )
        assertEquals(StatusFormat.UNAVAILABLE_TITLE, noCcs2.single { it.kind == BlockKind.UNAVAILABLE }.title)

        // El ICE con DTE.EV y DTE.ICE, leído como PHEV: llega todo y no hay bloque «No disponible».
        val everything = (
            KiaResponseParser.parseCarStatus(
                Fixtures.read("carstatus_latest_ice.json")
                    .replace("\"DTE\": { \"Total\": 420, \"Unit\": 1 }", "\"DTE\": { \"Total\": 420, \"Unit\": 1, \"EV\": 0, \"ICE\": 420 }"),
            ) as ApiResult.Success
            ).value
        assertTrue(everything.notReported.isEmpty())
        val all = StatusFormat.blocks(everything, EngineType.PHEV)
        assertEquals(7, all.size)
        assertEquals(BlockKind.entries - setOf(BlockKind.UNAVAILABLE, BlockKind.RANGE), all.map { it.kind })
    }

    /** CA5 de #20: lo que el coche no envía, o no aplica a su motor, va al bloque final y no sale como «sin lectura». */
    @Test
    fun notSentFieldsGoToUnavailableBlock() {
        val blocks = StatusFormat.blocks(status("carstatus_latest_no_ccs2.json"), EngineType.ICE)

        assertEquals(8, blocks.size)
        val last = blocks.last()
        assertEquals(StatusFormat.UNAVAILABLE_TITLE, last.title)
        val unavailable = last.rows.associate { it.label to it.value }
        val expected = mapOf(
            "Autonomía eléctrica" to StatusFormat.NOT_APPLICABLE,
            "Autonomía de combustión" to StatusFormat.NOT_APPLICABLE,
            "Consumo medio acumulado" to StatusFormat.NOT_SENT,
            "Consumo medio del trayecto" to StatusFormat.NOT_SENT,
            "Consumo medio desde el repostaje" to StatusFormat.NOT_SENT,
            "Techo solar" to StatusFormat.NOT_SENT,
            "Aviso de fallo" to StatusFormat.NOT_SENT,
            "Temperatura exterior" to StatusFormat.NOT_SENT,
            "Presión de cada rueda" to StatusFormat.NO_WHEEL_SENSOR,
        )
        assertEquals(expected, unavailable)
        assertFalse(last.rows.any { it.warning })

        val mainRows = blocks.dropLast(1).flatMap { it.rows }
        for (label in expected.keys) {
            assertFalse("$label sigue en su bloque", mainRows.any { it.label == label })
        }
        // Lo que sí llega sigue en su sitio, y los asientos con texto.
        assertEquals("35 %", value(blocks, "Combustible"))
        assertEquals("420 km", value(blocks, "Autonomía total"))
        assertEquals("65 %", value(blocks, "Nivel"))
        assertEquals("Apagado", value(blocks, "Asiento trasero derecho"))
        assertEquals("Sin aviso", value(blocks, "Delantero izquierdo"))
    }

    /** CA6 de #20. */
    @Test
    fun rangesFollowEngineType() {
        val s = map("""{"Drivetrain":{"FuelSystem":{"DTE":{"Total":500,"Unit":1,"EV":40,"ICE":460}}}}""")

        val ev = StatusFormat.blocks(s, EngineType.EV)
        assertEquals("500 km", mainValue(ev, "Autonomía eléctrica"))
        assertNull(mainRow(ev, "Autonomía de combustión"))
        assertEquals(StatusFormat.NOT_APPLICABLE, unavailableValue(ev, "Autonomía de combustión"))
        assertNull(unavailableRow(ev, "Autonomía eléctrica"))

        val phev = StatusFormat.blocks(s, EngineType.PHEV)
        assertEquals("40 km", mainValue(phev, "Autonomía eléctrica"))
        assertEquals("460 km", mainValue(phev, "Autonomía de combustión"))
        assertNull(unavailableRow(phev, "Autonomía eléctrica"))
        assertNull(unavailableRow(phev, "Autonomía de combustión"))

        for (engine in listOf(EngineType.HEV, EngineType.ICE)) {
            val blocks = StatusFormat.blocks(s, engine)
            for (label in listOf("Autonomía eléctrica", "Autonomía de combustión")) {
                assertNull("$engine $label", mainRow(blocks, label))
                assertEquals("$engine $label", StatusFormat.NOT_APPLICABLE, unavailableValue(blocks, label))
            }
        }

        // Motor desconocido sin DTE.EV ni DTE.ICE: «No lo envía este coche».
        val unknown = StatusFormat.blocks(status("carstatus_latest_hev.json"), EngineType.UNKNOWN)
        assertEquals(StatusFormat.NOT_SENT, unavailableValue(unknown, "Autonomía eléctrica"))
        assertEquals(StatusFormat.NOT_SENT, unavailableValue(unknown, "Autonomía de combustión"))
    }

    /** CA3 de #43: en un eléctrico las dos filas de combustible no aplican, y el primer bloque no lo nombra. */
    @Test
    fun electricFuelRowsDoNotApply() {
        val zero = emptyTank()
        for (lowWarning in listOf(false, true, null)) {
            val blocks = StatusFormat.blocks(zero.copy(fuel = zero.fuel.copy(lowWarning = lowWarning)), EngineType.EV)
            assertEquals("Autonomía y odómetro", blocks.first().title)
            assertEquals(BlockKind.RANGE, blocks.first().kind)
            for (label in FUEL_LABELS) {
                val rows = blocks.flatMap { it.rows }.filter { it.label == label }
                assertEquals(listOf(InfoRow(label, StatusFormat.NOT_APPLICABLE)), rows)
                assertNull(mainRow(blocks, label))
            }
            assertEquals("420 km", mainValue(blocks, "Autonomía total"))
            assertEquals("54.321 km", mainValue(blocks, "Odómetro"))
        }
    }

    /** CA4 de #43: en los demás motores, el primer bloque y sus dos filas de combustible siguen como estaban. */
    @Test
    fun otherEnginesUnchanged() {
        val readings = STATUS_FIXTURES.map { status(it) }
        val variants = readings + readings.map { it.copy(fuel = it.fuel.copy(levelPercent = 0)) } +
            readings.map { it.copy(fuel = it.fuel.copy(levelPercent = 60, lowWarning = true)) } +
            readings.map { it.copy(fuel = it.fuel.copy(levelPercent = null, lowWarning = true)) }
        for (engine in OTHER_ENGINES) {
            for (s in variants) {
                val blocks = StatusFormat.blocks(s, engine)
                val low = s.fuel.lowWarning
                val lowText = if (low == null) StatusFormat.NO_READING else if (low) "Sí" else "No"
                assertEquals("Combustible, autonomía y odómetro", blocks.first().title)
                assertEquals(BlockKind.ENERGY, blocks.first().kind)
                assertEquals(
                    listOf(
                        InfoRow("Combustible", s.fuel.levelPercent?.let { "$it %" } ?: StatusFormat.NO_READING, low == true),
                        InfoRow("Aviso de combustible bajo", lowText, low == true),
                    ),
                    blocks.first().rows.take(2),
                )
                for (label in FUEL_LABELS) assertNull("$engine $label", unavailableRow(blocks, label))
            }
        }
    }

    /** CA7 de #20: sin sensor por rueda, cada rueda solo muestra su aviso. */
    @Test
    fun indirectTpmsShowsWarningsOnly() {
        val wheels = """"Row1":{"Left":{"Tire":{"PressureLow":1,"Pressure":30}},"Right":{"Tire":{"PressureLow":0,"Pressure":30}}},""" +
            """"Row2":{"Left":{"Tire":{"PressureLow":0,"Pressure":30}},"Right":{"Tire":{"PressureLow":0,"Pressure":30}}}"""
        val s = map("""{"Chassis":{"Axle":{$wheels,"Tire":{"PressureLow":1,"PressureUnit":3}}}}""")
        val blocks = StatusFormat.blocks(s, EngineType.ICE)

        val tires = blocks.single { it.title == "Neumáticos" }.rows
        assertEquals(InfoRow("Delantero izquierdo", "Presión baja", warning = true), tires[0])
        assertEquals(InfoRow("Delantero derecho", "Sin aviso"), tires[1])
        assertEquals(InfoRow("Trasero izquierdo", "Sin aviso"), tires[2])
        assertEquals(InfoRow("Trasero derecho", "Sin aviso"), tires[3])
        assertEquals(InfoRow("Aviso de presión baja", "Aviso", warning = true), tires[4])
        for (row in blocks.flatMap { it.rows }) {
            for (unit in listOf("psi", "kPa", "bar")) assertFalse("${row.label}: unidad", row.value.contains(unit))
        }
        assertEquals(StatusFormat.NO_WHEEL_SENSOR, unavailableValue(blocks, "Presión de cada rueda"))

        // Sin código de unidad ni presiones: «No lo envía este coche».
        val none = StatusFormat.blocks(map("""{"Chassis":{"Axle":{"Row1":{"Left":{"Tire":{"PressureLow":0}}}}}}"""), EngineType.UNKNOWN)
        assertEquals(StatusFormat.NOT_SENT, unavailableValue(none, "Presión de cada rueda"))
        assertEquals("Sin aviso", mainValue(none, "Delantero izquierdo"))
        assertEquals(StatusFormat.NO_READING, mainValue(none, "Delantero derecho"))
    }

    /** CA8 de #20. */
    @Test
    fun seatsShowText() {
        val first = StatusFormat.blocks(map(seats(driver = 0, passenger = 2, rearLeft = 1, rearRight = 6)), EngineType.UNKNOWN)
        assertEquals("Apagado", mainValue(first, "Asiento del conductor"))
        assertEquals("Apagado", mainValue(first, "Asiento del acompañante"))
        assertEquals("Encendido", mainValue(first, "Asiento trasero izquierdo"))
        assertEquals("Calefacción baja", mainValue(first, "Asiento trasero derecho"))

        val second = StatusFormat.blocks(map(seats(driver = 5, passenger = 42, rearLeft = 3, rearRight = 8)), EngineType.UNKNOWN)
        assertEquals("Ventilación alta", mainValue(second, "Asiento del conductor"))
        assertEquals("código 42", mainValue(second, "Asiento del acompañante"))
        assertEquals("Ventilación baja", mainValue(second, "Asiento trasero izquierdo"))
        assertEquals("Calefacción alta", mainValue(second, "Asiento trasero derecho"))

        // Asiento que no llega: a «No disponible».
        val missing = StatusFormat.blocks(map("""{"Cabin":{"Seat":{"Row1":{"Driver":{"Climate":{"State":7}}}}}}"""), EngineType.UNKNOWN)
        assertEquals("Calefacción media", mainValue(missing, "Asiento del conductor"))
        assertEquals(StatusFormat.NOT_SENT, unavailableValue(missing, "Asiento del acompañante"))
        assertNull(mainRow(missing, "Asiento del acompañante"))
    }

    /** CA9 de #20. */
    @Test
    fun economyShowsUnit() {
        val hev = StatusFormat.blocks(status("carstatus_latest_hev.json"), EngineType.HEV)
        assertEquals("5,2 L/100 km", mainValue(hev, "Consumo medio acumulado"))
        assertEquals("4,8 L/100 km", mainValue(hev, "Consumo medio del trayecto"))
        assertEquals("5 L/100 km", mainValue(hev, "Consumo medio desde el repostaje"))

        val unknownUnit = StatusFormat.blocks(
            map("""{"Drivetrain":{"FuelSystem":{"AverageFuelEconomy":{"Accumulated":5.2,"Drive":"x","Unit":99}}}}"""),
            EngineType.UNKNOWN,
        )
        assertEquals("5,2 (unidad desconocida)", mainValue(unknownUnit, "Consumo medio acumulado"))
        assertEquals(StatusFormat.NO_READING, mainValue(unknownUnit, "Consumo medio del trayecto"))
        assertEquals(StatusFormat.NOT_SENT, unavailableValue(unknownUnit, "Consumo medio desde el repostaje"))

        val kmPerLitre = StatusFormat.blocks(
            map("""{"Drivetrain":{"FuelSystem":{"AverageFuelEconomy":{"Accumulated":18.5,"Unit":0}}}}"""),
            EngineType.UNKNOWN,
        )
        assertEquals("18,5 km/L", mainValue(kmPerLitre, "Consumo medio acumulado"))
    }

    private fun value(blocks: List<InfoBlock>, label: String): String =
        blocks.flatMap { it.rows }.first { it.label == label }.value

    private fun mainRow(blocks: List<InfoBlock>, label: String): InfoRow? =
        blocks.filter { it.title != StatusFormat.UNAVAILABLE_TITLE }.flatMap { it.rows }.firstOrNull { it.label == label }

    private fun mainValue(blocks: List<InfoBlock>, label: String): String? = mainRow(blocks, label)?.value

    private fun unavailableRow(blocks: List<InfoBlock>, label: String): InfoRow? =
        blocks.singleOrNull { it.title == StatusFormat.UNAVAILABLE_TITLE }?.rows?.firstOrNull { it.label == label }

    private fun unavailableValue(blocks: List<InfoBlock>, label: String): String? = unavailableRow(blocks, label)?.value

    private fun seats(driver: Int, passenger: Int, rearLeft: Int, rearRight: Int): String =
        """{"Cabin":{"Seat":{""" +
            """"Row1":{"Driver":{"Climate":{"State":$driver}},"Passenger":{"Climate":{"State":$passenger}}},""" +
            """"Row2":{"Left":{"Climate":{"State":$rearLeft}},"Right":{"Climate":{"State":$rearRight}}}}}}"""

    private fun map(vehicle: String): VehicleStatus = Ccs2StatusMapper.map(Json.parseToJsonElement(vehicle) as JsonObject)

    /** El ICE sintético con el depósito a cero, que es lo que puede mandar un eléctrico. */
    private fun emptyTank(): VehicleStatus {
        val json = Fixtures.read("carstatus_latest_ice.json").replace("\"FuelLevel\": 35", "\"FuelLevel\": 0")
        val status = (KiaResponseParser.parseCarStatus(json) as ApiResult.Success).value
        assertEquals(0, status.fuel.levelPercent)
        return status
    }

    private fun status(name: String): VehicleStatus =
        (KiaResponseParser.parseCarStatus(Fixtures.read(name)) as ApiResult.Success).value

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        val FUEL_LABELS = listOf("Combustible", "Aviso de combustible bajo")
        val OTHER_ENGINES = listOf(EngineType.ICE, EngineType.HEV) + listOf(EngineType.PHEV, EngineType.UNKNOWN)
        val STATUS_FIXTURES = listOf("carstatus_latest_ice.json", "carstatus_latest_hev.json", "carstatus_latest_minimal.json") +
            listOf("carstatus_latest_no_ccs2.json", "carstatus_latest_sentinels.json")
    }
}
