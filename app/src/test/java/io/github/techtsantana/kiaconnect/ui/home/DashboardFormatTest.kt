package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.Door
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.StatusField
import io.github.techtsantana.kiaconnect.core.api.Tire
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA3, CA6, CA7, CA8 y CA13 de #21: DashboardFormat con las fixtures sintéticas. */
class DashboardFormatTest {

    private val ice = status("carstatus_latest_ice.json")
    private val hev = status("carstatus_latest_hev.json")
    private val noCcs2 = status("carstatus_latest_no_ccs2.json")

    /** CA3. */
    @Test
    fun nullStatusIsUnknown() {
        val headlines = DashboardFormat.headlines(null)
        assertEquals(listOf(DashboardFormat.LABEL_FUEL, DashboardFormat.LABEL_RANGE, DashboardFormat.LABEL_ODOMETER), headlines.map { it.label })
        assertTrue(headlines.all { it.level == StatusLevel.UNKNOWN && it.value == StatusFormat.NO_READING && it.fraction == null })

        val cards = DashboardFormat.cards(null)
        assertEquals(CARD_ORDER, cards.map { it.kind })
        assertTrue(cards.all { it.level == StatusLevel.UNKNOWN && it.summary == StatusFormat.NO_READING })
        assertEquals(
            listOf("Cierres", "Luces", "Neumáticos") + listOf("Batería de 12 V", "Clima", "Avisos"),
            cards.map { it.title },
        )
    }

    @Test
    fun headlinesFromFixture() {
        val headlines = DashboardFormat.headlines(ice)
        assertEquals(Headline(DashboardFormat.LABEL_FUEL, "35 %", StatusLevel.OK, 0.35f), headlines[0])
        assertEquals(Headline(DashboardFormat.LABEL_RANGE, "420 km", StatusLevel.INFO), headlines[1])
        assertEquals(Headline(DashboardFormat.LABEL_ODOMETER, "54.321 km", StatusLevel.INFO), headlines[2])

        val empty = ice.copy(fuel = ice.fuel.copy(levelPercent = null), range = ice.range.copy(total = null), odometerKm = null)
        val unknown = DashboardFormat.headlines(empty)
        assertTrue(unknown.all { it.level == StatusLevel.UNKNOWN && it.value == StatusFormat.NO_READING })
        assertNull(unknown[0].fraction)

        val over = DashboardFormat.headlines(ice.copy(fuel = ice.fuel.copy(levelPercent = 140)))
        assertEquals(1f, over[0].fraction)
    }

    /** CA7. */
    @Test
    fun fuelLowIsWarning() {
        val low = DashboardFormat.headlines(ice.copy(fuel = ice.fuel.copy(lowWarning = true)))[0]
        assertEquals(StatusLevel.WARNING, low.level)
        assertEquals("35 %", low.value)
        val lowUnknown = DashboardFormat.headlines(ice.copy(fuel = ice.fuel.copy(levelPercent = null, lowWarning = true)))[0]
        assertEquals(StatusLevel.WARNING, lowUnknown.level)
    }

    /** CA7: abierto > sin llave > ventana > todo cerrado. */
    @Test
    fun locksPriority() {
        val closed = noCcs2
        assertEquals(StatusLevel.OK to "Todo cerrado con llave", locks(closed))

        val window = closed.copy(windows = closed.windows.copy(rearLeftOpen = true))
        assertEquals(StatusLevel.WARNING to "Ventana abierta", locks(window))
        assertEquals(StatusLevel.WARNING to "Ventana abierta", locks(hev))

        val unlocked = window.copy(doors = window.doors.copy(rearRight = Door(open = false, locked = false), allLocked = false))
        assertEquals(StatusLevel.WARNING to "Sin llave", locks(unlocked))
        assertEquals(StatusLevel.WARNING to "Sin llave", locks(ice))

        val open = unlocked.copy(
            doors = unlocked.doors.copy(frontRight = Door(open = true, locked = true)),
            trunkOpen = true,
            hoodOpen = true,
        )
        assertEquals(StatusLevel.PROBLEM to "Abierto: puerta delantera derecha, capó, maletero", locks(open))

        val unknown = closed.copy(doors = closed.doors.copy(allLocked = null))
        assertEquals(StatusLevel.UNKNOWN to StatusFormat.NO_READING, locks(unknown))
    }

    /** CA7. */
    @Test
    fun lightsCountWarnings() {
        assertEquals(StatusLevel.PROBLEM to "1 aviso de luces", lights(ice))
        val two = ice.copy(lights = ice.lights.copy(headLampSystemWarning = true))
        assertEquals(StatusLevel.PROBLEM to "2 avisos de luces", lights(two))
        assertEquals(StatusLevel.OK to "Sin avisos", lights(hev))
        val hazard = hev.copy(lights = hev.lights.copy(hazardOn = true))
        assertEquals(StatusLevel.WARNING to "Luces de emergencia encendidas", lights(hazard))
        val unknown = hev.copy(lights = hev.lights.copy(lowBeamLeftWarning = null))
        assertEquals(StatusLevel.UNKNOWN to StatusFormat.NO_READING, lights(unknown))
    }

    /** CA7. */
    @Test
    fun tiresLowIsProblem() {
        assertEquals(StatusLevel.PROBLEM to "Presión baja", card(ice, BlockKind.TIRES))
        assertEquals(StatusLevel.OK to "Sin aviso", card(hev, BlockKind.TIRES))
        val wheelOnly = hev.copy(tires = hev.tires.copy(frontLeft = Tire(lowPressureWarning = true, pressure = 20.0)))
        assertEquals(StatusLevel.PROBLEM to "Presión baja", card(wheelOnly, BlockKind.TIRES))
        val unknown = hev.copy(tires = hev.tires.copy(anyLowPressureWarning = null))
        assertEquals(StatusLevel.UNKNOWN to StatusFormat.NO_READING, card(unknown, BlockKind.TIRES))
    }

    /** CA7 y QT21-3: la 12 V solo es «Problema» con los avisos del coche; un 40 % sin avisos es OK. */
    @Test
    fun batteryOnlyCarWarnings() {
        assertEquals(StatusLevel.PROBLEM to "Aviso de la batería", card(ice, BlockKind.BATTERY_12V))
        val forty = hev.copy(battery12v = hev.battery12v.copy(percent = 40))
        assertEquals(StatusLevel.OK to "40 %", card(forty, BlockKind.BATTERY_12V))
        val fail = forty.copy(battery12v = forty.battery12v.copy(failWarning = true))
        assertEquals(StatusLevel.PROBLEM to "Aviso de la batería", card(fail, BlockKind.BATTERY_12V))
        val unknown = hev.copy(battery12v = hev.battery12v.copy(percent = null))
        assertEquals(StatusLevel.UNKNOWN to StatusFormat.NO_READING, card(unknown, BlockKind.BATTERY_12V))
    }

    /** CA7. */
    @Test
    fun warningsBrakeIsProblem() {
        assertEquals(StatusLevel.PROBLEM to "Nivel de aceite", card(ice, BlockKind.WARNINGS))
        val brake = hev.copy(warnings = hev.warnings.copy(brakeFluid = true, oilLevel = true))
        assertEquals(StatusLevel.PROBLEM to "Líquido de frenos, nivel de aceite", card(brake, BlockKind.WARNINGS))
        val minor = hev.copy(warnings = hev.warnings.copy(washerFluidLow = true, smartKeyBatteryLow = true))
        assertEquals(
            StatusLevel.WARNING to "Líquido limpiaparabrisas bajo, pila de la llave baja",
            card(minor, BlockKind.WARNINGS),
        )
        assertEquals(StatusLevel.OK to "Sin avisos", card(noCcs2, BlockKind.WARNINGS))
        val unknown = hev.copy(warnings = hev.warnings.copy(oilLevel = null))
        assertEquals(StatusLevel.UNKNOWN to StatusFormat.NO_READING, card(unknown, BlockKind.WARNINGS))
    }

    @Test
    fun climateIsInfo() {
        assertEquals(StatusLevel.INFO to "Apagado · desempañado", card(hev, BlockKind.CLIMATE))
        assertEquals(StatusLevel.INFO to "21,5 °C", card(ice, BlockKind.CLIMATE))
        val wheel = ice.copy(climate = ice.climate.copy(steeringWheelHeatOn = true))
        assertEquals(StatusLevel.INFO to "21,5 °C · volante", card(wheel, BlockKind.CLIMATE))
        val none = ice.copy(
            climate = ice.climate.copy(
                driverSetpoint = null, driverSetpointRaw = null, frontDefrostOn = null,
                rearDefrostOn = null, steeringWheelHeatOn = null,
            ),
        )
        assertEquals(StatusLevel.UNKNOWN to StatusFormat.NO_READING, card(none, BlockKind.CLIMATE))
    }

    /** CA6: no_ccs2 no envía el techo ni el fallo de la 12 V; no cambian ningún nivel. */
    @Test
    fun notReportedDoesNotCount() {
        assertTrue(StatusField.SUNROOF in noCcs2.notReported)
        assertTrue(StatusField.BATTERY_FAIL_WARNING in noCcs2.notReported)
        val cards = DashboardFormat.cards(noCcs2, EngineType.ICE)
        assertEquals(CARD_ORDER, cards.map { it.kind })
        assertEquals(StatusLevel.OK, cards.single { it.kind == BlockKind.LOCKS }.level)
        assertEquals(StatusLevel.OK to "65 %", card(noCcs2, BlockKind.BATTERY_12V))
        assertEquals(StatusLevel.OK, cards.single { it.kind == BlockKind.TIRES }.level)

        // Aunque un valor se colara, un campo que no llega no cuenta.
        val stray = noCcs2.copy(sunroofOpen = true, battery12v = noCcs2.battery12v.copy(failWarning = true))
        assertEquals(StatusLevel.OK to "Todo cerrado con llave", locks(stray))
        assertEquals(StatusLevel.OK to "65 %", card(stray, BlockKind.BATTERY_12V))

        val sunroof = ice.copy(sunroofOpen = true, doors = ice.doors.copy(rearRight = Door(open = false, locked = true), allLocked = true))
        assertEquals(StatusLevel.WARNING to "Ventana abierta", locks(sunroof))
    }

    /** CA8. */
    @Test
    fun layoutColumns() {
        assertEquals(2, DashboardFormat.cardColumns(411f, 1f))
        assertEquals(1, DashboardFormat.cardColumns(359f, 1f))
        assertEquals(1, DashboardFormat.cardColumns(411f, 1.5f))
        assertEquals(1, DashboardFormat.cardColumns(320f, 2f))
        assertEquals(2, DashboardFormat.cardColumns(360f, 1.3f))

        assertEquals(3, DashboardFormat.headlinesPerRow(411f, 1f))
        assertEquals(1, DashboardFormat.headlinesPerRow(359f, 1f))
        assertEquals(1, DashboardFormat.headlinesPerRow(411f, 1.3f))
        assertEquals(1, DashboardFormat.headlinesPerRow(320f, 2f))
        assertEquals(3, DashboardFormat.headlinesPerRow(360f, 1.29f))
    }

    /** CA13 (S6): ni el valor ni la fracción ni el resumen salen en un toString. */
    @Test
    fun toStringsHideValues() {
        val text = (DashboardFormat.headlines(ice) + DashboardFormat.cards(ice) + DashboardFormat.cards(hev))
            .joinToString(" ") { it.toString() }
        assertFalse("dígito en un toString", text.any { it.isDigit() && it != '1' && it != '2' })
        assertFalse(text.contains("35"))
        assertFalse(text.contains("km"))
        assertFalse(text.contains("aceite"))
        assertFalse(text.contains("°C"))
        assertEquals("Headline(label=Combustible, level=OK)", DashboardFormat.headlines(ice)[0].toString())
        assertEquals("DashboardCard(kind=WARNINGS, level=PROBLEM)", DashboardFormat.cards(ice).last().toString())
        assertEquals("DashboardCard(kind=BATTERY_12V, level=PROBLEM)", DashboardFormat.cards(ice)[3].toString())
    }

    private fun locks(status: VehicleStatus): Pair<StatusLevel, String> = card(status, BlockKind.LOCKS)

    private fun lights(status: VehicleStatus): Pair<StatusLevel, String> = card(status, BlockKind.LIGHTS)

    private fun card(status: VehicleStatus, kind: BlockKind): Pair<StatusLevel, String> =
        DashboardFormat.cards(status).single { it.kind == kind }.let { it.level to it.summary }

    private fun status(name: String): VehicleStatus =
        (KiaResponseParser.parseCarStatus(Fixtures.read(name)) as ApiResult.Success).value

    private companion object {
        val CARD_ORDER = listOf(BlockKind.LOCKS, BlockKind.LIGHTS) + listOf(BlockKind.TIRES, BlockKind.BATTERY_12V) +
            listOf(BlockKind.CLIMATE, BlockKind.WARNINGS)
    }
}
