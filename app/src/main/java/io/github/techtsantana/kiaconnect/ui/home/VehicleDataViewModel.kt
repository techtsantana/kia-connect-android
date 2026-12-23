package io.github.techtsantana.kiaconnect.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.techtsantana.kiaconnect.core.RawJsonRedactor
import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.api.DayTrips
import io.github.techtsantana.kiaconnect.core.api.DrivingHistory
import io.github.techtsantana.kiaconnect.core.api.DrivingPeriod
import io.github.techtsantana.kiaconnect.core.api.MonthTrips
import io.github.techtsantana.kiaconnect.core.api.ParkLocation
import io.github.techtsantana.kiaconnect.core.api.ServerErrorKind
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.budget.BudgetStatus
import io.github.techtsantana.kiaconnect.core.read.ReadError
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.core.readings.HistoryView
import io.github.techtsantana.kiaconnect.core.readings.SavingMode
import io.github.techtsantana.kiaconnect.ui.AppGateway
import io.github.techtsantana.kiaconnect.ui.HomeSection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Qué ofrece una pantalla de datos tras un error (#9). */
enum class DataAction { RETRY, LOGIN, IMPORT_PROFILE, LOGOUT, NONE }

/** De dónde sale el estado mostrado: la caché del servidor de Kia o una lectura forzada. */
enum class StatusSource { SERVER_CACHE, FORCED }

/** Estado de una lectura de la visita. */
sealed interface Load<out T> {
    data object Idle : Load<Nothing>

    data object Loading : Load<Nothing>

    /** [fetchedAtMillis]: cuándo lo leyó la app. `toString` sin datos del coche. */
    class Loaded<T>(val value: T, val fetchedAtMillis: Long) : Load<T> {
        override fun toString(): String = "Loaded(<redactado>)"
    }

    /** `ApiError.Server` con `kind` NO_DATA o UNSUPPORTED: Kia no tiene ese dato para este coche o periodo. */
    data object NoData : Load<Nothing>

    /** [message]: el `userMessage` del error, sin datos de la respuesta. */
    data class Failed(val message: String, val action: DataAction) : Load<Nothing>
}

/** El estado mostrado y su fuente. `toString` sin datos. */
class StatusView(val status: VehicleStatus, val source: StatusSource) {
    override fun toString(): String = "StatusView(source=$source)"
}

sealed interface ForceState {
    data object Idle : ForceState

    data class Confirming(val preview: ForcePreview) : ForceState

    data object Running : ForceState

    data class Failed(val message: String) : ForceState
}

/** Un bloque de la vista en crudo. [text] ya está redactado (RawJsonRedactor); `toString` no lo incluye. */
data class RawEntry(val title: String, val fetchedAtMillis: Long, val text: String) {
    override fun toString(): String = "RawEntry(title=$title)"
}

/**
 * Los días leídos del mes visible (#37), por fecha. Una lista suelta diría en su `toString` qué días se ha conducido.
 */
class OpenedDays(val days: List<DayTrips>) {
    override fun toString(): String = "OpenedDays(days=${days.size})"
}

/**
 * Datos del coche elegido durante UNA visita a `Home` (#9). Vive en el dueño de la ruta (`RouteScopes`): cambiar de
 * sección lo conserva y salir de `Home` lo borra, con todo lo leído. Esta clase no guarda nada en
 * disco: el historial de lecturas (#38), si está activado, lo guarda el núcleo al leer el estado.
 *
 * - Crearlo no hace ninguna petición. Abrir una sección de datos por primera vez en la visita hace su petición (una);
 *   volver a ella no repite nada. Repetir es «Actualizar» ([refreshStatus]…), y solo si el error lo ofrece.
 * - Un mes, un día o un periodo ya leídos en la visita no se vuelven a pedir.
 * - El mes anterior solo se pide al tocar «Comparar» ([compareWithPreviousMonth], #37) y solo si no está ya leído.
 * - Tras cada lectura se relee el contador (local, sin petición).
 * - Lo guardado (#38) se enseña aparte ([savedSeries], [lastSavedAt]) y nunca entra en [status]: no es una lectura de
 *   ahora ni sirve para «Forzar lectura». Leerlo no hace peticiones.
 * - La vista en crudo solo recibe texto ya redactado: el JSON de Kia sin redactar no sale de esta clase
 *   (UiRulesTest.rawOnlyThroughRedactor).
 */
class VehicleDataViewModel(
    private val gateway: AppGateway,
    /** La ficha mínima de `AppRoute.Home`: sin VIN. */
    val vehicle: Vehicle,
    private val clock: () -> Long = System::currentTimeMillis,
    private val calendarZone: ZoneId = ZoneId.of("Europe/Madrid"),
) : ViewModel() {

    private val _status = MutableStateFlow<Load<StatusView>>(Load.Idle)
    private val _location = MutableStateFlow<Load<ParkLocation>>(Load.Idle)
    private val _month = MutableStateFlow(currentMonth())
    private val _monthTrips = MutableStateFlow<Load<MonthTrips>>(Load.Idle)
    private val _selectedDay = MutableStateFlow<LocalDate?>(null)
    private val _dayTrips = MutableStateFlow<Load<DayTrips>>(Load.Idle)
    private val _previousMonth = MutableStateFlow<Load<MonthTrips>>(Load.Idle)
    private val _previousMonthRead = MutableStateFlow(false)
    private val _openedDays = MutableStateFlow(OpenedDays(emptyList()))
    private val _historyPeriod = MutableStateFlow(DrivingPeriod.LAST_30_DAYS)
    private val _history = MutableStateFlow<Load<DrivingHistory>>(Load.Idle)
    private val _budget = MutableStateFlow<BudgetStatus?>(null)
    private val _budgetReadable = MutableStateFlow(true)
    private val _force = MutableStateFlow<ForceState>(ForceState.Idle)
    private val _rawEntries = MutableStateFlow<List<RawEntry>>(emptyList())
    private val _notice = MutableStateFlow<String?>(null)
    private val _visitUsed = MutableStateFlow<Int?>(null)
    private val _savedSeries = MutableStateFlow<HistoryView?>(null)
    private val _lastSavedAt = MutableStateFlow<Instant?>(null)
    private val _savingMode = MutableStateFlow<SavingMode?>(null)

    /** Consultas de lo guardado: solo se publica la última, por si una anterior acaba después. */
    private var savedReads = 0

    /** (día, usadas) del primer contador leído en la visita; null hasta entonces. */
    private var visitBase: Pair<LocalDate, Int>? = null

    // Lo ya leído en la visita (comportamiento 5): mueren con el ViewModel.
    private val monthCache = HashMap<YearMonth, Load<MonthTrips>>()
    private val dayCache = HashMap<LocalDate, Load<DayTrips>>()
    private val historyCache = HashMap<DrivingPeriod, Load<DrivingHistory>>()

    val status: StateFlow<Load<StatusView>> = _status.asStateFlow()
    val location: StateFlow<Load<ParkLocation>> = _location.asStateFlow()
    val month: StateFlow<YearMonth> = _month.asStateFlow()
    val monthTrips: StateFlow<Load<MonthTrips>> = _monthTrips.asStateFlow()
    val selectedDay: StateFlow<LocalDate?> = _selectedDay.asStateFlow()
    val dayTrips: StateFlow<Load<DayTrips>> = _dayTrips.asStateFlow()

    /** El mes anterior al visible, para comparar (#37). Idle hasta tocar «Comparar». */
    val previousMonth: StateFlow<Load<MonthTrips>> = _previousMonth.asStateFlow()

    /** El mes anterior ya está leído en la visita: comparar no cuesta nada. */
    val previousMonthRead: StateFlow<Boolean> = _previousMonthRead.asStateFlow()

    /** Los días del mes visible ya leídos en la visita. */
    val openedDays: StateFlow<OpenedDays> = _openedDays.asStateFlow()
    val historyPeriod: StateFlow<DrivingPeriod> = _historyPeriod.asStateFlow()
    val history: StateFlow<Load<DrivingHistory>> = _history.asStateFlow()

    /** null = sin leer todavía o ilegible (ver [budgetReadable]). */
    val budget: StateFlow<BudgetStatus?> = _budget.asStateFlow()
    val budgetReadable: StateFlow<Boolean> = _budgetReadable.asStateFlow()

    /** Peticiones contadas desde el primer contador leído en esta visita (#20); null hasta leerlo. Sin disco. */
    val visitUsed: StateFlow<Int?> = _visitUsed.asStateFlow()
    val force: StateFlow<ForceState> = _force.asStateFlow()

    /** Bloques de la vista en crudo, ya redactados. */
    val rawEntries: StateFlow<List<RawEntry>> = _rawEntries.asStateFlow()

    /** Lo guardado (#38), con sus valores: solo para «Evolución» y Ajustes. null = sin leer del disco. */
    val savedSeries: StateFlow<HistoryView?> = _savedSeries.asStateFlow()

    /** Solo la hora del último dato guardado, y solo con el historial activado: lo único que ve Inicio. */
    val lastSavedAt: StateFlow<Instant?> = _lastSavedAt.asStateFlow()

    /** null = sin leer, ilegible o de otro coche o cuenta sin poder borrarlo. */
    val savingMode: StateFlow<SavingMode?> = _savingMode.asStateFlow()

    /** Aviso de una línea (p. ej. «No se ha podido guardar el tope»). */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /**
     * STATUS, LOCATION, TRIPS y STATS cargan si están en Idle; RAW rehace sus bloques; OVERVIEW y SETTINGS releen el
     * contador y lo guardado (#38); HISTORY, solo lo guardado; LICENSES y UNUSED_FIELDS, nada.
     */
    fun onSectionOpened(section: HomeSection) {
        when (section) {
            HomeSection.STATUS -> if (_status.value == Load.Idle) loadStatus()
            HomeSection.LOCATION -> if (_location.value == Load.Idle) loadLocation()
            HomeSection.TRIPS -> if (_monthTrips.value == Load.Idle) loadMonth(_month.value)
            HomeSection.STATS -> if (_history.value == Load.Idle) loadHistory(_historyPeriod.value)
            HomeSection.RAW -> rebuildRaw()
            HomeSection.OVERVIEW, HomeSection.SETTINGS -> viewModelScope.launch {
                readBudget()
                readSaved()
            }
            HomeSection.HISTORY -> viewModelScope.launch { readSaved() }
            HomeSection.LICENSES, HomeSection.UNUSED_FIELDS -> Unit
        }
    }

    fun refreshStatus() {
        if (canRefresh(_status.value)) loadStatus()
    }

    fun refreshLocation() {
        if (canRefresh(_location.value)) loadLocation()
    }

    /** Conserva la comparación, que se rehace con el dato nuevo. Con la comparación en marcha, nada (#37). */
    fun refreshMonth() {
        if (_previousMonth.value == Load.Loading) return
        if (canRefresh(_monthTrips.value)) loadMonth(_month.value)
    }

    fun refreshHistory() {
        if (canRefresh(_history.value)) loadHistory(_historyPeriod.value)
    }

    /** Hasta el mes en curso (`Europe/Madrid`); lo leído en la visita se reutiliza. Con una carga en marcha, nada. */
    fun showMonth(month: YearMonth) {
        if (_previousMonth.value == Load.Loading) return
        if (month.isAfter(currentMonth()) || _monthTrips.value == Load.Loading || _dayTrips.value == Load.Loading) return
        if (month == _month.value && _monthTrips.value != Load.Idle) return
        _month.value = month
        _selectedDay.value = null
        _dayTrips.value = Load.Idle
        _previousMonth.value = Load.Idle
        updateFromVisit()
        val cached = monthCache[month]
        if (cached != null) _monthTrips.value = cached else loadMonth(month)
    }

    /**
     * Compara el mes visible con el anterior (#37), solo al tocar el botón. Cuesta 1 petición, o 0 si ese mes ya está leído
     * en la visita. Con una carga en marcha, sin el mes visible leído o con la comparación ya hecha, nada; tras un error,
     * solo si ofrece reintentar.
     */
    fun compareWithPreviousMonth() {
        if (_monthTrips.value !is Load.Loaded || _dayTrips.value == Load.Loading) return
        val current = _previousMonth.value
        if (current is Load.Loaded || current == Load.NoData || !canRefresh(current)) return
        val month = _month.value.minusMonths(1)
        val cached = monthCache[month]
        if (cached != null) _previousMonth.value = cached else loadPreviousMonth(month)
    }

    /**
     * Lo leído en la visita se reutiliza. Con una carga en marcha, nada. El mismo día otra vez solo vuelve a pedirse si
     * su error ofrece reintentar («Reintentar» de la pantalla).
     */
    fun openDay(day: LocalDate) {
        if (_previousMonth.value == Load.Loading) return
        if (_dayTrips.value == Load.Loading || _monthTrips.value == Load.Loading) return
        val current = _dayTrips.value
        if (day == _selectedDay.value && current != Load.Idle && !(current is Load.Failed && canRefresh(current))) return
        _selectedDay.value = day
        val cached = dayCache[day]
        if (cached != null) _dayTrips.value = cached else loadDay(day)
    }

    /** Lo leído en la visita se reutiliza. Con una carga en marcha, nada. */
    fun showHistory(period: DrivingPeriod) {
        if (_history.value == Load.Loading) return
        if (period == _historyPeriod.value && _history.value != Load.Idle) return
        _historyPeriod.value = period
        val cached = historyCache[period]
        if (cached != null) _history.value = cached else loadHistory(period)
    }

    /** Solo con el estado ya leído en esta visita (pendiente de #7): calcula la comprobación previa y pide confirmar. */
    fun requestForceRefresh() {
        val loaded = _status.value as? Load.Loaded<StatusView> ?: return
        val current = _force.value
        if (current != ForceState.Idle && current !is ForceState.Failed) return
        _force.value = ForceState.Confirming(ForcePreview.of(vehicle, loaded.value.status, _budget.value, clock()))
    }

    /**
     * Solo desde Confirming y sin motivo de rechazo. Pasa a Running ANTES de lanzar la corrutina (S6): un segundo toque
     * ve Running y no hace nada.
     */
    fun confirmForceRefresh() {
        val confirming = _force.value as? ForceState.Confirming ?: return
        if (!confirming.preview.canForce) return
        _force.value = ForceState.Running
        viewModelScope.launch {
            when (val result = gateway.forceRefresh(vehicle)) {
                is ReadResult.Success -> {
                    _status.value = Load.Loaded(StatusView(result.value, StatusSource.FORCED), clock())
                    _force.value = ForceState.Idle
                }
                is ReadResult.Failure -> _force.value = if (result.error == ReadError.Cancelled) {
                    ForceState.Idle
                } else {
                    ForceState.Failed(result.error.userMessage)
                }
            }
            readBudget()
            readSaved()
        }
    }

    /** Cierra el diálogo; con la lectura forzada en marcha no hace nada (el resultado llega igual). */
    fun dismissForce() {
        if (_force.value != ForceState.Running) _force.value = ForceState.Idle
    }

    fun setDailyLimit(limit: Int) {
        viewModelScope.launch {
            if (!gateway.setDailyLimit(limit)) _notice.value = LIMIT_NOT_SAVED
            readBudget()
        }
    }

    /** «Guardar historial» (#38): guarda desde la siguiente lectura que se pida, no la que ya se ve. */
    fun turnOnSaving() = changeSaved(TURN_ON_FAILED) { gateway.turnOnReadingHistory(vehicle) }

    /** También es el «No, gracias» de Inicio. Sin [erase], lo guardado se conserva y se sigue viendo en «Evolución». */
    fun turnOffSaving(erase: Boolean) {
        val failure = when {
            _savingMode.value == SavingMode.UNDECIDED -> ANSWER_NOT_SAVED
            erase -> TURN_OFF_AND_ERASE_FAILED
            else -> TURN_OFF_FAILED
        }
        changeSaved(failure) { gateway.turnOffReadingHistory(vehicle, erase) }
    }

    fun eraseSaved() = changeSaved(ERASE_FAILED) { gateway.clearReadingHistory(vehicle) }

    fun dismissNotice() {
        _notice.value = null
    }

    // --- Cargas ----------------------------------------------------------------------------------------------

    private fun loadStatus() =
        load(
            _status,
            call = { gateway.cachedStatus(vehicle) },
            wrap = { StatusView(it, StatusSource.SERVER_CACHE) },
            after = { readSaved() },
        )

    private fun loadLocation() = load(_location, call = { gateway.parkLocation(vehicle) }, wrap = { it })

    private fun loadMonth(month: YearMonth) = load(
        _monthTrips,
        call = { gateway.monthTrips(vehicle, month) },
        wrap = { it },
        onDone = {
            monthCache[month] = it
            updateFromVisit()
        },
    )

    /** El mes para comparar queda en la misma caché: ir después a él con «‹» no cuesta nada. */
    private fun loadPreviousMonth(month: YearMonth) = load(
        _previousMonth,
        call = { gateway.monthTrips(vehicle, month) },
        wrap = { it },
        onDone = {
            monthCache[month] = it
            updateFromVisit()
        },
    )

    private fun loadDay(day: LocalDate) = load(
        _dayTrips,
        call = { gateway.dayTrips(vehicle, day) },
        wrap = { it },
        onDone = {
            dayCache[day] = it
            updateFromVisit()
        },
    )

    /** Rehace [openedDays] y [previousMonthRead] con lo leído en la visita, para el mes visible. Sin peticiones. */
    private fun updateFromVisit() {
        val month = _month.value
        _previousMonthRead.value = monthCache.containsKey(month.minusMonths(1))
        _openedDays.value = OpenedDays(
            dayCache.filterKeys { YearMonth.from(it) == month }.toSortedMap().values
                .mapNotNull { (it as? Load.Loaded<DayTrips>)?.value },
        )
    }

    private fun loadHistory(period: DrivingPeriod) = load(
        _history,
        call = { gateway.drivingHistory(vehicle, period) },
        wrap = { it },
        onDone = { historyCache[period] = it },
    )

    /**
     * Pone Loading, hace UNA llamada al gateway y, al terminar, relee el contador. Con Loading ya puesto, nada.
     * Cancelled devuelve el estado anterior; Loaded y NoData quedan en la caché de la visita ([onDone]). [after]: lo último,
     * salga como salga.
     */
    private fun <R, T> load(
        target: MutableStateFlow<Load<T>>,
        call: suspend () -> ReadResult<R>,
        wrap: (R) -> T,
        onDone: (Load<T>) -> Unit = {},
        after: suspend () -> Unit = {},
    ) {
        val previous = target.value
        if (previous == Load.Loading) return
        target.value = Load.Loading
        viewModelScope.launch {
            val outcome: Load<T>? = when (val result = call()) {
                is ReadResult.Success -> Load.Loaded(wrap(result.value), clock())
                is ReadResult.Failure -> failureOf(result.error)
            }
            if (outcome == null) {
                target.value = previous
            } else {
                target.value = outcome
                if (outcome is Load.Loaded || outcome == Load.NoData) onDone(outcome)
            }
            readBudget()
            after()
        }
    }

    private fun changeSaved(failure: String, change: suspend () -> Boolean) {
        _notice.value = null
        viewModelScope.launch {
            if (!change()) _notice.value = failure
            readSaved()
        }
    }

    /** Relee lo guardado: local, sin peticiones. */
    private suspend fun readSaved() {
        val turn = ++savedReads
        val view = gateway.readingHistory(vehicle)
        if (turn != savedReads) return
        val available = view as? HistoryView.Available
        _savedSeries.value = view
        _savingMode.value = available?.mode
        _lastSavedAt.value = available?.takeIf { it.mode == SavingMode.ON }?.lastAt
    }

    private suspend fun readBudget() {
        val status = gateway.budgetStatus()
        _budget.value = status
        _budgetReadable.value = status != null
        if (status != null) updateVisitUsed(status)
    }

    /**
     * Peticiones de esta visita (#20), en memoria: la base es el primer contador leído en la visita; si cambia el día,
     * la base pasa a (día nuevo, 0).
     */
    private fun updateVisitUsed(status: BudgetStatus) {
        val base = visitBase
        _visitUsed.value = when {
            base == null -> {
                visitBase = status.day to status.used
                0
            }
            base.first == status.day -> (status.used - base.second).coerceAtLeast(0)
            else -> {
                visitBase = status.day to 0
                status.used
            }
        }
    }

    /** Solo los bloques leídos en la visita, ya redactados. Único sitio de `ui/` que toca el JSON de Kia. */
    private fun rebuildRaw() {
        val entries = mutableListOf<RawEntry>()
        (_status.value as? Load.Loaded<StatusView>)?.let { entries += RawEntry(TITLE_STATUS, it.fetchedAtMillis, RawJsonRedactor.toRedactedText(it.value.status.raw)) }
        (_location.value as? Load.Loaded<ParkLocation>)?.let { entries += RawEntry(TITLE_LOCATION, it.fetchedAtMillis, RawJsonRedactor.toRedactedText(it.value.raw)) }
        (_monthTrips.value as? Load.Loaded<MonthTrips>)?.let { entries += RawEntry("$TITLE_MONTH ${it.value.month}", it.fetchedAtMillis, RawJsonRedactor.toRedactedText(it.value.raw)) }
        (_dayTrips.value as? Load.Loaded<DayTrips>)?.let { entries += RawEntry("$TITLE_DAY ${it.value.day}", it.fetchedAtMillis, RawJsonRedactor.toRedactedText(it.value.raw)) }
        (_history.value as? Load.Loaded<DrivingHistory>)?.let { entries += RawEntry(historyTitle(it.value.period), it.fetchedAtMillis, RawJsonRedactor.toRedactedText(it.value.raw)) }
        _rawEntries.value = entries
    }

    private fun currentMonth(): YearMonth = YearMonth.from(Instant.ofEpochMilli(clock()).atZone(calendarZone))

    private companion object {
        const val LIMIT_NOT_SAVED = "No se ha podido guardar el tope"
        const val TURN_ON_FAILED = "No se ha podido activar el historial."
        const val ANSWER_NOT_SAVED = "No se ha podido guardar tu respuesta. El historial sigue apagado y no se guarda nada."
        const val TURN_OFF_FAILED = "No se ha podido apagar: el historial sigue activado."
        const val TURN_OFF_AND_ERASE_FAILED = "$TURN_OFF_FAILED Lo guardado sigue en el móvil."
        const val ERASE_FAILED = "No se ha podido borrar el historial."
        const val TITLE_STATUS = "Estado"
        const val TITLE_LOCATION = "Ubicación"
        const val TITLE_MONTH = "Viajes del mes"
        const val TITLE_DAY = "Viajes del día"

        fun historyTitle(period: DrivingPeriod): String = when (period) {
            DrivingPeriod.LAST_30_DAYS -> "Estadísticas (últimos 30 días)"
            DrivingPeriod.ALL_TIME -> "Estadísticas (desde siempre)"
        }

        /** «Actualizar» y «Reintentar»: no con una carga en marcha, ni tras un error que no ofrece reintentar. */
        fun canRefresh(state: Load<*>): Boolean = when (state) {
            Load.Loading -> false
            is Load.Failed -> state.action == DataAction.RETRY
            else -> true
        }

        /** null = Cancelled (se vuelve al estado anterior). */
        fun <T> failureOf(error: ReadError): Load<T>? {
            if (error == ReadError.Cancelled) return null
            val api = (error as? ReadError.Api)?.error as? ApiError.Server
            if (api != null && (api.kind == ServerErrorKind.NO_DATA || api.kind == ServerErrorKind.UNSUPPORTED)) {
                return Load.NoData
            }
            return Load.Failed(error.userMessage, actionFor(error))
        }

        /** La tabla de VehiclesViewModel (#8), más ForceDenied, Unsupported e InvalidVehicle → NONE. */
        fun actionFor(error: ReadError): DataAction = when (error) {
            is ReadError.Auth -> when (error.error) {
                AuthError.NeedsPassword, AuthError.NotSignedIn -> DataAction.LOGIN
                AuthError.SigningProfileMissing,
                is AuthError.SigningProfileInvalid,
                is AuthError.SigningProfileOutdated,
                -> DataAction.IMPORT_PROFILE
                AuthError.StorageUnavailable -> DataAction.LOGOUT
                else -> DataAction.RETRY
            }
            ReadError.StorageUnavailable -> DataAction.LOGOUT
            is ReadError.BudgetExhausted, is ReadError.RateLimited, is ReadError.AccountBlocked -> DataAction.NONE
            ReadError.Network, is ReadError.ServerUnavailable, is ReadError.Api -> DataAction.RETRY
            is ReadError.ForceDenied, ReadError.Unsupported, ReadError.InvalidVehicle -> DataAction.NONE
            else -> DataAction.NONE
        }
    }
}
