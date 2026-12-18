package io.github.techtsantana.kiaconnect.core.auth

/** Puerta de cada petición HTTP a Kia (§C.6: contar antes de enviar). La implementa `RequestBudget` (#7). */
fun interface RequestGate {
    /** Se llama antes de CADA petición HTTP (también cada salto de redirección). false = no enviar. */
    suspend fun tryAcquire(): Boolean

    /** Kia ha respondido un código de límite (HTTP 429, resCode de límite o bloqueo del WAF). Por defecto, nada. */
    suspend fun reportRateLimited() {}

    companion object {
        /** Solo para tests: en `src/main` no se usa fuera de este fichero (WiringRulesTest). */
        val UNLIMITED: RequestGate = RequestGate { true }
    }
}
