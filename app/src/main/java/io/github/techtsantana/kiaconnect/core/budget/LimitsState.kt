package io.github.techtsantana.kiaconnect.core.budget

import java.time.LocalDate

/**
 * Todo lo persistido en `request_limits` (#7): contadores y marcas de tiempo, ningún dato del coche ni de la
 * cuenta. [corrupt] = el fichero o algún valor no se pudo interpretar; quien lo lea lo trata como cerrado.
 */
data class LimitsState(
    /** Día de Madrid del contador; null = nunca se ha contado. */
    val budgetDay: LocalDate?,
    val used: Int,
    val dailyLimit: Int,
    val serverBlockedUntilEpochMillis: Long?,
    val forcedDay: LocalDate?,
    val forcedCount: Int,
    val lastForcedAtEpochMillis: Long?,
    val loginFailures: Int,
    val loginLockedUntilEpochMillis: Long?,
    val corrupt: Boolean = false,
) {
    companion object {
        val DEFAULT = LimitsState(null, 0, RequestBudget.DEFAULT_DAILY_LIMIT, null, null, 0, null, 0, null)
    }
}

/** Almacén de [LimitsState]. Ningún método lanza salvo la `CancellationException`. */
interface LimitsStore {
    /** Estado actual; null si falla la lectura (IOException). */
    suspend fun read(): LimitsState?

    /**
     * Transacción atómica: [transform] recibe el estado actual y devuelve (nuevo estado, resultado). Escribe el nuevo
     * estado si es distinto. null si falla la E/S (no se escribe nada). [transform] no debe tener efectos.
     */
    suspend fun <T : Any> update(transform: (LimitsState) -> Pair<LimitsState, T>): T?
}
