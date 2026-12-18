package io.github.techtsantana.kiaconnect.core.auth

/** Puerta de cada petición HTTP a Kia (§C.6: contar antes de enviar). La implementará RequestBudget (#7). */
fun interface RequestGate {
    /** Se llama antes de CADA petición HTTP (también cada salto de redirección). false = no enviar. */
    suspend fun tryAcquire(): Boolean

    companion object {
        val UNLIMITED: RequestGate = RequestGate { true }
    }
}
