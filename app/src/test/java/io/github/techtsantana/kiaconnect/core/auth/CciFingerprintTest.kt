package io.github.techtsantana.kiaconnect.core.auth

import org.junit.Assert.assertEquals
import org.junit.Test

/** CA3: vectores sintéticos del plan de #6 (calculados con una reimplementación de upstream). */
class CciFingerprintTest {

    @Test
    fun knownAnswerEmptyBody() {
        assertEquals(EXPECTED_EMPTY, CciFingerprint.compute(TestProfiles.synthetic, TIMESTAMP, ""))
    }

    @Test
    fun knownAnswerBodyIgnoresWhitespace() {
        val spaced = "{\"accessToken\": \"a\",\n \"refreshToken\": \"b\"}"
        val compact = "{\"accessToken\":\"a\",\"refreshToken\":\"b\"}"
        val withAllAsciiWhitespace = "{\"accessToken\":\t\"a\",\r\n\u000B\u000C \"refreshToken\": \"b\"}"

        assertEquals(EXPECTED_BODY, CciFingerprint.compute(TestProfiles.synthetic, TIMESTAMP, spaced))
        assertEquals(EXPECTED_BODY, CciFingerprint.compute(TestProfiles.synthetic, TIMESTAMP, compact))
        assertEquals(EXPECTED_BODY, CciFingerprint.compute(TestProfiles.synthetic, TIMESTAMP, withAllAsciiWhitespace))
    }

    private companion object {
        const val TIMESTAMP = "1700000000000"
        const val EXPECTED_EMPTY = "711d257eef5ead99d42d77fb85d2a6cf2eaf23c599b7e573d97399f51eadaa71"
        const val EXPECTED_BODY = "8f837fa0c0007d8e4fba6ef3312085e05b7e836a8ec7e539741ca8035ea3a5a9"
    }
}
