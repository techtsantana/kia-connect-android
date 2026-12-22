package io.github.techtsantana.kiaconnect.core.api

import io.github.techtsantana.kiaconnect.core.Redactor
import kotlinx.serialization.json.JsonObject
import java.time.DateTimeException
import java.time.LocalDate

/** Tipo de motor según el campo `type` de la lista de vehículos. */
enum class EngineType {
    ICE, HEV, PHEV, EV, UNKNOWN;

    internal companion object {
        /** GN → ICE, HV → HEV, PHEV/PE → PHEV, EV → EV; otro o ausente → UNKNOWN. */
        fun fromTypeCode(code: String?): EngineType = when (code) {
            "GN" -> ICE
            "HV" -> HEV
            "PHEV", "PE" -> PHEV
            "EV" -> EV
            else -> UNKNOWN
        }
    }
}

/**
 * Ficha del coche (#36): solo lo que se enseña y se guarda, cifrado, con el vehículo elegido. Ningún otro campo de la
 * lista entra aquí.
 */
data class VehicleDetails(
    /** `year`: 19xx o 20xx. */
    val modelYear: String?,
    /** `regDate` sin la hora, `aaaa-mm-dd`. Parece el alta en el servicio, no la matriculación. */
    val registeredOn: String?,
) {
    /** Lo mismo, con cada valor que no casa en null. Aplicarlo dos veces no cambia nada. */
    fun normalized(): VehicleDetails = VehicleDetails(
        modelYear = modelYear?.takeIf { YEAR.matches(it) },
        registeredOn = registeredOn?.take(DATE_LENGTH)?.takeIf { isDate(it) },
    )

    override fun toString(): String = "VehicleDetails(<redactado>)"

    private companion object {
        const val DATE_LENGTH = 10
        val YEAR = Regex("(19|20)[0-9]{2}")
        val DATE = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

        fun isDate(text: String): Boolean {
            if (!DATE.matches(text)) return false
            return try {
                LocalDate.parse(text)
                true
            } catch (e: DateTimeException) {
                // Fecha imposible (mes 13...): se descarta sin guardar la excepción, que lleva el valor.
                false
            }
        }
    }
}

/** Una entrada de `resMsg.vehicles`. */
data class Vehicle(
    /** Obligatorio: la entrada sin `vehicleId` de texto se descarta al parsear. */
    val vehicleId: String,
    val nickname: String?,
    val vehicleName: String?,
    val vin: String?,
    /** `type` tal cual ("GN", "HV"...). */
    val typeCode: String?,
    val engineType: EngineType,
    /** Ficha del coche (#36), ya saneada. null solo en una ficha guardada antes de que existiera. */
    val details: VehicleDetails?,
    /** `ccuCCS2ProtocolSupport`; ausente → null. */
    val ccs2ProtocolSupport: Int?,
    /** La entrada completa, para la vista en crudo. */
    val raw: JsonObject,
) {
    /** Identificadores redactados; sin `raw`. */
    override fun toString(): String =
        "Vehicle(id=${Redactor.id(vehicleId)}, vin=${Redactor.vin(vin)}, type=$engineType)"
}
