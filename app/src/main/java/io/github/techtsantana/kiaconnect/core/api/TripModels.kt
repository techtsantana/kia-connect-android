package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * Ubicación de aparcamiento (`location/park`). Coordenadas 0/0 o ausentes → null (como upstream). `toString` no
 * imprime la posición, la hora (#8) ni [raw].
 */
data class ParkLocation(val latitude: Double?, val longitude: Double?, val time: Instant?, val raw: JsonObject) {
    override fun toString(): String =
        "ParkLocation(position=${if (latitude == null) "null" else "<redactado>"}, " +
            "time=${if (time == null) "null" else "<redactado>"}, raw=<omitido>)"
}

/*
 * S11 de #7: horas, distancias, velocidades y consumos son hábitos de conducción (dato personal). Ningún `toString`
 * de este fichero los imprime: los modelos sueltos dan `<redactado>` y los contenedores solo tamaños.
 */

/** Totales de un viaje, un día o un mes. Unidades no verificadas: se exponen tal cual llegan. */
data class TripSummary(
    val driveTime: Double?,
    val idleTime: Double?,
    val distance: Double?,
    val averageSpeed: Double?,
    val maxSpeed: Double?,
) {
    override fun toString(): String = "TripSummary(<redactado>)"
}

/** Una entrada de `tripDayList`: el día (`tripDayInMonth`, tal cual) y el número de viajes. */
data class DayTripCount(val day: String?, val tripCount: Int?) {
    override fun toString(): String = "DayTripCount(<redactado>)"
}

/** `tripinfo` de un mes. Sin viajes: [summary] null y [days] vacío. */
data class MonthTrips(val month: YearMonth, val summary: TripSummary?, val days: List<DayTripCount>, val raw: JsonObject) {
    override fun toString(): String = "MonthTrips(month=$month, days=${days.size}, raw=<omitido>)"
}

/** Un viaje del día: la hora (`tripTime`, tal cual) y sus totales. */
data class Trip(val time: String?, val summary: TripSummary) {
    override fun toString(): String = "Trip(<redactado>)"
}

/** `tripinfo` de un día. Sin viajes: [summary] null y [trips] vacío. */
data class DayTrips(val day: LocalDate, val summary: TripSummary?, val trips: List<Trip>, val raw: JsonObject) {
    override fun toString(): String = "DayTrips(day=$day, trips=${trips.size}, raw=<omitido>)"
}

/** `periodTarget` de `drvhistory`. */
enum class DrivingPeriod(val periodTarget: Int) { LAST_30_DAYS(0), ALL_TIME(1) }

/** Una entrada de `drivingInfo`. Las cuatro partes del consumo (#37) son null si no llegan. */
data class DrivingPeriodStats(
    val drivingPeriod: Int?,
    val totalConsumed: Double?,
    val regenerated: Double?,
    val distance: Double?,
    val engineConsumption: Double? = null,
    val climateConsumption: Double? = null,
    val electronicsConsumption: Double? = null,
    val batteryCareConsumption: Double? = null,
) {
    override fun toString(): String = "DrivingPeriodStats(<redactado>)"
}

/** Una entrada de `drivingInfoDetail`: un día ([date]) o, en «desde siempre», un mes ([month], #37). Nunca los dos. */
data class DailyDrivingStats(
    val date: LocalDate?,
    val totalConsumed: Double?,
    val engineConsumption: Double?,
    val climateConsumption: Double?,
    val electronicsConsumption: Double?,
    val batteryCareConsumption: Double?,
    val regenerated: Double?,
    val distance: Double?,
    val month: YearMonth? = null,
) {
    override fun toString(): String = "DailyDrivingStats(<redactado>)"
}

/** `drvhistory` de un periodo. */
data class DrivingHistory(
    val period: DrivingPeriod,
    val periods: List<DrivingPeriodStats>,
    val daily: List<DailyDrivingStats>,
    val raw: JsonObject,
) {
    override fun toString(): String = "DrivingHistory(period=$period, periods=${periods.size}, daily=${daily.size}, raw=<omitido>)"
}
