package io.github.techtsantana.kiaconnect.data.secure

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import io.github.techtsantana.kiaconnect.core.secure.AesGcmCipher
import io.github.techtsantana.kiaconnect.core.secure.SecureStore

/** Un fichero corrupto se sustituye por uno vacío: se pierden los secretos y toca volver a iniciar sesión. */
private val Context.secureDataStore: DataStore<Preferences> by preferencesDataStore(
    name = SecureStoreFactory.FILE_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Crea el [SecureStore] de la app. La llama solo `AppContainer`: una instancia por proceso (#6, ADR-0003). */
object SecureStoreFactory {
    const val FILE_NAME = "secure_store"
    const val KEY_ALIAS = "kia_securestore_aes_gcm_v1"

    fun create(context: Context): SecureStore =
        DataStoreSecureStore(context.applicationContext.secureDataStore, AesGcmCipher(AndroidKeystoreKeyProvider(KEY_ALIAS)))
}
