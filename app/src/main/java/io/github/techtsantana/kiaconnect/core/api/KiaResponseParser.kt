// Derivado de hyundai_kia_connect_api (MIT), hyundai_kia_connect_api/ApiImplType1.py.
package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate
import java.time.YearMonth

/**
 * Interpreta las respuestas de la API de Kia Connect Europa (lista de vehículos, estado CCS2 y, desde #7, ubicación,
 * viajes, estadísticas y el sobre del despertar).
 *
 * Nunca lanza y nunca devuelve el cuerpo: un error sale como [ApiResult.Failure] con un [ApiError]
 * que solo lleva códigos saneados. Las excepciones del parser JSON se descartan sin guardarlas,
 * porque su mensaje puede llevar un trozo del cuerpo.
 */
object KiaResponseParser {

    /** Sin «JSON input: …» en los mensajes de error del parser, por si alguno se escapara. */
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json { exceptionsWithDebugInfo = false }

    /** Las dos cadenas de `"error"` que upstream trata como token caducado. Se comparan y se descartan. */
    private val TOKEN_EXPIRED_MESSAGES = setOf(
        "Key not authorized: Token is expired",
        "Key not authorized: token has expired",
    )
    private const val UNEXPECTED_STATUS_MESSAGE = "Received unexpected statusCode"
    private val ENVELOPE_KEYS = listOf("retCode", "resCode", "resMsg", "error")

    /** `GET …/vehicles` → `resMsg.vehicles`. Las entradas sin `vehicleId` de texto se descartan. */
    fun parseVehicles(body: String, httpStatus: Int? = null): ApiResult<List<Vehicle>> =
        parse(body, httpStatus) { resMsg ->
            (JsonPaths.path(resMsg, "vehicles") as? JsonArray)?.mapNotNull(::vehicleFrom)
        }

    /** `GET …/ccs2/carstatus/latest` → `resMsg.state.Vehicle`. */
    fun parseCarStatus(body: String, httpStatus: Int? = null): ApiResult<VehicleStatus> =
        parse(body, httpStatus) { resMsg ->
            (JsonPaths.path(resMsg, "state.Vehicle") as? JsonObject)?.let { Ccs2StatusMapper.map(it) }
        }

    /**
     * `POST …/notifications/register` → `resMsg.deviceId`, solo si cumple `^[A-Za-z0-9-]{8,64}$` (va a una
     * cabecera HTTP; si no, MISSING_PAYLOAD).
     */
    fun parseDeviceRegistration(body: String, httpStatus: Int? = null): ApiResult<String> =
        parse(body, httpStatus) { resMsg ->
            JsonPaths.string(resMsg["deviceId"])?.takeIf { DEVICE_ID.matches(it) }
        }

    private val DEVICE_ID = Regex("^[A-Za-z0-9-]{8,64}$")

    /** `GET …/location/park` → `resMsg.gpsDetail` (si es un objeto no vacío) o `resMsg`. */
    fun parseParkLocation(body: String, httpStatus: Int? = null): ApiResult<ParkLocation> =
        parse(body, httpStatus) { resMsg -> TripStatsMapper.parkLocation(resMsg) }

    /** `POST …/tripinfo` con `tripPeriodType` 0. Un `resMsg` sin viajes es un éxito vacío. */
    fun parseMonthTrips(body: String, month: YearMonth, httpStatus: Int? = null): ApiResult<MonthTrips> =
        parse(body, httpStatus) { resMsg -> TripStatsMapper.monthTrips(resMsg, month) }

    /** `POST …/tripinfo` con `tripPeriodType` 1. Sin `dayTripList` es un éxito vacío. */
    fun parseDayTrips(body: String, day: LocalDate, httpStatus: Int? = null): ApiResult<DayTrips> =
        parse(body, httpStatus) { resMsg -> TripStatsMapper.dayTrips(resMsg, day) }

    /** `POST …/drvhistory` con el `periodTarget` de [period]. */
    fun parseDrivingHistory(body: String, period: DrivingPeriod, httpStatus: Int? = null): ApiResult<DrivingHistory> =
        parse(body, httpStatus) { resMsg -> TripStatsMapper.drivingHistory(resMsg, period) }

    /** Sobre de comando (despertar CCS2): éxito si el envoltorio no es de error; no exige `resMsg`. */
    fun parseAck(body: String, httpStatus: Int? = null): ApiResult<Unit> =
        parseEnvelope(body, httpStatus) { ApiResult.Success(Unit) }

    /**
     * Envoltorio común. [payload] recibe `resMsg` y devuelve null si falta lo que busca.
     */
    private fun <T> parse(body: String, httpStatus: Int?, payload: (JsonObject) -> T?): ApiResult<T> =
        parseEnvelope(body, httpStatus) { envelope ->
            // 8. Payload.
            val resMsg = envelope["resMsg"] as? JsonObject
            val value = resMsg?.let(payload)
            if (value == null) malformed(MalformedReason.MISSING_PAYLOAD, httpStatus) else ApiResult.Success(value)
        }

    /** Pasos 1-7 del envoltorio; si no es un error, [onEnvelope] decide el resultado (paso 8). */
    private fun <T> parseEnvelope(
        body: String,
        httpStatus: Int?,
        onEnvelope: (JsonObject) -> ApiResult<T>,
    ): ApiResult<T> {
        // 1. JSON. La excepción ni se guarda ni se encadena.
        val root = try {
            json.parseToJsonElement(body)
        } catch (e: Exception) {
            return malformed(MalformedReason.NOT_JSON, httpStatus)
        }
        // 9. Red de seguridad: con los accesores seguros no debería saltar nunca.
        return try {
            interpret(root, httpStatus, onEnvelope)
        } catch (e: Exception) {
            malformed(MalformedReason.UNEXPECTED_SHAPE, httpStatus)
        }
    }

    private fun <T> interpret(root: JsonElement, httpStatus: Int?, onEnvelope: (JsonObject) -> ApiResult<T>): ApiResult<T> {
        // 2. La raíz debe ser un objeto.
        val envelope = root as? JsonObject ?: return malformed(MalformedReason.NOT_AN_OBJECT, httpStatus)
        val retCode = JsonPaths.string(envelope["retCode"])
        val resCode = JsonPaths.string(envelope["resCode"])

        // 3. retCode "F": error de servidor según resCode.
        if (retCode == "F") {
            return server(ServerErrorKind.fromResCode(resCode), retCode, resCode, httpStatus)
        }
        // 4. Formato {"error": "…"}: token caducado o desconocido. El texto no se guarda.
        if ("error" in envelope) {
            val message = (envelope["error"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            val kind = if (message != null && message in TOKEN_EXPIRED_MESSAGES) ServerErrorKind.AUTH else ServerErrorKind.UNKNOWN
            return server(kind, retCode, resCode, httpStatus)
        }
        // 5. retCode + retMsg «Received unexpected statusCode»: autenticación.
        if ("retCode" in envelope && "retMsg" in envelope &&
            JsonPaths.string(envelope["retMsg"]) == UNEXPECTED_STATUS_MESSAGE
        ) {
            return server(ServerErrorKind.AUTH, retCode, resCode, httpStatus)
        }
        // 6. Ninguna clave de envoltorio conocida.
        if (ENVELOPE_KEYS.none { it in envelope }) return malformed(MalformedReason.UNKNOWN_ENVELOPE, httpStatus)
        // 7. HTTP fuera de 2xx con un envoltorio que no es error.
        if (httpStatus != null && httpStatus !in 200..299) return ApiResult.Failure(ApiError.Http(httpStatus))
        return onEnvelope(envelope)
    }

    /** Una entrada de la lista, o null si no es un objeto o no tiene un `vehicleId` de texto. */
    private fun vehicleFrom(element: JsonElement): Vehicle? {
        val entry = element as? JsonObject ?: return null
        val idPrimitive = entry["vehicleId"] as? JsonPrimitive ?: return null
        if (!idPrimitive.isString) return null
        val vehicleId = idPrimitive.contentOrNull ?: return null
        val typeCode = JsonPaths.string(entry["type"])
        return Vehicle(
            vehicleId = vehicleId,
            nickname = JsonPaths.string(entry["nickname"]),
            vehicleName = JsonPaths.string(entry["vehicleName"]),
            vin = JsonPaths.string(entry["vin"]),
            typeCode = typeCode,
            engineType = EngineType.fromTypeCode(typeCode),
            details = VehicleDetails(
                modelYear = JsonPaths.string(entry["year"]),
                registeredOn = JsonPaths.string(entry["regDate"]),
            ).normalized(),
            ccs2ProtocolSupport = JsonPaths.int(entry["ccuCCS2ProtocolSupport"]),
            raw = entry,
        )
    }

    private fun server(kind: ServerErrorKind, retCode: String?, resCode: String?, httpStatus: Int?): ApiResult.Failure =
        ApiResult.Failure(ApiError.server(kind, retCode, resCode, httpStatus))

    private fun malformed(reason: MalformedReason, httpStatus: Int?): ApiResult.Failure =
        ApiResult.Failure(ApiError.Malformed(reason, httpStatus))
}
