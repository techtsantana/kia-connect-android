package io.github.techtsantana.kiaconnect.core.auth

/**
 * Resultado de una operación de autenticación: un valor o un [AuthError]. Los errores son valores, no
 * excepciones: no llevan traza, `cause` ni texto de la respuesta.
 */
sealed interface AuthResult<out T> {
    class Success<T>(val value: T) : AuthResult<T> {
        override fun toString(): String = "Success(<redactado>)"
    }

    data class Failure(val error: AuthError) : AuthResult<Nothing>
}

enum class AuthStep { REGISTER_DEVICE, AUTHORIZE, CERTS, SIGN_IN, CODE_EXCHANGE, CCS_EXCHANGE, REFRESH }

/** Ningún campo lleva texto de la respuesta; userMessage es propio y en español. */
sealed class AuthError {
    abstract val userMessage: String

    data class InvalidCredentials(val passwordLongerThan20: Boolean) : AuthError() {
        override val userMessage: String
            get() = if (passwordLongerThan20) "$BAD_CREDENTIALS$TRY_FIRST_20" else BAD_CREDENTIALS
    }

    data object ConsentRequired : AuthError() {
        override val userMessage: String
            get() = "Kia pide aceptar sus condiciones: entra una vez en su web o en su app y vuelve a intentarlo."
    }

    /** Bloqueo del WAF («abusing») y, desde #7, `ACCOUNT_BLOCKED` en el registro. El gate ya está cerrado hasta mañana. */
    data object Blocked : AuthError() {
        override val userMessage: String
            get() = "Kia ha bloqueado el acceso. La app no volverá a llamar hasta mañana; si sigue pasando, revisa " +
                "la cuenta en la web o la app de Kia."
    }

    /** Código de límite de ccapi (RATE_LIMIT) en un paso de auth; el gate ya está cerrado hasta mañana. */
    data object RateLimited : AuthError() {
        override val userMessage: String
            get() = "Kia ha rechazado la petición por exceso de uso. La app no volverá a llamar hasta mañana."
    }

    data object SigningProfileMissing : AuthError() {
        override val userMessage: String
            get() = "Falta el perfil de firma. Impórtalo antes de iniciar sesión."
    }

    data class SigningProfileInvalid(val reason: ProfileInvalidReason, val field: ProfileField?) : AuthError() {
        override val userMessage: String
            get() = "El perfil de firma no es válido (${this.field ?: reason})."
    }

    /** code ∈ {9035, 9036, 9037}. */
    data class SigningProfileOutdated(val code: Int) : AuthError() {
        override val userMessage: String
            get() = if (code == CLOCK_SKEW_CODE) {
                "Kia rechaza la firma por la hora: revisa la fecha y hora del móvil o actualiza el perfil de firma."
            } else {
                "La firma de la app oficial ha cambiado: actualiza el perfil de firma."
            }
    }

    /** HTTP 5xx. */
    data class ServerUnavailable(val step: AuthStep, val httpStatus: Int) : AuthError() {
        override val userMessage: String
            get() = "El servidor de Kia no responde (HTTP $httpStatus). Prueba más tarde."
    }

    /** IOException o tiempo de espera. */
    data object Network : AuthError() {
        override val userMessage: String
            get() = "No se ha podido conectar con Kia."
    }

    /** El RequestGate denegó la petición. */
    data object BudgetExhausted : AuthError() {
        override val userMessage: String
            get() = "Se ha alcanzado el límite diario de peticiones a Kia."
    }

    /** Renovación fallida y sin contraseña recordada. */
    data object NeedsPassword : AuthError() {
        override val userMessage: String
            get() = "La sesión ha caducado: vuelve a escribir la contraseña."
    }

    data object NotSignedIn : AuthError() {
        override val userMessage: String
            get() = "No has iniciado sesión."
    }

    /** put/get del almacén fallido o ilegible. */
    data object StorageUnavailable : AuthError() {
        override val userMessage: String
            get() = "No se pueden leer los datos guardados. Desbloquea el móvil o cierra sesión."
    }

    data class Throttled(val retryAtEpochMillis: Long) : AuthError() {
        override val userMessage: String
            get() = "Demasiados intentos fallidos. Espera 15 minutos."
    }

    /** serverCode: solo el `code` numérico de un JSON CCI en 0..99999. */
    data class Unexpected(val step: AuthStep, val httpStatus: Int?, val serverCode: Int?) : AuthError() {
        override val userMessage: String
            get() = "Respuesta inesperada de Kia (${step.name}${httpStatus?.let { ", HTTP $it" } ?: ""})."
    }

    /** logout durante la operación. */
    data object Cancelled : AuthError() {
        override val userMessage: String
            get() = "Operación cancelada."
    }

    private companion object {
        const val BAD_CREDENTIALS = "Usuario o contraseña incorrectos."
        const val TRY_FIRST_20 = " Si tu contraseña tiene más de 20 caracteres, prueba con los 20 primeros."
        const val CLOCK_SKEW_CODE = 9037
    }
}
