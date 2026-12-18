package io.github.techtsantana.kiaconnect.core.auth

import io.github.techtsantana.kiaconnect.core.api.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** CA7. */
class CciResponseParserTest {

    @Test
    fun cciTokensHasSevenFields() {
        val tokens = CciResponseParser.parseCciTokens(Fixtures.read("cci_token_response.json"))

        assertNotNull(tokens)
        assertEquals("token-de-prueba-access", tokens!!.accessToken)
        assertEquals("token-de-prueba-refresh", tokens.refreshToken)
        assertEquals("token-de-prueba-exchangeable", tokens.exchangeableAccessToken)
        assertEquals("token-de-prueba-exchangeable-refresh", tokens.exchangeableRefreshToken)
        assertEquals("token-de-prueba-non-ccs", tokens.nonCcsToken)
        assertEquals("token-de-prueba-non-ccs-refresh", tokens.nonCcsRefreshToken)
        assertEquals("token-de-prueba-id", tokens.idToken)
    }

    @Test
    fun cciTokensWithoutAccessTokenIsNull() {
        assertNull(CciResponseParser.parseCciTokens("""{"refreshToken": "token-de-prueba-refresh"}"""))
        assertNull(CciResponseParser.parseCciTokens("""{"accessToken": "token-de-prueba-access"}"""))
        assertNull(CciResponseParser.parseCciTokens("no es json"))
        assertNull(CciResponseParser.parseCciTokens("[]"))
    }

    @Test
    fun cciTokensOptionalFieldsDefaultToEmpty() {
        val tokens = CciResponseParser.parseCciTokens(
            """{"accessToken": "token-de-prueba-access", "refreshToken": "token-de-prueba-refresh", "idToken": null}""",
        )

        assertNotNull(tokens)
        assertEquals("", tokens!!.exchangeableAccessToken)
        assertEquals("", tokens.nonCcsToken)
        assertEquals("", tokens.idToken)
    }

    @Test
    fun refreshKeepsMissingFields() {
        val previous = CciResponseParser.parseCciTokens(Fixtures.read("cci_token_response.json"))!!

        val refreshed = CciResponseParser.parseRefresh(Fixtures.read("cci_refresh_response_partial.json"), previous)

        assertNotNull(refreshed)
        assertEquals("token-de-prueba-access-2", refreshed!!.accessToken)
        assertEquals("token-de-prueba-refresh-2", refreshed.refreshToken)
        assertEquals("token-de-prueba-id-2", refreshed.idToken)
        assertEquals(previous.exchangeableAccessToken, refreshed.exchangeableAccessToken)
        assertEquals(previous.exchangeableRefreshToken, refreshed.exchangeableRefreshToken)
        assertEquals(previous.nonCcsToken, refreshed.nonCcsToken)
        assertEquals(previous.nonCcsRefreshToken, refreshed.nonCcsRefreshToken)
    }

    @Test
    fun ccsTokenAcceptsBothNamesAndExpiresTime() {
        val first = CciResponseParser.parseCcsToken(Fixtures.read("cci_token_exchange_response.json"))
        assertEquals("token-de-prueba-ccs", first!!.accessToken)
        assertEquals(3600, first.expiresInSeconds)

        val second = CciResponseParser.parseCcsToken("""{"accessToken": "", "ccsAccessToken": "token-de-prueba-ccs-2"}""")
        assertEquals("token-de-prueba-ccs-2", second!!.accessToken)
        assertNull(second.expiresInSeconds)

        assertNull(CciResponseParser.parseCcsToken("""{"expiresTime": 3600}"""))
    }

    @Test
    fun tokenWithSpaceOrControlIsNull() {
        assertNull(CciResponseParser.parseCciTokens("""{"accessToken": "token de prueba", "refreshToken": "r-de-prueba"}"""))
        assertNull(CciResponseParser.parseCciTokens("""{"accessToken": "token\u0001", "refreshToken": "r-de-prueba"}"""))
        assertNull(
            CciResponseParser.parseCciTokens(
                """{"accessToken": "a-de-prueba", "refreshToken": "r-de-prueba", "nonCcsToken": "con espacio"}""",
            ),
        )
        assertNull(CciResponseParser.parseCcsToken("""{"accessToken": "token\nde-prueba"}"""))
    }

    @Test
    fun gateRejection9036() {
        assertEquals(9036, CciResponseParser.gateRejectionCode(401, Fixtures.read("cci_gate_rejection_9036.json")))
    }

    @Test
    fun gateRejectionNeeds4xx() {
        assertNull(CciResponseParser.gateRejectionCode(500, Fixtures.read("cci_gate_rejection_9036.json")))
    }

    @Test
    fun businessErrorIsNotGateRejection() {
        assertNull(CciResponseParser.gateRejectionCode(400, Fixtures.read("cci_business_error.json")))
        assertEquals(9013, CciResponseParser.serverCode(Fixtures.read("cci_business_error.json")))
        assertNull(CciResponseParser.gateRejectionCode(401, """{"code": "9036"}"""))
        assertNull(CciResponseParser.serverCode("""{"code": 100000}"""))
        assertNull(CciResponseParser.serverCode("""{"code": -1}"""))
    }

    @Test
    fun jwkFromTemplate() {
        val jwk = CciResponseParser.parseJwk(
            Fixtures.read("cci_certs_template.json").replace("__N__", "bi1kZS1wcnVlYmE").replace("__E__", "AQAB"),
        )

        assertEquals("TEST-kid-1", jwk!!.kid)
        assertEquals("bi1kZS1wcnVlYmE", jwk.n)
        assertEquals("AQAB", jwk.e)
        assertEquals("", CciResponseParser.parseJwk("""{"retValue": {"n": "AQAB", "e": "AQAB"}}""")!!.kid)
        assertNull(CciResponseParser.parseJwk("""{"retValue": {"kid": "k"}}"""))
    }
}
