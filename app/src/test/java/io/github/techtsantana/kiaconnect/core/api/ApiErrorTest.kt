package io.github.techtsantana.kiaconnect.core.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiErrorTest {

    private fun failureOf(result: ApiResult<*>): ApiError {
        assertTrue("se esperaba Failure", result is ApiResult.Failure)
        return (result as ApiResult.Failure).error
    }

    @Test
    fun serverErrorDoesNotLeakResMsg() {
        val body = """{"retCode":"F","resCode":"5091","resMsg":"SECRETO-DE-PRUEBA TESTVIN0000001234"}"""
        for (result in listOf(KiaResponseParser.parseCarStatus(body), KiaResponseParser.parseVehicles(body))) {
            val error = failureOf(result)
            assertEquals(ApiError.server(ServerErrorKind.RATE_LIMIT, "F", "5091", null), error)
            for (text in listOf(error.toString(), error.userMessage, result.toString())) {
                assertFalse("el error filtra resMsg", text.contains("SECRETO-DE-PRUEBA"))
                assertFalse("el error filtra el VIN", text.contains("TESTVIN"))
            }
        }
    }

    @Test
    fun resCodeIsSanitized() {
        val withSpaces = ApiError.server(ServerErrorKind.UNKNOWN, "F", "50 91", null)
        assertNull(withSpaces.resCode)
        assertNull(ApiError.server(ServerErrorKind.UNKNOWN, "FAIL!", "5091", null).retCode)
        assertNull(ApiError.server(ServerErrorKind.UNKNOWN, "FFFFF", "5091", null).retCode)
        assertEquals("BK-02", ApiError.server(ServerErrorKind.UNKNOWN, "F", "BK-02", null).resCode)

        val body = """{"retCode":"F","resCode":"texto con espacios"}"""
        val error = failureOf(KiaResponseParser.parseVehicles(body)) as ApiError.Server
        assertEquals(ServerErrorKind.UNKNOWN, error.kind)
        assertEquals("F", error.retCode)
        assertNull(error.resCode)
        assertFalse(error.toString().contains("texto"))
        assertEquals("Kia devolvió un error (código ?).", error.userMessage)
    }

    @Test
    fun longResCodeIsNulled() {
        val error = ApiError.server(ServerErrorKind.UNKNOWN, "F", "x".repeat(200), null)
        assertNull(error.resCode)
        assertEquals("F", error.retCode)
    }

    @Test
    fun malformedDoesNotLeakInput() {
        val error = failureOf(KiaResponseParser.parseCarStatus("{\"a\": SECRETO-DE-PRUEBA"))
        assertEquals(ApiError.Malformed(MalformedReason.NOT_JSON, null), error)
        assertFalse(error.toString().contains("SECRETO"))
        assertFalse(error.userMessage.contains("SECRETO"))
    }

    @Test
    fun apiErrorIsNotThrowable() {
        assertFalse(Throwable::class.java.isAssignableFrom(ApiError::class.java))
    }

    @Test
    fun copyCannotBypassSanitizing() {
        val error = ApiError.server(ServerErrorKind.AUTH, "F", "5091", null)
        val thrown = assertThrows(IllegalArgumentException::class.java) {
            error.copy(resCode = "texto con espacios")
        }
        assertFalse(thrown.message.orEmpty().contains("texto"))
        val retThrown = assertThrows(IllegalArgumentException::class.java) {
            error.copy(retCode = "texto")
        }
        assertFalse(retThrown.message.orEmpty().contains("texto"))
        assertEquals("7501", error.copy(resCode = "7501").resCode)
    }

    @Test
    fun userMessagesAreFixedTexts() {
        assertEquals(
            "Kia devolvió un error (código 5091).",
            ApiError.server(ServerErrorKind.RATE_LIMIT, "F", "5091", 200).userMessage,
        )
        assertEquals("Respuesta HTTP inesperada (503).", ApiError.Http(503).userMessage)
        assertEquals(
            "Respuesta de Kia ilegible (NOT_JSON).",
            ApiError.Malformed(MalformedReason.NOT_JSON, null).userMessage,
        )
    }

    @Test
    fun resCodeTableMatchesUpstream() {
        val expected = mapOf(
            "7501" to ServerErrorKind.AUTH,
            "4002" to ServerErrorKind.DEVICE_ID,
            "4004" to ServerErrorKind.DUPLICATE_REQUEST,
            "4005" to ServerErrorKind.UNSUPPORTED,
            "4081" to ServerErrorKind.TIMEOUT,
            "9999" to ServerErrorKind.TIMEOUT,
            "5031" to ServerErrorKind.SERVICE_UNAVAILABLE,
            "5091" to ServerErrorKind.RATE_LIMIT,
            "5921" to ServerErrorKind.NO_DATA,
            "1234" to ServerErrorKind.UNKNOWN,
            // #7 (CA17): códigos de límite y de bloqueo de EU_ERROR_CODE_TABLE.md.
            "4292" to ServerErrorKind.RATE_LIMIT,
            "BK02" to ServerErrorKind.RATE_LIMIT,
            "BK03" to ServerErrorKind.RATE_LIMIT,
            "E200" to ServerErrorKind.RATE_LIMIT,
            "429-000" to ServerErrorKind.RATE_LIMIT,
            "429-004" to ServerErrorKind.RATE_LIMIT,
            "BK01" to ServerErrorKind.ACCOUNT_BLOCKED,
            "429-04" to ServerErrorKind.UNKNOWN,
            "429-0001" to ServerErrorKind.UNKNOWN,
            "x429-000" to ServerErrorKind.UNKNOWN,
            "bk02" to ServerErrorKind.UNKNOWN,
        )
        for ((code, kind) in expected) assertEquals(code, kind, ServerErrorKind.fromResCode(code))
        assertEquals(ServerErrorKind.UNKNOWN, ServerErrorKind.fromResCode(null))
    }
}
