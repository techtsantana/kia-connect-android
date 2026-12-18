package io.github.techtsantana.kiaconnect.data.budget

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.preferencesDataStore
import io.github.techtsantana.kiaconnect.core.budget.LimitsStore

/**
 * Un fichero ilegible se sustituye por uno con `corrupt = true`: el presupuesto lo trata como agotado hasta mañana
 * (cerrado, con salida), en lugar de volver a contar desde cero.
 */
private val Context.limitsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = LimitsStoreFactory.FILE_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { preferencesOf(LimitsCodec.CORRUPT to true) },
)

/** Crea el [LimitsStore] de la app (`files/datastore/request_limits.preferences_pb`). Lo llama solo `AppContainer`. */
object LimitsStoreFactory {
    const val FILE_NAME = "request_limits"

    fun create(context: Context): LimitsStore = DataStoreLimitsStore(context.applicationContext.limitsDataStore)
}
