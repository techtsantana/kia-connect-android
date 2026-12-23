package io.github.techtsantana.kiaconnect.core.secure

/**
 * Entradas del almacén cifrado. Conjunto CERRADO. Del coche solo entran la ficha del vehículo elegido, sin VIN, y el
 * historial de #38 (cuatro datos con su día, ADR-0013); nunca la ubicación, los viajes, el VIN ni el JSON de Kia.
 * `storageKey` es el nombre de la clave en DataStore y forma parte del AAD: cambiarlo hace ilegible lo guardado.
 */
enum class SecureEntry(val storageKey: String) {
    USERNAME("username"),
    PASSWORD("password"),
    /** Tokens CCI y CCS en un solo JSON con versión (TokenSetCodec, #6): se renuevan siempre juntos. */
    SESSION_TOKENS("session_tokens"),
    DEVICE_ID("device_id"),
    SIGNING_PROFILE("signing_profile"),
    /**
     * Ficha mínima del vehículo elegido (#8, SelectedVehicleCodec), con el año del modelo y la fecha de alta sin hora
     * (#36): sin VIN ni `raw`. No es estado del coche.
     */
    SELECTED_VEHICLE("selected_vehicle"),
    /**
     * Historial de lecturas (#38, ReadingHistoryCodec), solo si el usuario lo activa: combustible, autonomía, kilómetros y
     * 12 V de la última lectura de cada día, con su día.
     */
    READING_HISTORY("reading_history"),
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

    /** Entradas con blob guardado, sin descifrar. null si falla la lectura (IOException). Nunca lanza. */
    suspend fun storedEntries(): Set<SecureEntry>?
}
