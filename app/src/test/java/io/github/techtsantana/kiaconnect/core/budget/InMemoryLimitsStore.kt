package io.github.techtsantana.kiaconnect.core.budget

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

/**
 * [LimitsStore] en memoria para los tests JVM. Las transacciones se serializan con un [Mutex], como DataStore.
 *
 * - [failWithIOException]: `read` y `update` devuelven null (como un fallo de E/S del almacén real).
 * - [writes]: cuántas transacciones han cambiado el estado.
 *
 * Solo existe bajo `src/test`.
 */
internal class InMemoryLimitsStore(initial: LimitsState = LimitsState.DEFAULT) : LimitsStore {

    private val mutex = Mutex()

    @Volatile
    var state: LimitsState = initial

    @Volatile
    var failWithIOException: Boolean = false

    val writes = AtomicInteger()

    override suspend fun read(): LimitsState? = if (failWithIOException) null else state

    override suspend fun <T : Any> update(transform: (LimitsState) -> Pair<LimitsState, T>): T? {
        if (failWithIOException) return null
        return mutex.withLock {
            val (next, result) = transform(state)
            if (next != state) {
                state = next
                writes.incrementAndGet()
            }
            result
        }
    }
}
