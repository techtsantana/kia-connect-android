package io.github.techtsantana.kiaconnect.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RedactorTest {

    // VIN de prueba obviamente ficticio (lleva "I", que un VIN real no admite).
    private val testVin = "TESTVIN0000001234"

    @Test fun vinKeepsOnlyLastFour() = assertEquals("***1234", Redactor.vin(testVin))

    @Test fun vinNullIsMasked() = assertEquals("***", Redactor.vin(null))

    @Test fun vinEmptyIsMasked() = assertEquals("***", Redactor.vin(""))

    @Test fun vinBlankIsMasked() = assertEquals("***", Redactor.vin("   "))

    @Test fun vinShorterThanFourIsMasked() = assertEquals("***", Redactor.vin("abc"))

    @Test fun vinDoesNotLeakFirstThirteenChars() = assertFalse(Redactor.vin(testVin).contains(testVin.take(13)))

    @Test fun coordinatesAreRedacted() = assertEquals("<redactado>", Redactor.coordinates(40.4, -3.7))

    @Test fun nullCoordinatesAreRedacted() = assertEquals("<redactado>", Redactor.coordinates(null, null))

    @Test fun secretIsRedacted() = assertEquals("<redactado>", Redactor.secret("t"))

    @Test fun secretAbcIsRedacted() = assertEquals("<redactado>", Redactor.secret("abc"))

    @Test fun nullSecretIsEmpty() = assertEquals("<vacío>", Redactor.secret(null))

    @Test fun idKeepsLastFour() = assertEquals("id:abcd", Redactor.id("00000000-0000-0000-0000-00000000abcd"))

    @Test fun shortIdIsMasked() = assertEquals("id:***", Redactor.id("abc"))

    @Test fun nullIdIsMasked() = assertEquals("id:***", Redactor.id(null))

    @Test fun blankIdIsMasked() = assertEquals("id:***", Redactor.id("        "))

    @Test fun emailKeepsFirstLetterOnly() = assertEquals("a***@***", Redactor.email("ana@example.com"))

    @Test fun emailWithoutAtIsRedacted() = assertEquals("<redactado>", Redactor.email("x"))

    @Test fun nullEmailIsRedacted() = assertEquals("<redactado>", Redactor.email(null))

    @Test fun emailWithEmptyLocalPartIsRedacted() = assertEquals("<redactado>", Redactor.email("@example.com"))
}
