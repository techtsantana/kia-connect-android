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
                listOf("Batería de 12 V", "Clima", "Avisos", DRIVING_TITLE) + StatusFormat.UNAVAILABLE_TITLE,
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
        assertEquals("Abierta o entreabierta (nivel 2)", value(blocks, "Ventana delantera derecha"))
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
        val hev = StatusFormat.blocks(status("carstatus_latest_hev.json")).joinToString { it.toString() + it.rows }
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
        assertEquals(8, all.size)
        assertEquals(BlockKind.entries - BlockKind.UNAVAILABLE, all.map { it.kind })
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
        ) + (DRIVING_LABELS + CLIMATE_LABELS).associateWith { StatusFormat.NOT_SENT }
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
        val unknown = StatusFormat.blocks(status("carstatus_latest_hev.json"))
        assertEquals(StatusFormat.NOT_SENT, unavailableValue(unknown, "Autonomía eléctrica"))
        assertEquals(StatusFormat.NOT_SENT, unavailableValue(unknown, "Autonomía de combustión"))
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
        val none = StatusFormat.blocks(map("""{"Chassis":{"Axle":{"Row1":{"Left":{"Tire":{"PressureLow":0}}}}}}"""))
        assertEquals(StatusFormat.NOT_SENT, unavailableValue(none, "Presión de cada rueda"))
        assertEquals("Sin aviso", mainValue(none, "Delantero izquierdo"))
        assertEquals(StatusFormat.NO_READING, mainValue(none, "Delantero derecho"))
    }

    /** CA8 de #20. */
    @Test
    fun seatsShowText() {
        val first = StatusFormat.blocks(map(seats(driver = 0, passenger = 2, rearLeft = 1, rearRight = 6)))
        assertEquals("Apagado", mainValue(first, "Asiento del conductor"))
        assertEquals("Apagado", mainValue(first, "Asiento del acompañante"))
        assertEquals("Encendido", mainValue(first, "Asiento trasero izquierdo"))
        assertEquals("Calefacción baja", mainValue(first, "Asiento trasero derecho"))

        val second = StatusFormat.blocks(map(seats(driver = 5, passenger = 42, rearLeft = 3, rearRight = 8)))
        assertEquals("Ventilación alta", mainValue(second, "Asiento del conductor"))
        assertEquals("código 42", mainValue(second, "Asiento del acompañante"))
        assertEquals("Ventilación baja", mainValue(second, "Asiento trasero izquierdo"))
        assertEquals("Calefacción alta", mainValue(second, "Asiento trasero derecho"))

        // Asiento que no llega: a «No disponible».
        val missing = StatusFormat.blocks(map("""{"Cabin":{"Seat":{"Row1":{"Driver":{"Climate":{"State":7}}}}}}"""))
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
        )
        assertEquals("5,2 (unidad desconocida)", mainValue(unknownUnit, "Consumo medio acumulado"))
        assertEquals(StatusFormat.NO_READING, mainValue(unknownUnit, "Consumo medio del trayecto"))
        assertEquals(StatusFormat.NOT_SENT, unavailableValue(unknownUnit, "Consumo medio desde el repostaje"))

        val kmPerLitre = StatusFormat.blocks(
            map("""{"Drivetrain":{"FuelSystem":{"AverageFuelEconomy":{"Accumulated":18.5,"Unit":0}}}}"""),
        )
        assertEquals("18,5 km/L", mainValue(kmPerLitre, "Consumo medio acumulado"))
    }

    /** CA5 de #36: las seis filas con su texto; lo ilegible, «sin lectura»; lo que no llega, a «No disponible». */
    @Test
    fun drivingBlockRows() {
        val hev = driving(StatusFormat.blocks(status("carstatus_latest_hev.json"), EngineType.HEV))
        val hevValues = listOf("código 0", "código 1", "Eco", "Apagada", "Encendida", "Desactivado")
        assertEquals(DRIVING_LABELS.zip(hevValues).map { (label, value) -> InfoRow(label, value) }, hev!!.rows)
        assertEquals(DRIVING_TITLE, hev.title)

        val ice = StatusFormat.blocks(status("carstatus_latest_ice.json"), EngineType.ICE)
        assertEquals(listOf("código 3", "código 0", "Normal", "Encendida", "Apagada", "Activado"), driving(ice)!!.rows.map { it.value })
        assertEquals("Encendido", mainValue(ice, "Parabrisas térmico"))
        assertEquals("Apagado", mainValue(ice, "Indicador del purificador de aire"))
        assertEquals("nivel 0", mainValue(ice, "Nivel del volante en el clima remoto"))

        val code = StatusFormat.blocks(map("""{"Chassis":{"DrivingMode":{"State":"12"}}}"""))
        assertEquals("código 12", mainValue(code, "Modo de conducción"))

        // Uno ilegible y los demás sin llegar.
        val partial = StatusFormat.blocks(map("""{"Electronics":{"PowerSupply":{"Accessory":2}}}"""))
        assertEquals(listOf(InfoRow("Alimentación de accesorios", StatusFormat.NO_READING)), driving(partial)!!.rows)
        for (label in DRIVING_LABELS - "Alimentación de accesorios" + CLIMATE_LABELS) {
            assertEquals(label, StatusFormat.NOT_SENT, unavailableValue(partial, label))
            assertNull(label, mainRow(partial, label))
        }
    }

    /** CA5 de #36: sin ninguna fila, el bloque no sale. */
    @Test
    fun drivingBlockOmittedWhenNotSent() {
        assertNull(driving(StatusFormat.blocks(status("carstatus_latest_no_ccs2.json"), EngineType.ICE)))
        assertNull(driving(StatusFormat.blocks(status("carstatus_latest_minimal.json"))))
    }

    /** CA6 de #36: códigos sin interpretar, sin avisos y siempre con la nota, que no sale en el `toString`. */
    @Test
    fun drivingBlockIsNotSafetyInfo() {
        for (gear in listOf("0", "1", "7", "\"P\"")) {
            val block = driving(StatusFormat.blocks(map("""{"Drivetrain":{"Transmission":{"GearPosition":$gear,"ParkingPosition":$gear}}}""")))!!
            assertEquals(StatusFormat.DRIVING_NOTE, block.note)
            assertTrue(block.rows.none { it.warning })
            val expected = if (gear.startsWith("\"")) StatusFormat.NO_READING else "código $gear"
            assertEquals(listOf(expected, expected), block.rows.map { it.value })
            assertEquals("InfoBlock(title=$DRIVING_TITLE, kind=DRIVING, rows=2)", block.toString())
        }
        assertEquals(
            "Es lo último que envió el coche y puede ser antiguo. No sirve para saber si está frenado, inmovilizado o apagado. " +
                "La app no tiene el dato del freno de estacionamiento, y los códigos no tienen una tabla conocida.",
            StatusFormat.DRIVING_NOTE,
        )
        val others = StatusFormat.blocks(status("carstatus_latest_hev.json")).filter { it.kind != BlockKind.DRIVING }
        assertTrue(others.all { it.note == null })
    }

    /** CA7 de #36. */
    @Test
    fun windowLevels() {
        fun row(open: String, level: String): InfoRow? {
            val json = """{"Cabin":{"Window":{"Row1":{"Driver":{"Open":$open,"OpenLevel":$level}}}}}"""
            return mainRow(StatusFormat.blocks(map(json)), "Ventana delantera izquierda")
        }
        val label = "Ventana delantera izquierda"
        assertEquals(InfoRow(label, "Abierta o entreabierta (nivel 2)", warning = true), row("0", "2"))
        assertEquals(InfoRow(label, "Abierta", warning = true), row("1", "0"))
        assertEquals(InfoRow(label, "Abierta", warning = true), row("1", "3"))
        assertEquals(InfoRow(label, "Cerrada"), row("0", "0"))
        assertEquals(InfoRow(label, StatusFormat.NO_READING), row("null", "null"))
    }

    /** CA21 de #37: los mismos consumos medios de «Estado», y ninguno si el coche no los envía. */
    @Test
    fun economyRows() {
        val hev = status("carstatus_latest_hev.json")
        val rows = StatusFormat.economy(hev)
        assertEquals(
            listOf("Consumo medio acumulado", "Consumo medio del trayecto") + "Consumo medio desde el repostaje",
            rows.map { it.label },
        )
        val energy = StatusFormat.blocks(hev, EngineType.HEV).first().rows
        assertEquals(rows, energy.filter { it.label.startsWith("Consumo medio") })
        assertEquals("Listo para conducir", energy.last().label)
        assertEquals(emptyList<InfoRow>(), StatusFormat.economy(status("carstatus_latest_no_ccs2.json")))
    }

    private fun driving(blocks: List<InfoBlock>): InfoBlock? = blocks.singleOrNull { it.kind == BlockKind.DRIVING }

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

    private fun status(name: String): VehicleStatus =
        (KiaResponseParser.parseCarStatus(Fixtures.read(name)) as ApiResult.Success).value

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DRIVING_TITLE = "Marcha y alimentación"

        /** Las filas nuevas de #36, en su orden. */
        val DRIVING_LABELS = listOf("Marcha", "Posición de aparcamiento de la transmisión") +
            listOf("Modo de conducción", "Alimentación de accesorios") + listOf("Alimentación IGN3", "Modo de reposo")
        val CLIMATE_LABELS = listOf("Nivel del volante en el clima remoto", "Parabrisas térmico") +
            "Indicador del purificador de aire"
    }
}
