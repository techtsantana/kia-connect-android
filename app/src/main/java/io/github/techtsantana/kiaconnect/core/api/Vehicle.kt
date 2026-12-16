package io.github.techtsantana.kiaconnect.core.api

import io.github.techtsantana.kiaconnect.core.Redactor
import kotlinx.serialization.json.JsonObject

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
    val year: String?,
    /** `regDate` tal cual, sin parsear. */
    val registrationDate: String?,
    /** `ccuCCS2ProtocolSupport`; ausente → null. */
    val ccs2ProtocolSupport: Int?,
    /** La entrada completa, para la vista en crudo. */
    val raw: JsonObject,
) {
    /** Identificadores redactados; sin `raw`. */
    override fun toString(): String =
        "Vehicle(id=${Redactor.id(vehicleId)}, vin=${Redactor.vin(vin)}, type=$engineType)"
}
