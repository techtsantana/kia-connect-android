package io.github.techtsantana.kiaconnect.data.secure

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * `DataStore<Preferences>` en memoria para los tests JVM: el DataStore real con fichero depende de
 * clases con `android.*`. Las actualizaciones se serializan con un [Mutex] y el resultado de cada
 * una se congela, como en DataStore.
 *
 * - [failWithIOException]: `data` y `updateData` lanzan `IOException`.
 * - [beforeNextUpdate]: se ejecuta una sola vez, fuera del [Mutex], antes del siguiente `updateData`
 *   (simula una escritura concurrente).
 *
 * Solo existe bajo `src/test`.
 */
internal class InMemoryPreferencesDataStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {

    private val state = MutableStateFlow(initial.toPreferences())
    private val mutex = Mutex()

    @Volatile
    var failWithIOException: Boolean = false

    @Volatile
    var beforeNextUpdate: (suspend () -> Unit)? = null

    /** Lo guardado ahora mismo, sin pasar por el almacén. */
    val current: Preferences
        get() = state.value

    override val data: Flow<Preferences> = flow {
        if (failWithIOException) throw IOException("fallo de lectura simulado")
        emitAll(state)
    }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val hook = beforeNextUpdate
        if (hook != null) {
            beforeNextUpdate = null
            hook()
        }
        if (failWithIOException) throw IOException("fallo de escritura simulado")
        return mutex.withLock {
            val updated = transform(state.value).toPreferences()
            state.value = updated
            updated
        }
    }
}
