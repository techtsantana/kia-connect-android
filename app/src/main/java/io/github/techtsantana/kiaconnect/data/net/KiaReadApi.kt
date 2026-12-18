// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py y ApiImplType1.py.
package io.github.techtsantana.kiaconnect.data.net

import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.KiaResponseParser
import io.github.techtsantana.kiaconnect.core.api.MalformedReason
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.ParkLocation
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AccessGrant
import io.github.techtsantana.kiaconnect.core.auth.CcapiStamp
import io.github.techtsantana.kiaconnect.core.auth.HeaderValues
import io.github.techtsantana.kiaconnect.core.auth.RequestGate
import io.github.techtsantana.kiaconnect.core.budget.PrepaidPermit
import io.github.techtsantana.kiaconnect.core.read.CallOutcome
import io.github.techtsantana.kiaconnect.core.read.ReadApi
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth

/**
 * Las lecturas de `ccapi` de la región 1 (#7), una petición por método. Mismas reglas que [KiaAuthApi]:
 * - `gate.tryAcquire()` antes de cada petición, **salvo** que llegue un [PrepaidPermit] y su `consume()` dé true (la
 *   petición ya está contada, S5); entonces solo `gate.isBlocked()` (S8). Si el gate dice que no →
 *   [CallOutcome.NotSent], sin enviar.
 * - Antes de construir la petición se validan el `deviceId`, el token y el `vehicleId`; si alguno no casa su patrón →
 *   `Answered(0, Malformed(UNEXPECTED_SHAPE))` sin pasar por el gate (OkHttp lanzaría con el valor en el mensaje).
 * - URL solo con `HttpUrl.Builder` sobre [KiaEuEndpoints.ccapiBase]; el `vehicleId` con `addPathSegment`.
 * - Solo se captura `IOException` (→ [CallOutcome.NetworkFailure]); la respuesta se cierra siempre y el cuerpo se lee
 *   con `peekBody(1 MiB)`. Con HTTP 429, `gate.reportRateLimited()`.
 * - No se ponen `Host`, `Connection` ni `Accept-Encoding`: los gestiona OkHttp (con `Accept-Encoding` a mano se pierde
 *   su gzip transparente).
 */
class KiaReadApi(
    private val client: OkHttpClient,
    private val endpoints: KiaEuEndpoints,
    private val gate: RequestGate,
    private val clock: () -> Long = System::currentTimeMillis,
) : ReadApi {

    override suspend fun vehicles(grant: AccessGrant): CallOutcome<List<Vehicle>> =
        send(grant, vehicleId = null, path = emptyList(), ccs2 = NO_CCS2, jsonBody = null, permit = null) { body, code ->
            KiaResponseParser.parseVehicles(body, code)
        }

    override suspend fun cachedStatus(grant: AccessGrant, vehicle: Vehicle, permit: PrepaidPermit?): CallOutcome<VehicleStatus> =
        send(grant, vehicle.vehicleId, listOf("ccs2", "carstatus", "latest"), ccs2Of(vehicle), null, permit) { body, code ->
            KiaResponseParser.parseCarStatus(body, code)
        }

    /** Con `Ccuccs2protocolsupport: 0`, como upstream (H5 del plan de #7). */
    override suspend fun parkLocation(grant: AccessGrant, vehicle: Vehicle): CallOutcome<ParkLocation> =
        send(grant, vehicle.vehicleId, listOf("location", "park"), NO_CCS2, null, null) { body, code ->
            KiaResponseParser.parseParkLocation(body, code)
        }

    override suspend fun monthTrips(grant: AccessGrant, vehicle: Vehicle, month: YearMonth): CallOutcome<MonthTrips> {
        val body = buildJsonObject {
            put("tripPeriodType", 0)
            put("setTripMonth", digits(month.year, 4) + digits(month.monthValue, 2))
        }.toString()
        return send(grant, vehicle.vehicleId, listOf("tripinfo"), ccs2Of(vehicle), body, null) { response, code ->
            KiaResponseParser.parseMonthTrips(response, month, code)
        }
    }

    override suspend fun dayTrips(grant: AccessGrant, vehicle: Vehicle, day: LocalDate): CallOutcome<DayTrips> {
        val body = buildJsonObject {
            put("tripPeriodType", 1)
            put("setTripDay", digits(day.year, 4) + digits(day.monthValue, 2) + digits(day.dayOfMonth, 2))
        }.toString()
        return send(grant, vehicle.vehicleId, listOf("tripinfo"), ccs2Of(vehicle), body, null) { response, code ->
            KiaResponseParser.parseDayTrips(response, day, code)
        }
    }

    override suspend fun drivingHistory(
        grant: AccessGrant,
        vehicle: Vehicle,
        period: DrivingPeriod,
    ): CallOutcome<DrivingHistory> {
        val body = buildJsonObject { put("periodTarget", period.periodTarget) }.toString()
        return send(grant, vehicle.vehicleId, listOf("drvhistory"), ccs2Of(vehicle), body, null) { response, code ->
            KiaResponseParser.parseDrivingHistory(response, period, code)
        }
    }

    /** Despierta el coche: responde un sobre de comando, no el estado (KiaUvoApiEU.py, `_force_refresh_vehicle_state_ccs2`). */
    override suspend fun wakeForStatus(grant: AccessGrant, vehicle: Vehicle, permit: PrepaidPermit?): CallOutcome<Unit> =
        send(grant, vehicle.vehicleId, listOf("ccs2", "carstatus"), ccs2Of(vehicle), null, permit) { body, code ->
            KiaResponseParser.parseAck(body, code)
        }

    // --- Piezas comunes -----------------------------------------------------------------------------------

    /** Cabeceras autenticadas de `ApiImplType1._get_authenticated_headers`, sin `Host`, `Connection` ni `Accept-Encoding`. */
    private suspend fun <T> send(
        grant: AccessGrant,
        vehicleId: String?,
        path: List<String>,
        ccs2: Int,
        jsonBody: String?,
        permit: PrepaidPermit?,
        parse: (body: String, httpStatus: Int) -> ApiResult<T>,
    ): CallOutcome<T> {
        val token = bare(grant.ccsAccessToken)
        if (!HeaderValues.DEVICE_ID.matches(grant.deviceId) ||
            !HeaderValues.TOKEN.matches(token) ||
            (vehicleId != null && !VEHICLE_ID.matches(vehicleId))
        ) {
            return CallOutcome.Answered(0, ApiResult.Failure(ApiError.Malformed(MalformedReason.UNEXPECTED_SHAPE, null)))
        }

        val url = endpoints.ccapiBase.newBuilder().addPathSegments("api/v1/spa/vehicles").apply {
            if (vehicleId != null) addPathSegment(vehicleId)
            path.forEach { addPathSegment(it) }
        }.build()
        val profile = grant.profile
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("ccsp-service-id", profile.ccspServiceId)
            .header("ccsp-application-id", profile.ccspApplicationId)
            .header("Stamp", CcapiStamp.compute(profile, clock() / 1000))
            .header("ccsp-device-id", grant.deviceId)
            .header("Ccuccs2protocolsupport", ccs2.toString())
            .header("User-Agent", profile.ccapiUserAgent)
        val request = if (jsonBody == null) {
            builder.get().build()
        } else {
            builder.post(jsonBody.toByteArray(Charsets.UTF_8).toRequestBody(JSON)).build()
        }

        // S8: el permiso exime de contar, no del bloqueo que se haya fijado después de la reserva.
        val allowed = if (permit?.consume() == true) !gate.isBlocked() else gate.tryAcquire()
        if (!allowed) return CallOutcome.NotSent
        val (code, body) = try {
            client.newCall(request).await().use { response -> response.code to response.peekBody(MAX_BODY_BYTES).string() }
        } catch (e: IOException) {
            // La excepción no se guarda: su mensaje puede llevar el host o detalles de la conexión.
            return CallOutcome.NetworkFailure
        }
        if (code == HTTP_TOO_MANY_REQUESTS) gate.reportRateLimited()
        return CallOutcome.Answered(code, parse(body, code))
    }

    private fun ccs2Of(vehicle: Vehicle): Int = vehicle.ccs2ProtocolSupport ?: NO_CCS2

    /** El token se guarda sin «Bearer »; si lo trajera, se quita (como `KiaAuthApi.bare`). */
    private fun bare(token: String): String = token.removePrefix("Bearer ").trim()

    private fun digits(value: Int, width: Int): String = value.toString().padStart(width, '0')

    private companion object {
        const val NO_CCS2 = 0
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val MAX_BODY_BYTES = 1024L * 1024
        val VEHICLE_ID = Regex("^[A-Za-z0-9-]{1,64}$")
        val JSON = "application/json".toMediaType()
    }
}
