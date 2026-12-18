package io.github.techtsantana.kiaconnect.core.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA9. */
class TokenSetCodecTest {

    private val cci = CciTokens(
        accessToken = "token-de-prueba-access",
        refreshToken = "token-de-prueba-refresh",
        exchangeableAccessToken = "token-de-prueba-exchangeable",
        exchangeableRefreshToken = "",
        nonCcsToken = "token-de-prueba-non-ccs",
        nonCcsRefreshToken = "token-de-prueba-non-ccs-refresh",
        idToken = "token-de-prueba-id",
    )

    @Test
    fun roundTrip() {
        val original = TokenSet(cci, "token-de-prueba-ccs", 1_234_567L)

        val decoded = TokenSetCodec.decode(TokenSetCodec.encode(original))

        assertNotNull(decoded)
        assertEquals(cci.accessToken, decoded!!.cci.accessToken)
        assertEquals(cci.refreshToken, decoded.cci.refreshToken)
        assertEquals(cci.exchangeableAccessToken, decoded.cci.exchangeableAccessToken)
        assertEquals(cci.exchangeableRefreshToken, decoded.cci.exchangeableRefreshToken)
        assertEquals(cci.nonCcsToken, decoded.cci.nonCcsToken)
        assertEquals(cci.nonCcsRefreshToken, decoded.cci.nonCcsRefreshToken)
        assertEquals(cci.idToken, decoded.cci.idToken)
        assertEquals("token-de-prueba-ccs", decoded.ccsAccessToken)
        assertEquals(1_234_567L, decoded.ccsValidUntilEpochMillis)
    }

    @Test
    fun rejectsBadInput() {
        val good = TokenSetCodec.encode(TokenSet(cci, "token-de-prueba-ccs", 1L))

        assertNull(TokenSetCodec.decode(good.replace("\"v\":1", "\"v\":2")))
        assertNull(TokenSetCodec.decode(good.replace("\"ccsAccessToken\"", "\"otro\"")))
        assertNull(TokenSetCodec.decode(good.replace("\"token-de-prueba-ccs\"", "\"\"")))
        assertNull(TokenSetCodec.decode("no es json"))
        assertNull(TokenSetCodec.decode("[]"))
        assertNull(TokenSetCodec.decode(good.replace("\"ccsValidUntilEpochMillis\":1", "\"ccsValidUntilEpochMillis\":\"1\"")))
    }

    @Test
    fun validUntilMarginAndFloor() {
        assertEquals(3_240_000L, TokenSet.validUntil(0, 3600))
        assertEquals(3_240_000L, TokenSet.validUntil(0, null))
        assertEquals(300_000L, TokenSet.validUntil(0, 100))
    }

    @Test
    fun graceWindow() {
        val tokens = TokenSet(cci, "token-de-prueba-ccs", 100_000L)

        assertTrue(tokens.isValidAt(89_999L))
        assertFalse(tokens.isValidAt(90_000L))
        assertFalse(tokens.isValidAt(100_000L))
    }
}
