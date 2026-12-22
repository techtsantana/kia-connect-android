package io.github.techtsantana.kiaconnect.core.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA9 de #36: solo pasan los nombres hechos con palabras conocidas. Todos los ejemplos son inventados. */
class FieldVocabularyTest {

    @Test
    fun unknownWordsAreHidden() {
        // En una sola cadena: la regla kia-fingerprint-triplet de gitleaks marcaría una lista de textos.
        val adverse = "TESTVIN0000001234 1234BCD Dec22 Lunes22Diciembre MadridCentro TestUser Lat40 Tel34 " +
            "AbCdEfGhIjKlMnOp XYZ VINNumber EVDTE 12345 fuel fuelLevel Fuel_Level Fuel.Level Fuel-Level test@test.invalid " +
            "00000000-0000-0000-0000-000000000001 Row12 FuelX OpenÑ Ｆuel"
        for (key in adverse.split(' ')) assertFalse(key, FieldVocabulary.isKnown(key))

        // Espacios, saltos de línea (también al final), vacío, demasiado largo.
        for (key in listOf("", " ", "Fuel ", "Fuel\n", "Fuel\nLevel", "Fuel\u200BLevel", "Fuel".repeat(8))) {
            assertFalse("clave con forma rara", FieldVocabulary.isKnown(key))
        }
        assertFalse("clave enorme", FieldVocabulary.isKnown("Fuel".repeat(250_000)))
    }

    @Test
    fun knownFieldNamesPass() {
        for (name in "FineDust Row1 HVAC DTE FuelLevel BatteryManagement GeoCoord".split(' ')) {
            assertTrue(name, FieldVocabulary.isKnown(name))
        }
        val hidden = StatusPath.entries.filterNot { entry -> entry.path.split('.').all(FieldVocabulary::isKnown) }
        assertEquals(emptyList<StatusPath>(), hidden)
    }

    /** Hueco conocido y aceptado: una clave hecha solo con palabras de la lista, con una cifra como mucho. */
    @Test
    fun knownGap() {
        assertTrue(FieldVocabulary.isKnown("SunMon"))
        assertTrue(FieldVocabulary.isKnown("Mon7"))
        // Con dos cifras (un día del mes, un año) ya no.
        assertFalse(FieldVocabulary.isKnown("Mon17"))
        assertFalse(FieldVocabulary.isKnown("Year2020"))
    }
}
