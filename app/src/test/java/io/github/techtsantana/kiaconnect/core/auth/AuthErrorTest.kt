package io.github.techtsantana.kiaconnect.core.auth

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** CA6: textos literales y nada de secretos en toString()/userMessage. */
class AuthErrorTest {

    @Test
    fun userMessagesAreLiteral() {
        val expected: Map<AuthError, String> = mapOf(
            AuthError.InvalidCredentials(false) to "Usuario o contraseña incorrectos.",
            AuthError.InvalidCredentials(true) to
                "Usuario o contraseña incorrectos. Si tu contraseña tiene más de 20 caracteres, prueba con los 20 primeros.",
            AuthError.ConsentRequired to
                "Kia pide aceptar sus condiciones: entra una vez en su web o en su app y vuelve a intentarlo.",
            AuthError.Blocked to "Kia ha bloqueado el acceso. La app no volverá a llamar hasta mañana; si sigue pasando, " +
                "revisa la cuenta en la web o la app de Kia.",
            AuthError.RateLimited to
                "Kia ha rechazado la petición por exceso de uso. La app no volverá a llamar hasta mañana.",
            AuthError.SigningProfileMissing to "Falta el perfil de firma. Impórtalo antes de iniciar sesión.",
            AuthError.SigningProfileInvalid(ProfileInvalidReason.BAD_FORMAT, ProfileField.PUSH_TYPE) to
                "El perfil de firma no es válido (PUSH_TYPE).",
            AuthError.SigningProfileInvalid(ProfileInvalidReason.NOT_JSON, null) to
                "El perfil de firma no es válido (NOT_JSON).",
            AuthError.SigningProfileOutdated(9037) to
                "Kia rechaza la firma por la hora: revisa la fecha y hora del móvil o actualiza el perfil de firma.",
            AuthError.SigningProfileOutdated(9036) to "La firma de la app oficial ha cambiado: actualiza el perfil de firma.",
            AuthError.SigningProfileOutdated(9035) to "La firma de la app oficial ha cambiado: actualiza el perfil de firma.",
            AuthError.ServerUnavailable(AuthStep.CERTS, 503) to "El servidor de Kia no responde (HTTP 503). Prueba más tarde.",
            AuthError.Network to "No se ha podido conectar con Kia.",
            AuthError.BudgetExhausted to "Se ha alcanzado el límite diario de peticiones a Kia.",
            AuthError.NeedsPassword to "La sesión ha caducado: vuelve a escribir la contraseña.",
            AuthError.NotSignedIn to "No has iniciado sesión.",
            AuthError.StorageUnavailable to "No se pueden leer los datos guardados. Desbloquea el móvil o cierra sesión.",
            AuthError.Throttled(1L) to "Demasiados intentos fallidos. Espera 15 minutos.",
            AuthError.Unexpected(AuthStep.SIGN_IN, 200, null) to "Respuesta inesperada de Kia (SIGN_IN, HTTP 200).",
            AuthError.Unexpected(AuthStep.CODE_EXCHANGE, null, 9013) to "Respuesta inesperada de Kia (CODE_EXCHANGE).",
            AuthError.Cancelled to "Operación cancelada.",
        )
        // Sin kotlin-reflect: el `when` exhaustivo de kindOf obliga a tocar este test si aparece una variante.
        assertEquals(KINDS, expected.keys.map(::kindOf).toSet().size)

        for ((error, message) in expected) {
            assertEquals(error.toString(), message, error.userMessage)
        }
    }

    @Test
    fun nothingLeaksMarkers() {
        val cci = CciTokens(
            accessToken = "$MARKER-a",
            refreshToken = "$MARKER-r",
            exchangeableAccessToken = "$MARKER-ea",
            exchangeableRefreshToken = "$MARKER-er",
            nonCcsToken = "$MARKER-n",
            nonCcsRefreshToken = "$MARKER-nr",
            idToken = "$MARKER-i",
        )
        val profile = TestProfiles.parse(
            TestProfiles.json(overrides = mapOf("fingerprintSecret" to JsonPrimitive(MARKER.replace("-", "")))),
        )
        val values: List<Any> = listOf(
            cci,
            CcsToken("$MARKER-ccs", 3600),
            TokenSet(cci, "$MARKER-ccs", 0L),
            AccessGrant("$MARKER-ccs", "$MARKER-device", TestProfiles.synthetic),
            AuthCode("$MARKER-code"),
            profile,
            AuthResult.Success(cci),
            AuthResult.Success(AccessGrant("$MARKER-ccs", "$MARKER-device", TestProfiles.synthetic)),
            AuthResult.Failure(AuthError.InvalidCredentials(true)),
            Jwk("$MARKER-kid", "$MARKER-n", "$MARKER-e"),
            SignInOutcome.Code(AuthCode("$MARKER-code")),
        )
        for (value in values) {
            assertFalse(value::class.simpleName, value.toString().contains(MARKER))
            assertFalse(value::class.simpleName, value.toString().contains(MARKER.replace("-", "")))
        }
        val objects = listOf(
            AuthError.ConsentRequired, AuthError.Blocked, AuthError.SigningProfileMissing, AuthError.Network,
            AuthError.BudgetExhausted, AuthError.NeedsPassword, AuthError.NotSignedIn, AuthError.StorageUnavailable,
            AuthError.Cancelled, AuthError.RateLimited,
        )
        for (error in objects) {
            assertFalse(error.toString().contains(MARKER))
            assertFalse(error.userMessage.contains(MARKER))
        }
    }

    private fun kindOf(error: AuthError): Int = when (error) {
        is AuthError.InvalidCredentials -> 1
        AuthError.ConsentRequired -> 2
        AuthError.Blocked -> 3
        AuthError.SigningProfileMissing -> 4
        is AuthError.SigningProfileInvalid -> 5
        is AuthError.SigningProfileOutdated -> 6
        is AuthError.ServerUnavailable -> 7
        AuthError.Network -> 8
        AuthError.BudgetExhausted -> 9
        AuthError.NeedsPassword -> 10
        AuthError.NotSignedIn -> 11
        AuthError.StorageUnavailable -> 12
        is AuthError.Throttled -> 13
        is AuthError.Unexpected -> 14
        AuthError.Cancelled -> 15
        AuthError.RateLimited -> 16
    }

    private companion object {
        const val MARKER = "MARCADOR-SECRETO"
        const val KINDS = 16
    }
}
