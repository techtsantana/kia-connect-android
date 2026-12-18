package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * Ubicación de aparcamiento (`location/park`). Coordenadas 0/0 o ausentes → null (como upstream). `toString` no
 * imprime la posición ni [raw].
 */
data class ParkLocation(val latitude: Double?, val longitude: Double?, val time: Instant?, val raw: JsonObject) {
    override fun toString(): String =
        "ParkLocation(position=${if (latitude == null) "null" else "<redactado>"}, time=$time, raw=<omitido>)"
}

/** Totales de un viaje, un día o un mes. Unidades no verificadas: se exponen tal cual llegan. */
data class TripSummary(
    val driveTime: Double?,
    val idleTime: Double?,
    val distance: Double?,
    val averageSpeed: Double?,
    val maxSpeed: Double?,
)

/** Una entrada de `tripDayList`: el día (`tripDayInMonth`, tal cual) y el número de viajes. */
data class DayTripCount(val day: String?, val tripCount: Int?)

/** `tripinfo` de un mes. Sin viajes: [summary] null y [days] vacío. */
data class MonthTrips(val month: YearMonth, val summary: TripSummary?, val days: List<DayTripCount>, val raw: JsonObject) {
    override fun toString(): String = "MonthTrips(month=$month, summary=$summary, days=$days, raw=<omitido>)"
}

/** Un viaje del día: la hora (`tripTime`, tal cual) y sus totales. */
data class Trip(val time: String?, val summary: TripSummary)

/** `tripinfo` de un día. Sin viajes: [summary] null y [trips] vacío. */
data class DayTrips(val day: LocalDate, val summary: TripSummary?, val trips: List<Trip>, val raw: JsonObject) {
    override fun toString(): String = "DayTrips(day=$day, summary=$summary, trips=$trips, raw=<omitido>)"
}

/** `periodTarget` de `drvhistory`. */
enum class DrivingPeriod(val periodTarget: Int) { LAST_30_DAYS(0), ALL_TIME(1) }

/** Una entrada de `drivingInfo`. */
data class DrivingPeriodStats(
    val drivingPeriod: Int?,
    val totalConsumed: Double?,
    val regenerated: Double?,
    val distance: Double?,
)

/** Una entrada de `drivingInfoDetail` (un día). */
data class DailyDrivingStats(
    val date: LocalDate?,
    val totalConsumed: Double?,
    val engineConsumption: Double?,
    val climateConsumption: Double?,
    val electronicsConsumption: Double?,
    val batteryCareConsumption: Double?,
    val regenerated: Double?,
    val distance: Double?,
)

/** `drvhistory` de un periodo. */
data class DrivingHistory(
    val period: DrivingPeriod,
    val periods: List<DrivingPeriodStats>,
    val daily: List<DailyDrivingStats>,
    val raw: JsonObject,
) {
    override fun toString(): String = "DrivingHistory(period=$period, periods=$periods, daily=$daily, raw=<omitido>)"
}
