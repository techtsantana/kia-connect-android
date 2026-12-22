// Derivado de hyundai_kia_connect_api (MIT), hyundai_kia_connect_api/ApiImplType1.py y KiaUvoApiEU.py.
package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * Pasa `resMsg` de `location/park`, `tripinfo` y `drvhistory` a sus modelos (`_set_cached_location_park`,
 * `update_month_trip_info`, `update_day_trip_info` y `_get_driving_info` de upstream). Tolerante: lo que no se
 * entiende es null, y nunca lanza (solo `as?` y los `*OrNull` de [JsonPaths]).
 */
internal object TripStatsMapper {

    private const val COMPACT_DATE_TIME_LENGTH = 14
    private const val COMPACT_DATE_LENGTH = 8
    private const val COMPACT_MONTH_LENGTH = 6
    private val MONTH_YEARS = 2000..2099

    /**
     * `resMsg.gpsDetail` (si es un objeto no vacío) o `resMsg`. Lat/lon ausentes o 0/0 → las dos null. `raw` es solo ese
     * objeto de ubicación (S10 de #7), no el `resMsg` entero.
     */
    fun parkLocation(resMsg: JsonObject): ParkLocation {
        val location = (resMsg["gpsDetail"] as? JsonObject)?.takeIf { it.isNotEmpty() } ?: resMsg
        val lat = JsonPaths.double(JsonPaths.path(location, "coord.lat"))
        val lon = JsonPaths.double(JsonPaths.path(location, "coord.lon"))
        val known = lat != null && lon != null && !(lat == 0.0 && lon == 0.0)
        return ParkLocation(
            latitude = if (known) lat else null,
            longitude = if (known) lon else null,
            time = compactLocalTime(JsonPaths.string(location["time"])),
            raw = location,
        )
    }

    /** Con `monthTripDayCnt > 0` o `tripDayList` no vacío, totales y días; si no, vacío. */
    fun monthTrips(resMsg: JsonObject, month: YearMonth): MonthTrips {
        val dayCount = JsonPaths.int(resMsg["monthTripDayCnt"]) ?: 0
        val dayList = resMsg["tripDayList"] as? JsonArray
        if (dayCount <= 0 && dayList.isNullOrEmpty()) return MonthTrips(month, null, emptyList(), resMsg)
        val days = dayList.orEmpty().mapNotNull { element ->
            val day = element as? JsonObject ?: return@mapNotNull null
            DayTripCount(day = JsonPaths.string(day["tripDayInMonth"]), tripCount = JsonPaths.int(day["tripCntDay"]))
        }
        return MonthTrips(month, summary(resMsg), days, resMsg)
    }

    /** `dayTripList[0]`: sus totales y `tripList`. Sin `dayTripList`, vacío. */
    fun dayTrips(resMsg: JsonObject, day: LocalDate): DayTrips {
        val first = (resMsg["dayTripList"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: return DayTrips(day, null, emptyList(), resMsg)
        val trips = (first["tripList"] as? JsonArray).orEmpty().mapNotNull { element ->
            val trip = element as? JsonObject ?: return@mapNotNull null
            Trip(time = JsonPaths.string(trip["tripTime"]), summary = summary(trip))
        }
        return DayTrips(day, summary(first), trips, resMsg)
    }

    /** `drivingInfo[]` → periodos; `drivingInfoDetail[]` → días, o meses en «desde siempre» (#37). */
    fun drivingHistory(resMsg: JsonObject, period: DrivingPeriod): DrivingHistory {
        val periods = objects(resMsg["drivingInfo"]).map { info ->
            DrivingPeriodStats(
                drivingPeriod = JsonPaths.int(info["drivingPeriod"]),
                totalConsumed = JsonPaths.double(info["totalPwrCsp"]),
                regenerated = JsonPaths.double(info["regenPwr"]),
                distance = JsonPaths.double(info["calculativeOdo"]) ?: JsonPaths.double(info["calculativeodo"]),
                engineConsumption = JsonPaths.double(info["motorPwrCsp"]),
                climateConsumption = JsonPaths.double(info["climatePwrCsp"]),
                electronicsConsumption = JsonPaths.double(info["eDPwrCsp"]),
                batteryCareConsumption = JsonPaths.double(info["batteryMgPwrCsp"]),
            )
        }
        val daily = objects(resMsg["drivingInfoDetail"]).map { day ->
            val drivingDate = JsonPaths.string(day["drivingDate"])
            DailyDrivingStats(
                date = compactDate(drivingDate),
                totalConsumed = JsonPaths.double(day["totalPwrCsp"]),
                engineConsumption = JsonPaths.double(day["motorPwrCsp"]),
                climateConsumption = JsonPaths.double(day["climatePwrCsp"]),
                electronicsConsumption = JsonPaths.double(day["eDPwrCsp"]),
                batteryCareConsumption = JsonPaths.double(day["batteryMgPwrCsp"]),
                regenerated = JsonPaths.double(day["regenPwr"]),
                distance = JsonPaths.double(day["calculativeOdo"]),
                month = compactMonth(drivingDate),
            )
        }
        return DrivingHistory(period, periods, daily, resMsg)
    }

    private fun summary(obj: JsonObject) = TripSummary(
        driveTime = JsonPaths.double(obj["tripDrvTime"]),
        idleTime = JsonPaths.double(obj["tripIdleTime"]),
        distance = JsonPaths.double(obj["tripDist"]),
        averageSpeed = JsonPaths.double(obj["tripAvgSpeed"]),
        maxSpeed = JsonPaths.double(obj["tripMaxSpeed"]),
    )

    private fun objects(element: JsonElement?): List<JsonObject> =
        (element as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    /** `yyyyMMddHHmmss` en la hora local de los datos EU (`Europe/Berlin`); otro formato → null. */
    private fun compactLocalTime(value: String?): Instant? {
        if (value == null || value.length != COMPACT_DATE_TIME_LENGTH || !value.all { it in '0'..'9' }) return null
        val parts = listOf(0..3, 4..5, 6..7, 8..9, 10..11, 12..13).map { value.substring(it).toIntOrNull() ?: return null }
        val dateTime = try {
            LocalDateTime.of(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
        } catch (e: DateTimeException) {
            // Fecha imposible: se descarta sin guardar la excepción, que lleva el valor.
            return null
        }
        return dateTime.atZone(Ccs2StatusMapper.EU_DATA_ZONE).toInstant()
    }

    /** `yyyyMMdd`; otro formato → null. */
    private fun compactDate(value: String?): LocalDate? {
        if (value == null || value.length != COMPACT_DATE_LENGTH || !value.all { it in '0'..'9' }) return null
        val parts = listOf(0..3, 4..5, 6..7).map { value.substring(it).toIntOrNull() ?: return null }
        return try {
            LocalDate.of(parts[0], parts[1], parts[2])
        } catch (e: DateTimeException) {
            null
        }
    }

    /**
     * `yyyyMM`, así llega el detalle de «desde siempre» (#37); otro formato → null. El límite de años evita leer un
     * `yyMMdd` como un mes de otro siglo.
     */
    private fun compactMonth(value: String?): YearMonth? {
        if (value == null || value.length != COMPACT_MONTH_LENGTH || !value.all { it in '0'..'9' }) return null
        val year = value.substring(0, 4).toIntOrNull()?.takeIf { it in MONTH_YEARS } ?: return null
        val month = value.substring(4).toIntOrNull()?.takeIf { it in 1..12 } ?: return null
        return YearMonth.of(year, month)
    }
}
