package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** Una fila de la comparación entre dos meses. `toString` sin valores: son hábitos de conducción (S11 de #7). */
class ComparisonRow(val label: String, val current: String, val previous: String, val change: String) {
    override fun toString(): String = "ComparisonRow(label=$label)"
}

/** La comparación de un mes con el anterior, ya en texto. `toString`: solo el número de filas. */
class MonthComparison(
    val title: String,
    val currentLabel: String,
    val previousLabel: String,
    val note: String,
    val rows: List<ComparisonRow>,
) {
    override fun toString(): String = "MonthComparison(rows=${rows.size})"
}

/**
 * Medias del mes, viaje más largo y comparación con el mes anterior (#37). Kotlin puro: solo cuenta con lo ya leído en la
 * visita. Un valor negativo, NaN o infinito cuenta como sin lectura; ningún cero entra en una media ni en un porcentaje,
 * y ningún resultado se redondea sin comprobar antes que es finito.
 */
object TripsSummaryFormat {

    const val NOT_COMPUTABLE = "no se puede calcular"
    const val TOO_FEW_DAYS = "pocos días para comparar"

    /** Con menos días que estos en alguno de los dos meses no se da diferencia. */
    const val MIN_DAYS = 7

    val ZONE: ZoneId = ZoneId.of("Europe/Madrid")

    /**
     * Días naturales de [month] que cubre una lectura hecha en [readAtMillis]: todos si el mes ya había acabado, hasta el
     * día de la lectura si estaba en curso, 0 si no había empezado. Cuenta la hora de lectura, no la actual.
     */
    fun coveredDays(month: YearMonth, readAtMillis: Long): Int {
        val readOn = readOn(readAtMillis)
        val readMonth = YearMonth.from(readOn)
        return when {
            month.isBefore(readMonth) -> month.lengthOfMonth()
            month == readMonth -> readOn.dayOfMonth
            else -> 0
        }
    }

    /** Medias del mes, o null si no tiene viajes. */
    fun averages(trips: MonthTrips, readAtMillis: Long): InfoBlock? {
        if (hasNoTrips(trips)) return null
        val count = tripTotal(trips)
        val days = daysWithTrips(trips)?.size
        val distance = trips.summary?.distance
        return InfoBlock(
            title = if (isPartial(trips.month, readAtMillis)) "Medias de lo que va de mes" else "Medias del mes",
            rows = listOf(
                InfoRow("Viajes", count?.let { number(it.toDouble()) } ?: StatusFormat.NO_READING),
                InfoRow("Días con viajes", days?.toString() ?: StatusFormat.NO_READING),
                InfoRow("Distancia por viaje", kilometres(ratio(distance, count?.toDouble()))),
                InfoRow("Distancia por día con viajes", kilometres(ratio(distance, days?.toDouble()))),
                InfoRow("Ralentí", idleShare(trips.summary?.idleTime, trips.summary?.driveTime)),
            ),
            note = "Lo calcula la app. Las unidades (km y min) están sin verificar.",
        )
    }

    /**
     * El viaje más largo de los días abiertos en la visita ([opened]), diciendo cuántos son: Kia no lo da en el resumen del
     * mes. Solo dice «del mes» si están abiertos todos los días con viajes y cuadran. Null si el mes no tiene viajes.
     */
    fun longestTrip(trips: MonthTrips, opened: List<DayTrips>, readAtMillis: Long): InfoBlock? {
        if (hasNoTrips(trips)) return null
        val days = opened.filter { YearMonth.from(it.day) == trips.month }.sortedBy { it.day }
        if (days.isEmpty()) return InfoBlock(LONGEST_TITLE, emptyList(), note = LONGEST_UNREAD)
        val expected = daysWithTrips(trips)
        val candidates = days.flatMap { day ->
            day.trips.mapNotNull { trip -> measurable(trip.summary.distance)?.let { Candidate(day.day, trip.time, it) } }
        }
        // maxByOrNull se queda con el primero en un empate: el de fecha anterior y, dentro del día, el primero recibido.
        val longest = candidates.maxByOrNull { it.distance }
        val note = when {
            longest == null || expected == null || !isComplete(expected, days) -> partialNote(days, expected)
            isPartial(trips.month, readAtMillis) -> "De todos los viajes de lo que va de mes, según lo leído."
            else -> "De todos los viajes del mes."
        }
        val rows = if (longest == null) {
            listOf(InfoRow("Distancia", StatusFormat.NO_READING))
        } else {
            listOf(
                InfoRow("Distancia", "${number(longest.distance)} km $UNVERIFIED"),
                InfoRow("Cuándo", whenText(longest)),
            )
        }
        return InfoBlock(LONGEST_TITLE, rows, note = note)
    }

    /**
     * [current] frente a [previous]. La diferencia sale siempre de la media por día natural, también entre meses completos:
     * comparar totales con un mes a medias engaña. Null si el mes anterior no tiene viajes.
     */
    fun compare(
        current: MonthTrips,
        currentReadAt: Long,
        previous: MonthTrips,
        previousReadAt: Long,
    ): MonthComparison? {
        if (hasNoTrips(previous)) return null
        val now = Side(current, coveredDays(current.month, currentReadAt))
        val before = Side(previous, coveredDays(previous.month, previousReadAt))
        return MonthComparison(
            title = "Comparación con ${TripsFormat.monthLabel(previous.month)}",
            currentLabel = capitalized(current.month),
            previousLabel = capitalized(previous.month),
            note = comparisonNote(current.month, currentReadAt, previous.month, previousReadAt),
            rows = listOf(
                perDayRow("Viajes", null, now, before) { side -> tripTotal(side.trips)?.toDouble() },
                perDayRow("Distancia", "km", now, before) { side -> side.trips.summary?.distance },
                perDayRow("Tiempo de conducción", "min", now, before) { side -> side.trips.summary?.driveTime },
                perDayRow("Tiempo al ralentí", "min", now, before) { side -> side.trips.summary?.idleTime },
                speedRow(now, before),
            ),
        )
    }

    /** El texto cuando el mes anterior, [month], no tiene viajes. */
    fun noPrevious(month: YearMonth): String =
        "No constan viajes en ${TripsFormat.monthLabel(month)}: no hay con qué comparar."

    // --- Meses y días ----------------------------------------------------------------------------------------

    /** Un viaje de un día abierto, con distancia medible. */
    private class Candidate(val day: LocalDate, val time: String?, val distance: Double)

    /** Un mes de la comparación y los días que cubre su lectura. */
    private class Side(val trips: MonthTrips, val days: Int)

    private fun readOn(readAtMillis: Long): LocalDate = Instant.ofEpochMilli(readAtMillis).atZone(ZONE).toLocalDate()

    /** El mes estaba en curso al leerlo, también si era su último día. */
    private fun isPartial(month: YearMonth, readAtMillis: Long): Boolean = month == YearMonth.from(readOn(readAtMillis))

    private fun hasNoTrips(trips: MonthTrips): Boolean = trips.summary == null && trips.days.isEmpty()

    /** Suma de viajes del mes; null si no hay lista de días o alguna entrada no trae un número válido. */
    private fun tripTotal(trips: MonthTrips): Long? {
        if (trips.days.isEmpty()) return null
        var total = 0L
        for (entry in trips.days) {
            val count = entry.tripCount
            if (count == null || count < 0) return null
            total += count
        }
        return total
    }

    /**
     * Cada día con viajes y cuántos; null si alguna entrada no trae un día reconocible o un número válido, o si no hay lista
     * de días: con totales del mes y sin lista, «0 días con viajes» sería falso.
     */
    private fun daysWithTrips(trips: MonthTrips): Map<LocalDate, Long>? {
        if (trips.days.isEmpty()) return null
        val counts = HashMap<LocalDate, Long>()
        for (entry in trips.days) {
            val day = TripsFormat.dayOf(entry.day, trips.month)
            val count = entry.tripCount
            if (day == null || count == null || count < 0) return null
            counts[day] = (counts[day] ?: 0L) + count
        }
        return counts.filterValues { it > 0L }
    }

    /** Los días abiertos con viajes son justo los del mes, con tantos viajes como dice y todos con distancia válida. */
    private fun isComplete(expected: Map<LocalDate, Long>, opened: List<DayTrips>): Boolean {
        val counts = opened.filter { it.trips.isNotEmpty() }.associate { it.day to it.trips.size.toLong() }
        return counts == expected && opened.all { day -> day.trips.all { valid(it.summary.distance) != null } }
    }

    /**
     * K de N: K son solo los días abiertos cuyos viajes cuadran con los del mes. Un día abierto no se vuelve a leer en la
     * visita: si después se conduce y se actualiza el mes, se queda viejo. No cuenta, y se dice.
     */
    private fun partialNote(opened: List<DayTrips>, expected: Map<LocalDate, Long>?): String {
        val withTrips = opened.count { it.trips.isNotEmpty() }
        if (expected == null) return "$LONGEST_PARTIAL: $withTrips. $DAY_COST"
        val (matching, different) = opened.partition { it.trips.size.toLong() == (expected[it.day] ?: 0L) }
        val sentences = mutableListOf("$LONGEST_PARTIAL: ${matching.count { it.trips.isNotEmpty() }} de ${expected.size}.")
        if (different.isNotEmpty()) {
            val days = if (different.size == 1) "1 día abierto" else "${different.size} días abiertos"
            sentences += "En $days, los viajes leídos no cuadran con los del mes: puede faltar alguno."
        }
        if (opened.any { day -> day.trips.any { valid(it.summary.distance) == null } }) {
            sentences += "Falta la distancia de algún viaje."
        }
        // Con todos los días abiertos no queda ninguno por el que pagar.
        if (!opened.map { it.day }.containsAll(expected.keys)) sentences += DAY_COST
        return sentences.joinToString(" ")
    }

    private fun whenText(trip: Candidate): String {
        val day = TripsFormat.dayLabel(trip.day)
        val time = clockOf(trip.time) ?: return day
        return "$day a las $time"
    }

    /** "HHmmss" o "HHmm" con una hora posible → «HH:mm»; otra forma → null. */
    private fun clockOf(value: String?): String? {
        val text = value?.trim() ?: return null
        if ((text.length != 4 && text.length != 6) || !text.all { it in '0'..'9' }) return null
        val hour = text.substring(0, 2)
        val minute = text.substring(2, 4)
        return if (hour <= "23" && minute <= "59") "$hour:$minute" else null
    }

    // --- Comparación -----------------------------------------------------------------------------------------

    private fun perDayRow(
        label: String,
        unit: String?,
        now: Side,
        before: Side,
        value: (Side) -> Double?,
    ): ComparisonRow = ComparisonRow(
        label = label,
        current = withPerDay(value(now), unit, now.days),
        previous = withPerDay(value(before), unit, before.days),
        change = change(perDay(value(now), now.days), perDay(value(before), before.days), now, before, " por día"),
    )

    private fun speedRow(now: Side, before: Side): ComparisonRow {
        val current = now.trips.summary?.averageSpeed
        val previous = before.trips.summary?.averageSpeed
        return ComparisonRow(
            label = "Velocidad media",
            current = amount(current, "km/h"),
            previous = amount(previous, "km/h"),
            change = change(current, previous, now, before, ""),
        )
    }

    private fun perDay(value: Double?, days: Int): Double? = ratio(value, days.toDouble())

    /** «850 km (38,6 km por día)»; sin media posible, solo el valor. */
    private fun withPerDay(value: Double?, unit: String?, days: Int): String {
        val total = amount(value, unit)
        val average = perDay(value, days) ?: return total
        return "$total (${amount(average, unit)} por día)"
    }

    private fun amount(value: Double?, unit: String?): String {
        val known = valid(value) ?: return StatusFormat.NO_READING
        return if (unit == null) number(known) else "${number(known)} $unit"
    }

    /** La diferencia de [a] sobre [b] en texto, con los valores sin redondear. */
    private fun change(a: Double?, b: Double?, now: Side, before: Side, suffix: String): String {
        if (now.days < MIN_DAYS || before.days < MIN_DAYS) return TOO_FEW_DAYS
        val current = measurable(a) ?: return NOT_COMPUTABLE
        val previous = measurable(b) ?: return NOT_COMPUTABLE
        val percent = (current - previous) / previous * 100
        if (!percent.isFinite()) return NOT_COMPUTABLE
        if (percent > MANY_TIMES) return "más de 10 veces más$suffix"
        val rounded = percent.roundToInt()
        val text = when {
            rounded == 0 -> "casi igual"
            // Hay viajes en los dos meses: no puede ser un 100 % menos.
            rounded == -100 -> "casi 100 % menos"
            rounded > 0 -> "$rounded % más"
            else -> "${abs(rounded)} % menos"
        }
        return "$text$suffix"
    }

    private fun comparisonNote(current: YearMonth, currentReadAt: Long, previous: YearMonth, previousReadAt: Long): String {
        val partial = listOf(current to currentReadAt, previous to previousReadAt)
            .filter { (month, readAt) -> isPartial(month, readAt) }
            .joinToString(" y ") { (month, readAt) ->
                "${capitalized(month)} va por el día ${coveredDays(month, readAt)} de ${month.lengthOfMonth()}"
            }
        val reason = if (partial.isEmpty()) {
            "No todos los meses duran lo mismo: la diferencia se calcula con la media por día."
        } else {
            "$partial, y ese día puede estar sin acabar. Por eso la diferencia se calcula con la media por día, no con el total."
        }
        return "$reason Las unidades (km, min y km/h) están sin verificar."
    }

    private fun capitalized(month: YearMonth): String =
        TripsFormat.monthLabel(month).replaceFirstChar { it.titlecase(SPANISH) }

    // --- Cuentas ---------------------------------------------------------------------------------------------

    private fun valid(value: Double?): Double? = value?.takeIf { it.isFinite() && it >= 0.0 }

    private fun measurable(value: Double?): Double? = valid(value)?.takeIf { it > 0.0 }

    /** [a] / [b] si los dos son medibles y el resultado es finito; si no, null. */
    private fun ratio(a: Double?, b: Double?): Double? {
        val top = measurable(a) ?: return null
        val bottom = measurable(b) ?: return null
        return (top / bottom).takeIf { it.isFinite() }
    }

    private fun kilometres(value: Double?): String = value?.let { "${number(it)} km" } ?: NOT_COMPUTABLE

    /** Proporción, no una parte: no se sabe si el ralentí va dentro del tiempo de conducción. */
    private fun idleShare(idle: Double?, drive: Double?): String {
        val share = ratio(idle, drive)?.takeIf { it <= 1.0 } ?: return NOT_COMPUTABLE
        val rounded = (share * 100).roundToInt()
        val text = if (rounded == 0) "a menos del 1 %" else "al $rounded %"
        return "equivale $text del tiempo de conducción"
    }

    private const val LONGEST_TITLE = "Viaje más largo"
    private const val LONGEST_PARTIAL = "Solo de los días que has abierto"
    private const val DAY_COST = "Cada día que abras cuesta 1 petición."
    private const val LONGEST_UNREAD = "Kia no lo da en el resumen del mes. Abre un día de la lista y saldrá aquí. " +
        "Cada día cuesta 1 petición."
    private const val MANY_TIMES = 900.0
}
