package io.github.techtsantana.kiaconnect.core.secure

import java.util.UUID

/**
 * Política de los secretos de la cuenta sobre un [SecureStore] (P7 del plan de la v1).
 *
 * La contraseña solo se guarda si el usuario marca «recordar»; el usuario se guarda siempre, cifrado.
 * «Cerrar sesión» borra todas las entradas, también el perfil de firma y el `deviceId`, y la clave.
 * Ningún método lanza.
 */
class AccountSecrets(private val store: SecureStore) {

    /** Guarda el usuario. La contraseña SOLO si rememberPassword; si no, la borra. true si todo fue bien. */
    suspend fun saveLogin(username: String, password: String, rememberPassword: Boolean): Boolean {
        val usernameSaved = store.put(SecureEntry.USERNAME, username)
        val passwordHandled = if (rememberPassword) {
            store.put(SecureEntry.PASSWORD, password)
        } else {
            store.remove(SecureEntry.PASSWORD)
        }
        return usernameSaved && passwordHandled
    }

    suspend fun username(): String? = store.get(SecureEntry.USERNAME)

    /** null si no se marcó «recordar» (por defecto). */
    suspend fun rememberedPassword(): String? = store.get(SecureEntry.PASSWORD)

    /** «Olvidar contraseña» en Ajustes: borra solo PASSWORD. */
    suspend fun forgetPassword(): Boolean = store.remove(SecureEntry.PASSWORD)

    /** UUID.randomUUID().toString() creado una vez (getOrPut). Nunca derivado del hardware. null si no hay clave. */
    suspend fun deviceId(): String? = store.getOrPut(SecureEntry.DEVICE_ID) { UUID.randomUUID().toString() }

    /** deviceId que asigna el servidor al registrar el dispositivo (#6): sustituye al aleatorio. */
    suspend fun saveDeviceId(id: String): Boolean = store.put(SecureEntry.DEVICE_ID, id)

    /** SESSION_TOKENS en claro (formato de TokenSetCodec), o null. */
    suspend fun sessionTokens(): String? = store.get(SecureEntry.SESSION_TOKENS)

    suspend fun saveSessionTokens(encoded: String): Boolean = store.put(SecureEntry.SESSION_TOKENS, encoded)

    /** Entradas presentes sin descifrarlas (para ofrecer «Cerrar sesión» si no se pueden leer). */
    suspend fun storedEntries(): Set<SecureEntry>? = store.storedEntries()

    /** Perfil de firma (P1 = A): se guarda tal cual. Lo valida SessionManager.importSigningProfile antes. */
    suspend fun saveSigningProfile(json: String): Boolean = store.put(SecureEntry.SIGNING_PROFILE, json)

    suspend fun signingProfile(): String? = store.get(SecureEntry.SIGNING_PROFILE)

    /** Ficha del vehículo elegido (#8, formato de SelectedVehicleCodec), o null. */
    suspend fun selectedVehicle(): String? = store.get(SecureEntry.SELECTED_VEHICLE)

    suspend fun saveSelectedVehicle(encoded: String): Boolean = store.put(SecureEntry.SELECTED_VEHICLE, encoded)

    /** true si la entrada ya no existe. */
    suspend fun forgetSelectedVehicle(): Boolean = store.remove(SecureEntry.SELECTED_VEHICLE)

    /** «Cerrar sesión»: store.clear(). Borra todo, también el perfil de firma y el deviceId (Q2). */
    suspend fun logout(): Boolean = store.clear()
}
