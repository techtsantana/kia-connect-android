package io.github.techtsantana.kiaconnect.core

/**
 * Enmascara datos sensibles antes de que lleguen a un log, un mensaje de error o un informe.
 *
 * Kotlin puro, sin dependencias de Android: se prueba en la JVM. Toda salida a log de VIN,
 * coordenadas, secretos, identificadores o emails pasa por aquí.
 */
object Redactor {

    private const val MASK = "***"
    private const val REDACTED = "<redactado>"
    private const val EMPTY = "<vacío>"
    private const val VISIBLE_TAIL = 4
    private const val MIN_ID_LENGTH = 8

    /** "TESTVIN0000001234" -> "***1234"; longitud < 4 o en blanco -> "***". */
    fun vin(vin: String?): String {
        val value = vin?.trim().orEmpty()
        if (value.length < VISIBLE_TAIL) return MASK
        return MASK + value.takeLast(VISIBLE_TAIL)
    }

    /** Siempre "<redactado>" (lat/lon no se muestran nunca en logs). */
    fun coordinates(lat: Double?, lon: Double?): String = REDACTED

    /** Cualquier secreto (token, contraseña, deviceId, code OAuth) -> "<redactado>"; null -> "<vacío>". */
    fun secret(value: String?): String = if (value == null) EMPTY else REDACTED

    /** Identificadores (vehicleId, uid, msgId...) -> "id:" + últimos 4; longitud < 8 o en blanco -> "id:***". */
    fun id(value: String?): String {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.length < MIN_ID_LENGTH) return "id:$MASK"
        return "id:" + trimmed.takeLast(VISIBLE_TAIL)
    }

    /** "ana@example.com" -> "a***@***"; sin "@" o en blanco -> "<redactado>". */
    fun email(value: String?): String {
        val trimmed = value?.trim().orEmpty()
        val at = trimmed.indexOf('@')
        if (at < 1) return REDACTED
        return "${trimmed.first()}$MASK@$MASK"
    }
}
