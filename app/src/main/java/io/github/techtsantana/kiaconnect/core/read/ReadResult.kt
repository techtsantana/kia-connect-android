package io.github.techtsantana.kiaconnect.core.read

import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.budget.ForceDenial

/** Resultado de una lectura: un valor o un [ReadError]. Los errores son valores, no excepciones. */
sealed interface ReadResult<out T> {
    class Success<T>(val value: T) : ReadResult<T> {
        override fun toString(): String = "Success(<redactado>)"
    }

    data class Failure(val error: ReadError) : ReadResult<Nothing>
}

/** Ningún campo lleva texto de la respuesta; [userMessage] es propio y en español. */
sealed class ReadError {
    abstract val userMessage: String

    data class Auth(val error: AuthError) : ReadError() {
        override val userMessage: String
            get() = error.userMessage
    }

    /** Presupuesto local agotado o bloqueo vigente; los números salen de `BudgetStatus` (null si ilegible). */
    data class BudgetExhausted(val used: Int?, val dailyLimit: Int?, val blockedUntilEpochMillis: Long?) : ReadError() {
        override val userMessage: String
            get() = when {
                blockedUntilEpochMillis != null -> STOP_UNTIL_TOMORROW
                used != null && dailyLimit != null -> "$DAILY_LIMIT_REACHED ($used de $dailyLimit)."
                else -> "$DAILY_LIMIT_REACHED."
            }
    }

    /** Kia acaba de responder un código de límite; ya se ha fijado el bloqueo. */
    data class RateLimited(val blockedUntilEpochMillis: Long?) : ReadError() {
        override val userMessage: String
            get() = "Kia ha rechazado la petición por exceso de uso. La app no volverá a llamar hasta mañana."
    }

    /** BK01 o bloqueo del WAF (S6); también fija el bloqueo hasta mañana. */
    data class AccountBlocked(val blockedUntilEpochMillis: Long?) : ReadError() {
        override val userMessage: String
            get() = "Kia ha bloqueado el acceso de esta cuenta. La app no volverá a llamar hasta mañana; si sigue " +
                "pasando, revisa la cuenta en la web o la app de Kia."
    }

    data class ForceDenied(val reason: ForceDenial, val retryAtEpochMillis: Long?) : ReadError() {
        override val userMessage: String
            get() = when (reason) {
                ForceDenial.DAILY_LIMIT -> "Ya se han hecho las 2 lecturas forzadas de hoy."
                ForceDenial.TOO_SOON -> "Espera 30 minutos entre lecturas forzadas."
                ForceDenial.BATTERY_LOW -> "La batería de 12 V está baja: no se despierta el coche."
                ForceDenial.BATTERY_UNKNOWN -> "No se conoce el estado de la batería de 12 V: lee antes el estado guardado."
                ForceDenial.BATTERY_STALE -> "El dato de la batería de 12 V tiene más de 24 horas: no se despierta el coche."
                ForceDenial.BUDGET -> "No quedan peticiones suficientes hoy para una lectura forzada."
                ForceDenial.STORAGE -> STORAGE_MESSAGE
            }
    }

    data object Network : ReadError() {
        override val userMessage: String
            get() = "No se ha podido conectar con Kia."
    }

    data class ServerUnavailable(val httpStatus: Int) : ReadError() {
        override val userMessage: String
            get() = "El servidor de Kia no responde (HTTP $httpStatus). Prueba más tarde."
    }

    data class Api(val error: ApiError) : ReadError() {
        override val userMessage: String
            get() = error.userMessage
    }

    /** Lectura forzada en un vehículo sin CCS2. */
    data object Unsupported : ReadError() {
        override val userMessage: String
            get() = "Este coche no admite la lectura forzada."
    }

    /** `vehicleId` que no casa `^[A-Za-z0-9-]{1,64}$`: no se envía. */
    data object InvalidVehicle : ReadError() {
        override val userMessage: String
            get() = "Identificador de vehículo no válido."
    }

    /** Presupuesto ilegible. */
    data object StorageUnavailable : ReadError() {
        override val userMessage: String
            get() = STORAGE_MESSAGE
    }

    data object Cancelled : ReadError() {
        override val userMessage: String
            get() = "Operación cancelada."
    }

    private companion object {
        const val STOP_UNTIL_TOMORROW = "Kia ha pedido parar las peticiones. La app no volverá a llamar hasta mañana."
        const val DAILY_LIMIT_REACHED = "Se ha alcanzado el límite diario de peticiones a Kia"
        const val STORAGE_MESSAGE = "No se puede leer el contador de peticiones."
    }
}
