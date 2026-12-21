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
        val odometer = DashboardFormat.odometer(null)
        assertEquals(Headline(DashboardFormat.LABEL_ODOMETER, StatusFormat.NO_READING, StatusLevel.UNKNOWN), odometer)

        val cards = DashboardFormat.cards(null)
        assertEquals(CARD_ORDER, cards.map { it.kind })
        assertTrue(cards.all { it.level == StatusLevel.UNKNOWN && it.summary == StatusFormat.NO_READING })
        assertEquals(
            listOf("Cierres", "Luces", "Neumáticos") + listOf("Batería de 12 V", "Clima", "Avisos"),
            cards.map { it.title },
        )
    }

    /** CA7 de #27. */
    @Test
    fun gaugesNullAreUnknown() {
        val gauges = DashboardFormat.gauges(null)
        assertEquals(listOf(GaugeKind.FUEL, GaugeKind.BATTERY_12V), gauges.map { it.kind })
        assertEquals(listOf("Combustible", "Batería de 12 V"), gauges.map { it.label })
        for (gauge in gauges) {
            assertEquals(StatusLevel.UNKNOWN, gauge.level)
            assertEquals(StatusFormat.NO_READING, gauge.value)
            assertNull(gauge.fraction)
            assertNull(gauge.target)
        }
        assertNull(gauges[1].secondary)
    }

    /** CA8 de #27. */
    @Test
    fun fuelGaugeWithRange() {
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 62, lowWarning = false), range = ice.range.copy(total = 540.0))
        val fuel = DashboardFormat.gauges(s)[0]
        assertEquals("62 %", fuel.value)
        assertEquals(0.62f, fuel.fraction!!, 0.0001f)
        assertEquals("Autonomía: 540 km", fuel.secondary)
        assertEquals(62, fuel.target)
        assertEquals(StatusLevel.OK, fuel.level)

        val low = DashboardFormat.gauges(s.copy(fuel = s.fuel.copy(lowWarning = true)))[0]
        assertEquals(StatusLevel.WARNING, low.level)
        val lowUnknown = DashboardFormat.gauges(s.copy(fuel = s.fuel.copy(levelPercent = null, lowWarning = true)))[0]
        assertEquals(StatusLevel.WARNING, lowUnknown.level)
        assertNull(lowUnknown.fraction)
        val unknown = DashboardFormat.gauges(s.copy(fuel = s.fuel.copy(levelPercent = null, lowWarning = null)))[0]
        assertEquals(StatusLevel.UNKNOWN, unknown.level)

        val over = DashboardFormat.gauges(ice.copy(fuel = ice.fuel.copy(levelPercent = 140)))[0]
        assertEquals(1f, over.fraction!!, 0f)
        assertEquals(100, over.target)
        val noRange = DashboardFormat.gauges(s.copy(range = s.range.copy(total = null)))[0]
        assertEquals("Autonomía: ${StatusFormat.NO_READING}", noRange.secondary)
    }

    /** CA9 de #27 (QT21-3): la 12 V solo es «Problema» con los avisos del coche que llegan. */
    @Test
    fun batteryGaugeLevels() {
        assertEquals(StatusLevel.PROBLEM, DashboardFormat.gauges(ice)[1].level)
        val forty = hev.copy(battery12v = hev.battery12v.copy(percent = 40, autoCutPreWarning = false, failWarning = false))
        val ok = DashboardFormat.gauges(forty)[1]
        assertEquals(StatusLevel.OK, ok.level)
        assertEquals("40 %", ok.value)
        assertEquals(0.4f, ok.fraction!!, 0.0001f)
        assertNull(ok.secondary)
        val fail = forty.copy(battery12v = forty.battery12v.copy(failWarning = true))
        assertEquals(StatusLevel.PROBLEM, DashboardFormat.gauges(fail)[1].level)
        val unknown = forty.copy(battery12v = forty.battery12v.copy(percent = null))
        assertEquals(StatusLevel.UNKNOWN, DashboardFormat.gauges(unknown)[1].level)

        // no_ccs2 no envía el fallo de la 12 V: aunque se colara, no cuenta.
        val stray = noCcs2.copy(battery12v = noCcs2.battery12v.copy(failWarning = true))
        assertEquals(StatusLevel.OK, DashboardFormat.gauges(stray)[1].level)
        assertEquals("65 %", DashboardFormat.gauges(stray)[1].value)
    }

    /** CA10 de #27: el contador va de 0 al valor y acaba igual que `StatusFormat.percent`. */
    @Test
    fun gaugeValueAtProgress() {
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 62))
        val fuel = DashboardFormat.gauges(s)[0]
        assertEquals("0 %", DashboardFormat.gaugeValueAt(fuel, 0f))
        assertEquals("31 %", DashboardFormat.gaugeValueAt(fuel, 0.5f))
        assertEquals(StatusFormat.percent(62), DashboardFormat.gaugeValueAt(fuel, 1f))
        assertEquals("62 %", DashboardFormat.gaugeValueAt(fuel, 3f))
        val none = DashboardFormat.gauges(null)[0]
        assertEquals(StatusFormat.NO_READING, DashboardFormat.gaugeValueAt(none, 0.3f))
    }

    /** CA10 de #27: TalkBack lee siempre el valor final, con la autonomía y el nivel si es aviso o problema. */
    @Test
    fun gaugeDescriptionFinalValue() {
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 62, lowWarning = true), range = ice.range.copy(total = 540.0))
        val (fuel, battery) = DashboardFormat.gauges(s)
        assertEquals("Combustible: 62 %. Autonomía: 540 km. Aviso.", DashboardFormat.gaugeDescription(fuel))
        assertTrue(DashboardFormat.gaugeDescription(battery).endsWith(" Problema."))
        val ok = DashboardFormat.gauges(s.copy(fuel = s.fuel.copy(lowWarning = false)))[0]
        assertEquals("Combustible: 62 %. Autonomía: 540 km.", DashboardFormat.gaugeDescription(ok))
        assertEquals("Batería de 12 V: sin lectura.", DashboardFormat.gaugeDescription(DashboardFormat.gauges(null)[1]))
    }

    /** CA11 de #27 (S6). */
    @Test
    fun gaugeHidesValues() {
        val gauges = DashboardFormat.gauges(ice)
        assertEquals("Gauge(kind=FUEL, level=OK)", gauges[0].toString())
        assertEquals("Gauge(kind=BATTERY_12V, level=PROBLEM)", gauges[1].toString())
        val text = gauges.joinToString(" ")
        assertFalse(text.any { it.isDigit() && it != '1' && it != '2' })
        assertFalse(text.contains("%"))
        assertFalse(text.contains("km"))
        assertFalse(text.contains("Autonom"))
    }

    @Test
    fun odometerHeadline() {
        assertEquals(Headline(DashboardFormat.LABEL_ODOMETER, "54.321 km", StatusLevel.INFO), DashboardFormat.odometer(ice))
        val none = DashboardFormat.odometer(ice.copy(odometerKm = null))
        assertEquals(StatusLevel.UNKNOWN, none.level)
        assertEquals(StatusFormat.NO_READING, none.value)
        assertEquals("Headline(label=Odómetro, level=INFO)", DashboardFormat.odometer(ice).toString())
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

    /** CA13 (S6): ni el valor ni la fracción ni el resumen salen en un toString. */
    @Test
    fun toStringsHideValues() {
        val text = (listOf(DashboardFormat.odometer(ice)) + DashboardFormat.cards(ice) + DashboardFormat.cards(hev))
            .joinToString(" ") { it.toString() }
        assertFalse("dígito en un toString", text.any { it.isDigit() && it != '1' && it != '2' })
        assertFalse(text.contains("35"))
        assertFalse(text.contains("km"))
        assertFalse(text.contains("aceite"))
        assertFalse(text.contains("°C"))
        assertEquals("Headline(label=Odómetro, level=INFO)", DashboardFormat.odometer(ice).toString())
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
