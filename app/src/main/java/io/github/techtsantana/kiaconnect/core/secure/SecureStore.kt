package io.github.techtsantana.kiaconnect.core.secure

/**
 * Entradas del almacén cifrado. Conjunto CERRADO: los datos del coche (estado, ubicación, viajes)
 * no entran nunca en la v1. `storageKey` es el nombre de la clave en DataStore y forma parte del AAD:
 * cambiarlo hace ilegible lo guardado.
 */
enum class SecureEntry(val storageKey: String) {
    USERNAME("username"),
    PASSWORD("password"),
    CCI_ACCESS_TOKEN("cci_access_token"),
    CCI_REFRESH_TOKEN("cci_refresh_token"),
    CCS_ACCESS_TOKEN("ccs_access_token"),
    CCS_REFRESH_TOKEN("ccs_refresh_token"),
    DEVICE_ID("device_id"),
    SIGNING_PROFILE("signing_profile"),
}

/** Almacén de secretos. Ningún método lanza; los fallos se devuelven como null o false. */
interface SecureStore {
    /** Valor en claro, o null si no existe, si no se puede descifrar ahora o si estaba corrupto (y se borra). */
    suspend fun get(entry: SecureEntry): String?

    /** true si quedó guardado (cifrado). false si fallaron la clave, el cifrado o la escritura. */
    suspend fun put(entry: SecureEntry, value: String): Boolean

    /** true si la entrada ya no existe tras la llamada. */
    suspend fun remove(entry: SecureEntry): Boolean

    /**
     * Devuelve el valor existente o guarda y devuelve `produce()`, en una sola transacción de DataStore:
     * dos llamadas concurrentes devuelven el mismo valor. null si la clave no está disponible.
     */
    suspend fun getOrPut(entry: SecureEntry, produce: () -> String): String?

    /** Borra todas las entradas y después la clave. true si las entradas quedaron borradas. */
    suspend fun clear(): Boolean
}
