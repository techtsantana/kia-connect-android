package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.Door
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.Fixtures
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.StatusField
import io.github.techtsantana.kiaconnect.core.api.Tire
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.ui.theme.LevelBand
import io.github.techtsantana.kiaconnect.ui.theme.StatusLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/** CA3, CA6, CA7, CA8 y CA13 de #21: DashboardFormat con las fixtures sintéticas. CA5-CA9 de #29: escalones y avisos. */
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
        val gauges = DashboardFormat.gauges(null, EngineType.UNKNOWN)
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

    /** CA8 de #27; desde #29 (Q5) la autonomía sale del anillo: la secundaria es null y la cifra va en `figures`. */
    @Test
    fun fuelGaugeWithRange() {
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 82, lowWarning = false), range = ice.range.copy(total = 540.0))
        val fuel = DashboardFormat.gauges(s, EngineType.UNKNOWN)[0]
        assertEquals("82 %", fuel.value)
        assertEquals(0.82f, fuel.fraction!!, 0.0001f)
        assertNull(fuel.secondary)
        assertEquals(82, fuel.target)
        assertEquals(StatusLevel.OK, fuel.level)
        assertEquals(LevelBand.HIGH, fuel.band)
        assertEquals("Depósito alto", fuel.bandText)

        val low = DashboardFormat.gauges(s.copy(fuel = s.fuel.copy(lowWarning = true)), EngineType.UNKNOWN)[0]
        assertEquals(StatusLevel.WARNING, low.level)
        val lowUnknown = DashboardFormat.gauges(s.copy(fuel = s.fuel.copy(levelPercent = null, lowWarning = true)), EngineType.UNKNOWN)[0]
        assertEquals(StatusLevel.WARNING, lowUnknown.level)
        assertNull(lowUnknown.fraction)
        val unknown = DashboardFormat.gauges(s.copy(fuel = s.fuel.copy(levelPercent = null, lowWarning = null)), EngineType.UNKNOWN)[0]
        assertEquals(StatusLevel.UNKNOWN, unknown.level)

        val over = DashboardFormat.gauges(ice.copy(fuel = ice.fuel.copy(levelPercent = 140)), EngineType.UNKNOWN)[0]
        assertEquals(1f, over.fraction!!, 0f)
        assertEquals(100, over.target)
        val noRange = DashboardFormat.gauges(s.copy(range = s.range.copy(total = null)), EngineType.UNKNOWN)[0]
        assertNull(noRange.secondary)
        assertEquals(LevelBand.HIGH, noRange.band)
    }

    /** CA8 de #27 trasladado (Q5 de #29): la autonomía como cifra propia, con su escalón. */
    @Test
    fun figuresRange() {
        val s = ice.copy(range = ice.range.copy(total = 540.0))
        val (range, odometer) = DashboardFormat.figures(s)
        assertEquals(DashboardFormat.LABEL_RANGE, range.label)
        assertEquals("540 km", range.value)
        assertEquals(StatusLevel.INFO, range.level)
        assertEquals(LevelBand.HIGH, range.band)
        assertEquals("Autonomía amplia", range.bandText)
        assertEquals(DashboardFormat.odometer(s), odometer)

        val low = DashboardFormat.figures(s.copy(range = s.range.copy(total = 45.0)))[0]
        assertEquals(LevelBand.CRITICAL, low.band)
        assertEquals("Autonomía muy baja", low.bandText)

        val none = DashboardFormat.figures(s.copy(range = s.range.copy(total = null)))[0]
        assertEquals(StatusFormat.NO_READING, none.value)
        assertEquals(StatusLevel.UNKNOWN, none.level)
        assertNull(none.band)
        assertNull(none.bandText)

        val empty = DashboardFormat.figures(null)
        assertEquals(listOf(DashboardFormat.LABEL_RANGE, DashboardFormat.LABEL_ODOMETER), empty.map { it.label })
        assertTrue(empty.all { it.value == StatusFormat.NO_READING && it.level == StatusLevel.UNKNOWN && it.band == null })
    }

    /** CA7 de #29: el escalón del anillo es el peor entre depósito y autonomía. */
    @Test
    fun fuelBandCombinesRange() {
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 82, lowWarning = false), range = ice.range.copy(total = 40.0))
        val fuel = DashboardFormat.gauges(s, EngineType.UNKNOWN)[0]
        assertEquals(LevelBand.CRITICAL, fuel.band)
        assertEquals("Autonomía muy baja", fuel.bandText)
        assertEquals(StatusLevel.OK, fuel.level)

        val reserve = s.copy(fuel = s.fuel.copy(levelPercent = 12), range = s.range.copy(total = 300.0))
        assertEquals(LevelBand.CRITICAL, DashboardFormat.gauges(reserve, EngineType.UNKNOWN)[0].band)
        assertEquals("Depósito muy bajo", DashboardFormat.gauges(reserve, EngineType.UNKNOWN)[0].bandText)

        val medium = s.copy(fuel = s.fuel.copy(levelPercent = 60), range = s.range.copy(total = 250.0))
        assertEquals(LevelBand.MEDIUM, DashboardFormat.gauges(medium, EngineType.UNKNOWN)[0].band)
        assertEquals("Depósito medio", DashboardFormat.gauges(medium, EngineType.UNKNOWN)[0].bandText)

        val noReading = s.copy(fuel = s.fuel.copy(levelPercent = null), range = s.range.copy(total = null))
        assertNull(DashboardFormat.gauges(noReading, EngineType.UNKNOWN)[0].band)
        assertNull(DashboardFormat.gauges(noReading, EngineType.UNKNOWN)[0].bandText)
    }

    /** CA7 de #29: el aviso del coche fuerza como mínimo LOW, aunque el depósito diga otra cosa. */
    @Test
    fun lowWarningForcesLow() {
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 80, lowWarning = true), range = ice.range.copy(total = 540.0))
        val fuel = DashboardFormat.gauges(s, EngineType.UNKNOWN)[0]
        assertEquals(LevelBand.LOW, fuel.band)
        assertEquals("Depósito bajo", fuel.bandText)
        assertEquals(StatusLevel.WARNING, fuel.level)

        val worse = s.copy(fuel = s.fuel.copy(levelPercent = 10))
        assertEquals(LevelBand.CRITICAL, DashboardFormat.gauges(worse, EngineType.UNKNOWN)[0].band)
        val unknown = s.copy(fuel = s.fuel.copy(levelPercent = null), range = s.range.copy(total = null))
        assertEquals(LevelBand.LOW, DashboardFormat.gauges(unknown, EngineType.UNKNOWN)[0].band)
    }

    /** CA7 de #29. */
    @Test
    fun fuelAlertCases() {
        assertNull(DashboardFormat.fuelAlert(null, EngineType.UNKNOWN))
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 62, lowWarning = false), range = ice.range.copy(total = 540.0))
        assertNull(DashboardFormat.fuelAlert(s, EngineType.UNKNOWN))

        val car = DashboardFormat.fuelAlert(s.copy(fuel = s.fuel.copy(levelPercent = 60, lowWarning = true)), EngineType.UNKNOWN)!!
        assertEquals(StatusLevel.WARNING, car.level)
        assertEquals(FUEL_TITLE, car.title)
        assertEquals("Depósito: 60 % · autonomía: 540 km (aviso del coche)", car.text)

        val byPercent = DashboardFormat.fuelAlert(s.copy(fuel = s.fuel.copy(levelPercent = 12), range = s.range.copy(total = 300.0)), EngineType.UNKNOWN)!!
        assertEquals(StatusLevel.PROBLEM, byPercent.level)
        assertEquals(FUEL_TITLE, byPercent.title)
        assertEquals("Depósito: 12 % · autonomía: 300 km", byPercent.text)

        val bothCritical = DashboardFormat.fuelAlert(
            s.copy(fuel = s.fuel.copy(levelPercent = 8, lowWarning = true), range = s.range.copy(total = 30.0)),
            EngineType.UNKNOWN,
        )!!
        assertEquals(StatusLevel.PROBLEM, bothCritical.level)
        assertEquals(FUEL_TITLE, bothCritical.title)
        assertEquals("Depósito: 8 % · autonomía: 30 km (aviso del coche)", bothCritical.text)

        val blind = s.copy(fuel = s.fuel.copy(levelPercent = null, lowWarning = true), range = s.range.copy(total = null))
        assertEquals(FuelAlert(StatusLevel.WARNING, FUEL_TITLE, "Aviso del coche"), DashboardFormat.fuelAlert(blind, EngineType.UNKNOWN))

        // #33: el aviso sale con el rojo, justo por debajo de cada límite, y no en el límite.
        val fuelEdge = DashboardFormat.fuelAlert(s.copy(fuel = s.fuel.copy(levelPercent = 29)), EngineType.UNKNOWN)!!
        assertEquals(StatusLevel.PROBLEM, fuelEdge.level)
        assertNull(DashboardFormat.fuelAlert(s.copy(fuel = s.fuel.copy(levelPercent = 30)), EngineType.UNKNOWN))
        assertEquals(StatusLevel.PROBLEM, DashboardFormat.fuelAlert(s.copy(range = s.range.copy(total = 99.9)), EngineType.UNKNOWN)!!.level)
        assertNull(DashboardFormat.fuelAlert(s.copy(range = s.range.copy(total = 100.0)), EngineType.UNKNOWN))

        // Ningún texto repite el título.
        for (alert in listOf(car, byPercent, bothCritical)) assertFalse(alert.text.contains(alert.title))
    }

    /** Segunda ronda de #29 (menor 3 del reviewer): si solo falla la autonomía, el aviso se titula «Autonomía baja». */
    @Test
    fun fuelAlertRangeOnlyTitle() {
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 62, lowWarning = false), range = ice.range.copy(total = 40.0))
        val byRange = DashboardFormat.fuelAlert(s, EngineType.UNKNOWN)!!
        assertEquals(StatusLevel.PROBLEM, byRange.level)
        assertEquals(RANGE_TITLE, byRange.title)
        assertEquals("Depósito: 62 % · autonomía: 40 km", byRange.text)
        assertFalse(byRange.text.contains(RANGE_TITLE))

        val noPercent = DashboardFormat.fuelAlert(s.copy(fuel = s.fuel.copy(levelPercent = null), range = s.range.copy(total = 20.0)), EngineType.UNKNOWN)!!
        assertEquals(RANGE_TITLE, noPercent.title)
        assertEquals("Autonomía: 20 km", noPercent.text)

        // Con el aviso del coche o con el depósito también en CRITICAL, el título vuelve a «Combustible bajo».
        assertEquals(FUEL_TITLE, DashboardFormat.fuelAlert(s.copy(fuel = s.fuel.copy(lowWarning = true)), EngineType.UNKNOWN)!!.title)
        assertEquals(FUEL_TITLE, DashboardFormat.fuelAlert(s.copy(fuel = s.fuel.copy(levelPercent = 10)), EngineType.UNKNOWN)!!.title)
    }

    /** CA1 de #43: un eléctrico no tiene anillo ni aviso de combustible, mande lo que mande el coche en esos campos. */
    @Test
    fun electricHasNoFuel() {
        assertEquals(listOf(GaugeKind.BATTERY_12V), DashboardFormat.gauges(null, EngineType.EV).map { it.kind })
        assertNull(DashboardFormat.fuelAlert(null, EngineType.EV))

        val zero = emptyTank()
        for (range in listOf(100.0, 420.0, null)) {
            for (lowWarning in listOf(false, true, null)) {
                val s = zero.copy(fuel = zero.fuel.copy(lowWarning = lowWarning), range = zero.range.copy(total = range))
                val gauges = DashboardFormat.gauges(s, EngineType.EV)
                assertEquals(listOf(GaugeKind.BATTERY_12V), gauges.map { it.kind })
                // El anillo de 12 V es el mismo que en los demás motores.
                assertEquals(DashboardFormat.gauges(s, EngineType.UNKNOWN)[1], gauges.single())
                assertNull("autonomía $range, aviso $lowWarning", DashboardFormat.fuelAlert(s, EngineType.EV))
            }
        }
    }

    /** CA2 de #43: con poca autonomía un eléctrico sí avisa, sin nombrar el depósito ni el aviso de combustible del coche. */
    @Test
    fun electricLowRangeAlert() {
        val zero = emptyTank()
        for (percent in listOf(0, 80, null)) {
            for (lowWarning in listOf(false, true, null)) {
                val s = zero.copy(
                    fuel = zero.fuel.copy(levelPercent = percent, lowWarning = lowWarning),
                    range = zero.range.copy(total = 45.0),
                )
                assertEquals(
                    FuelAlert(StatusLevel.PROBLEM, RANGE_TITLE, "Autonomía: 45 km"),
                    DashboardFormat.fuelAlert(s, EngineType.EV),
                )
            }
        }
        val edge = zero.copy(range = zero.range.copy(total = 99.9))
        assertEquals("Autonomía: 99,9 km", DashboardFormat.fuelAlert(edge, EngineType.EV)!!.text)
    }

    /**
     * CA4 de #43: los demás motores siguen como estaban, también con el aviso del coche y el depósito alto o sin lectura.
     * El gasóleo no se distingue: llega como ICE.
     */
    @Test
    fun otherEnginesUnchanged() {
        val readings = STATUS_FIXTURES.map { status(it) }
        for (engine in OTHER_ENGINES) {
            assertEquals(DashboardFormat.gauges(null, EngineType.UNKNOWN), DashboardFormat.gauges(null, engine))
            for (s in readings + readings.map { it.copy(fuel = it.fuel.copy(levelPercent = 0)) }) {
                val gauges = DashboardFormat.gauges(s, engine)
                assertEquals(listOf(GaugeKind.FUEL, GaugeKind.BATTERY_12V), gauges.map { it.kind })
                assertEquals(DashboardFormat.gauges(s, EngineType.UNKNOWN), gauges)
                assertEquals(DashboardFormat.fuelAlert(s, EngineType.UNKNOWN), DashboardFormat.fuelAlert(s, engine))
            }

            // Un cero de verdad sigue avisando.
            val zero = emptyTank()
            assertEquals("$engine", "0 %", DashboardFormat.gauges(zero, engine)[0].value)
            assertEquals("$engine", LevelBand.CRITICAL, DashboardFormat.gauges(zero, engine)[0].band)
            assertEquals(
                "$engine",
                FuelAlert(StatusLevel.PROBLEM, FUEL_TITLE, "Depósito: 0 % · autonomía: 420 km"),
                DashboardFormat.fuelAlert(zero, engine),
            )

            // Aviso del propio coche con autonomía de sobra: depósito por encima de 30 y depósito sin lectura.
            val warned = ice.copy(fuel = ice.fuel.copy(levelPercent = 60, lowWarning = true), range = ice.range.copy(total = 540.0))
            assertEquals("$engine", StatusLevel.WARNING, DashboardFormat.gauges(warned, engine)[0].level)
            assertEquals("$engine", LevelBand.LOW, DashboardFormat.gauges(warned, engine)[0].band)
            assertEquals(
                "$engine",
                FuelAlert(StatusLevel.WARNING, FUEL_TITLE, "Depósito: 60 % · autonomía: 540 km (aviso del coche)"),
                DashboardFormat.fuelAlert(warned, engine),
            )
            val blind = warned.copy(fuel = warned.fuel.copy(levelPercent = null))
            assertEquals("$engine", StatusLevel.WARNING, DashboardFormat.gauges(blind, engine)[0].level)
            assertEquals("$engine", LevelBand.LOW, DashboardFormat.gauges(blind, engine)[0].band)
            assertEquals(
                "$engine",
                FuelAlert(StatusLevel.WARNING, FUEL_TITLE, "Autonomía: 540 km (aviso del coche)"),
                DashboardFormat.fuelAlert(blind, engine),
            )
        }
    }

    /** Segunda ronda de #29 (importante 1 del reviewer): con aviso y escalón, la insignia es la del escalón. */
    @Test
    fun gaugeBadgeChoice() {
        val base = ice.copy(range = ice.range.copy(total = 540.0))
        val warnCritical = DashboardFormat.gauges(base.copy(fuel = base.fuel.copy(levelPercent = 12, lowWarning = true)), EngineType.UNKNOWN)[0]
        assertEquals(StatusLevel.WARNING, warnCritical.level)
        assertEquals(LevelBand.CRITICAL, warnCritical.band)
        assertEquals(GaugeBadge.BAND, DashboardFormat.gaugeBadge(warnCritical))
        assertEquals("Depósito muy bajo", warnCritical.bandText)

        val warnLow = DashboardFormat.gauges(base.copy(fuel = base.fuel.copy(levelPercent = 40, lowWarning = true)), EngineType.UNKNOWN)[0]
        assertEquals(StatusLevel.WARNING, warnLow.level)
        assertEquals(LevelBand.LOW, warnLow.band)
        assertEquals(GaugeBadge.BAND, DashboardFormat.gaugeBadge(warnLow))
        assertEquals("Depósito bajo", warnLow.bandText)

        // Problema: siempre el nivel (la 12 V con aviso del coche no tiene escalón).
        assertEquals(GaugeBadge.LEVEL, DashboardFormat.gaugeBadge(DashboardFormat.gauges(ice, EngineType.UNKNOWN)[1]))
        val forcedProblem = warnLow.copy(level = StatusLevel.PROBLEM)
        assertEquals(GaugeBadge.LEVEL, DashboardFormat.gaugeBadge(forcedProblem))
        // Aviso sin escalón: el nivel. OK con escalón: el escalón. Sin nada: ninguna.
        assertEquals(GaugeBadge.LEVEL, DashboardFormat.gaugeBadge(warnLow.copy(band = null, bandText = null)))
        val ok = DashboardFormat.gauges(base.copy(fuel = base.fuel.copy(levelPercent = 62, lowWarning = false)), EngineType.UNKNOWN)[0]
        assertEquals(GaugeBadge.BAND, DashboardFormat.gaugeBadge(ok))
        assertEquals(GaugeBadge.NONE, DashboardFormat.gaugeBadge(DashboardFormat.gauges(null, EngineType.UNKNOWN)[0]))
    }

    @Test
    fun freshnessCases() {
        val zone = ZoneOffset.UTC
        val now = Instant.parse("2026-12-21T10:32:00Z").toEpochMilli()
        assertEquals(Freshness(StatusFormat.UNKNOWN_TIME, null), DashboardFormat.freshness(null, now, zone))
        val fresh = DashboardFormat.freshness(Instant.parse("2026-12-21T10:20:00Z"), now, zone)
        assertEquals("hace 12 min", fresh.age)
        assertEquals("21/12/2026 10:20", fresh.at)
        assertEquals("ahora", DashboardFormat.freshness(Instant.ofEpochMilli(now), now, zone).age)
        assertEquals("hace 2 días", DashboardFormat.freshness(Instant.parse("2026-12-19T10:00:00Z"), now, zone).age)
    }

    /** CA6 de #29 (Q1 = a, S1): escalón orientativo de la 12 V sin tocar el nivel; con cualquier aviso, sin escalón. */
    @Test
    fun batteryBandOrientative() {
        val forty = hev.copy(battery12v = hev.battery12v.copy(percent = 40, autoCutPreWarning = false, failWarning = false))
        val gauge = DashboardFormat.gauges(forty, EngineType.UNKNOWN)[1]
        assertEquals(StatusLevel.OK, gauge.level)
        assertEquals(LevelBand.CRITICAL, gauge.band)
        assertEquals("Carga muy baja (orientativo)", gauge.bandText)
        val card = DashboardFormat.cards(forty).single { it.kind == BlockKind.BATTERY_12V }
        assertEquals(StatusLevel.OK, card.level)
        assertEquals("40 %", card.summary)
        assertEquals(LevelBand.CRITICAL, card.band)
        assertEquals("Carga muy baja (orientativo)", card.bandText)

        for (warned in listOf(
            forty.copy(battery12v = forty.battery12v.copy(failWarning = true)),
            forty.copy(battery12v = forty.battery12v.copy(percent = 95, autoCutPreWarning = true)),
        )) {
            assertEquals(StatusLevel.PROBLEM, DashboardFormat.gauges(warned, EngineType.UNKNOWN)[1].level)
            assertNull(DashboardFormat.gauges(warned, EngineType.UNKNOWN)[1].band)
            assertNull(DashboardFormat.gauges(warned, EngineType.UNKNOWN)[1].bandText)
            val warnedCard = DashboardFormat.cards(warned).single { it.kind == BlockKind.BATTERY_12V }
            assertEquals(StatusLevel.PROBLEM, warnedCard.level)
            assertNull(warnedCard.band)
            assertNull(warnedCard.bandText)
        }

        val medium = forty.copy(battery12v = forty.battery12v.copy(percent = 75))
        assertEquals(LevelBand.MEDIUM, DashboardFormat.gauges(medium, EngineType.UNKNOWN)[1].band)
        val high = forty.copy(battery12v = forty.battery12v.copy(percent = 90))
        assertEquals("Carga alta (orientativo)", DashboardFormat.gauges(high, EngineType.UNKNOWN)[1].bandText)
        val unknown = forty.copy(battery12v = forty.battery12v.copy(percent = null))
        assertNull(DashboardFormat.gauges(unknown, EngineType.UNKNOWN)[1].band)
        assertNull(DashboardFormat.cards(unknown).single { it.kind == BlockKind.BATTERY_12V }.band)
        // El resto de tarjetas no lleva escalón.
        assertTrue(DashboardFormat.cards(forty).filter { it.kind != BlockKind.BATTERY_12V }.all { it.band == null && it.bandText == null })
    }

    /** CA8 de #29: TalkBack lee el escalón tras el valor. */
    @Test
    fun gaugeDescriptionHasBand() {
        val s = ice.copy(
            fuel = ice.fuel.copy(levelPercent = 12, lowWarning = false),
            range = ice.range.copy(total = 300.0),
            battery12v = ice.battery12v.copy(percent = 75, autoCutPreWarning = false, failWarning = false),
        )
        val (fuel, battery) = DashboardFormat.gauges(s, EngineType.UNKNOWN)
        assertEquals("Combustible: 12 %. Depósito muy bajo.", DashboardFormat.gaugeDescription(fuel))
        assertEquals("Batería de 12 V: 75 %. Carga media (orientativo).", DashboardFormat.gaugeDescription(battery))
    }

    /** CA9 de #29 (S6): ni el escalón ni su texto salen en un toString. */
    @Test
    fun toStringsHideBands() {
        val s = ice.copy(
            fuel = ice.fuel.copy(levelPercent = 12, lowWarning = true),
            range = ice.range.copy(total = 40.0),
            battery12v = ice.battery12v.copy(percent = 40, autoCutPreWarning = false, failWarning = false),
        )
        val alert = DashboardFormat.fuelAlert(s, EngineType.UNKNOWN)!!
        val freshness = DashboardFormat.freshness(Instant.parse("2026-12-21T10:20:00Z"), 1_800_000_000_000, ZoneOffset.UTC)
        val objects = DashboardFormat.gauges(s, EngineType.UNKNOWN) + DashboardFormat.figures(s) + DashboardFormat.cards(s) + alert + freshness
        val text = objects.joinToString(" ") { it.toString() }
        // La etiqueta «Autonomía» sí sale (como la de «Odómetro»): es el nombre de la cifra, no su valor.
        for (needle in LevelBand.entries.map { it.name } + listOf("Depósito muy bajo", "orientativo") + listOf("muy baja", "Combustible bajo")) {
            assertFalse("toString con $needle", text.contains(needle))
        }
        assertFalse("dígito en un toString", text.any { it.isDigit() && it != '1' && it != '2' })
        assertFalse(text.contains("km"))
        assertFalse(text.contains("%"))
        assertEquals("FuelAlert(level=PROBLEM)", alert.toString())
        assertEquals("Freshness(<redactado>)", freshness.toString())
        assertEquals("DashboardCard(kind=BATTERY_12V, level=OK)", DashboardFormat.cards(s)[3].toString())
    }

    /** CA9 de #27 (QT21-3): la 12 V solo es «Problema» con los avisos del coche que llegan. */
    @Test
    fun batteryGaugeLevels() {
        assertEquals(StatusLevel.PROBLEM, DashboardFormat.gauges(ice, EngineType.UNKNOWN)[1].level)
        val forty = hev.copy(battery12v = hev.battery12v.copy(percent = 40, autoCutPreWarning = false, failWarning = false))
        val ok = DashboardFormat.gauges(forty, EngineType.UNKNOWN)[1]
        assertEquals(StatusLevel.OK, ok.level)
        assertEquals("40 %", ok.value)
        assertEquals(0.4f, ok.fraction!!, 0.0001f)
        assertNull(ok.secondary)
        val fail = forty.copy(battery12v = forty.battery12v.copy(failWarning = true))
        assertEquals(StatusLevel.PROBLEM, DashboardFormat.gauges(fail, EngineType.UNKNOWN)[1].level)
        val unknown = forty.copy(battery12v = forty.battery12v.copy(percent = null))
        assertEquals(StatusLevel.UNKNOWN, DashboardFormat.gauges(unknown, EngineType.UNKNOWN)[1].level)

        // no_ccs2 no envía el fallo de la 12 V: aunque se colara, no cuenta.
        val stray = noCcs2.copy(battery12v = noCcs2.battery12v.copy(failWarning = true))
        assertEquals(StatusLevel.OK, DashboardFormat.gauges(stray, EngineType.UNKNOWN)[1].level)
        assertEquals("65 %", DashboardFormat.gauges(stray, EngineType.UNKNOWN)[1].value)

        // #29: el escalón orientativo, sin cambiar ningún nivel de arriba.
        assertNull(DashboardFormat.gauges(ice, EngineType.UNKNOWN)[1].band)
        assertEquals(LevelBand.CRITICAL, ok.band)
        assertNull(DashboardFormat.gauges(fail, EngineType.UNKNOWN)[1].band)
        assertEquals(LevelBand.LOW, DashboardFormat.gauges(stray, EngineType.UNKNOWN)[1].band)
    }

    /** CA10 de #27: el contador va de 0 al valor y acaba igual que `StatusFormat.percent`. */
    @Test
    fun gaugeValueAtProgress() {
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 62))
        val fuel = DashboardFormat.gauges(s, EngineType.UNKNOWN)[0]
        assertEquals("0 %", DashboardFormat.gaugeValueAt(fuel, 0f))
        assertEquals("31 %", DashboardFormat.gaugeValueAt(fuel, 0.5f))
        assertEquals(StatusFormat.percent(62), DashboardFormat.gaugeValueAt(fuel, 1f))
        assertEquals("62 %", DashboardFormat.gaugeValueAt(fuel, 3f))
        val none = DashboardFormat.gauges(null, EngineType.UNKNOWN)[0]
        assertEquals(StatusFormat.NO_READING, DashboardFormat.gaugeValueAt(none, 0.3f))
    }

    /**
     * CA10 de #27: TalkBack lee siempre el valor final y el nivel si es aviso o problema. Desde #29 (Q5) la autonomía ya
     * no va en el anillo (se lee en su cifra) y entra el escalón.
     */
    @Test
    fun gaugeDescriptionFinalValue() {
        val s = ice.copy(fuel = ice.fuel.copy(levelPercent = 82, lowWarning = true), range = ice.range.copy(total = 540.0))
        val (fuel, battery) = DashboardFormat.gauges(s, EngineType.UNKNOWN)
        assertEquals("Combustible: 82 %. Depósito bajo. Aviso.", DashboardFormat.gaugeDescription(fuel))
        assertTrue(DashboardFormat.gaugeDescription(battery).endsWith(" Problema."))
        val ok = DashboardFormat.gauges(s.copy(fuel = s.fuel.copy(lowWarning = false)), EngineType.UNKNOWN)[0]
        assertEquals("Combustible: 82 %. Depósito alto.", DashboardFormat.gaugeDescription(ok))
        assertEquals("Batería de 12 V: sin lectura.", DashboardFormat.gaugeDescription(DashboardFormat.gauges(null, EngineType.UNKNOWN)[1]))
    }

    /** CA11 de #27 (S6). */
    @Test
    fun gaugeHidesValues() {
        val gauges = DashboardFormat.gauges(ice, EngineType.UNKNOWN)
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

        // #29: escalón solo sin avisos del coche.
        assertNull(DashboardFormat.cards(ice).single { it.kind == BlockKind.BATTERY_12V }.band)
        assertNull(DashboardFormat.cards(fail).single { it.kind == BlockKind.BATTERY_12V }.band)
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

    /** CA23 de #30 (P5, S19): sin el estado leído, el coche lleva rótulo; el botón solo se nombra cuando está. */
    @Test
    fun carNoticeOnlyWithoutReading() {
        assertEquals("Sin datos del coche: el dibujo no muestra su estado.", DashboardFormat.CAR_NOTICE)
        assertEquals("${DashboardFormat.CAR_NOTICE} Pulsa «Leer estado».", DashboardFormat.carNotice(Load.Idle))
        for (load in listOf(Load.Loading, Load.NoData) + Load.Failed("Sin conexión", DataAction.RETRY)) {
            assertEquals(DashboardFormat.CAR_NOTICE, DashboardFormat.carNotice(load))
        }
        assertNull(DashboardFormat.carNotice(Load.Loaded(ice, 1_000L)))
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
        const val FUEL_TITLE = "Combustible bajo"
        const val RANGE_TITLE = "Autonomía baja"
        val OTHER_ENGINES = listOf(EngineType.ICE, EngineType.HEV) + listOf(EngineType.PHEV, EngineType.UNKNOWN)
        val STATUS_FIXTURES = listOf("carstatus_latest_ice.json", "carstatus_latest_hev.json", "carstatus_latest_minimal.json") +
            listOf("carstatus_latest_no_ccs2.json", "carstatus_latest_sentinels.json")

        val CARD_ORDER = listOf(BlockKind.LOCKS, BlockKind.LIGHTS) + listOf(BlockKind.TIRES, BlockKind.BATTERY_12V) +
            listOf(BlockKind.CLIMATE, BlockKind.WARNINGS)
    }
}
