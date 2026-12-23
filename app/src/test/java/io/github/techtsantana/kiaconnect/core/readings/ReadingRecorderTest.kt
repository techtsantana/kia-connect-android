package io.github.techtsantana.kiaconnect.core.readings

import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import io.github.techtsantana.kiaconnect.core.api.ApiError
import io.github.techtsantana.kiaconnect.core.api.ApiResult
import io.github.techtsantana.kiaconnect.core.api.ServerErrorKind
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.api.VehicleStatus
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.CountingStore
import io.github.techtsantana.kiaconnect.core.auth.FakeAuthApi
import io.github.techtsantana.kiaconnect.core.auth.LoginThrottle
import io.github.techtsantana.kiaconnect.core.auth.SessionManager
import io.github.techtsantana.kiaconnect.core.auth.SessionState
import io.github.techtsantana.kiaconnect.core.auth.TestProfiles
import io.github.techtsantana.kiaconnect.core.budget.ForceRefreshGuard
import io.github.techtsantana.kiaconnect.core.budget.InMemoryLimitsStore
import io.github.techtsantana.kiaconnect.core.budget.RequestBudget
import io.github.techtsantana.kiaconnect.core.read.CallOutcome
import io.github.techtsantana.kiaconnect.core.read.FakeReadApi
import io.github.techtsantana.kiaconnect.core.read.FakeReadApi.Companion.CACHED_STATUS
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.core.read.VehicleReader
import io.github.techtsantana.kiaconnect.core.secure.AccountSecrets
import io.github.techtsantana.kiaconnect.core.secure.AesGcmCipher
import io.github.techtsantana.kiaconnect.core.secure.SecureEntry
import io.github.techtsantana.kiaconnect.core.secure.SoftwareKeyProvider
import io.github.techtsantana.kiaconnect.data.secure.DataStoreSecureStore
import io.github.techtsantana.kiaconnect.data.secure.InMemoryPreferencesDataStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * CA4, CA6-CA9, CA12, CA13, CA15 y CA16 de #38: qué guarda [ReadingRecorder], con la sesión, el lector y el almacén de
 * verdad y la API simulada. Todos los valores son inventados.
 */
class ReadingRecorderTest {

    /** Todo montado y con la sesión iniciada. La hora es una hora después de [AT]. */
    private class Rig {
        var now = AT.plusSeconds(3_600).toEpochMilli()
        val limits = InMemoryLimitsStore()
        val budget = RequestBudget(limits, { now })
        val keys = SoftwareKeyProvider()
        val dataStore = InMemoryPreferencesDataStore()
        val store = CountingStore(DataStoreSecureStore(dataStore, AesGcmCipher(keys)))
        val account = AccountSecrets(store)
        val session = SessionManager(account, FakeAuthApi(), { now }, LoginThrottle(limits, { now }))
        val api = FakeReadApi(budget)
        val reader = VehicleReader(session, api, budget, ForceRefreshGuard(limits, { now }), { now }, wakeDelayMillis = 0)
        val recorder = ReadingRecorder(reader, session, { now }, { ZoneOffset.UTC })
        val car: Vehicle = FakeReadApi.vehicleList()[0]
        val otherCar: Vehicle = FakeReadApi.vehicleList()[1]

        suspend fun login(user: String = USER) {
            assertTrue(account.saveSigningProfile(TestProfiles.json()))
            assertTrue(session.login(user, "contraseña-de-prueba", rememberPassword = false) is AuthResult.Success)
        }

        /** Una lectura que devuelve [fuel] con fecha [at]. */
        suspend fun read(fuel: Int, at: Instant = AT, vehicle: Vehicle = car): ReadResult<VehicleStatus> {
            api.enqueue(CACHED_STATUS, FakeReadApi.ok(status(fuel, at)))
            return recorder.cachedStatus(vehicle)
        }

        /** Lo que hay en disco: «sin entrada», «ilegible» o el modo y los porcentajes guardados. */
        suspend fun disk(): String {
            if (SecureEntry.READING_HISTORY !in account.storedEntries()!!) return ABSENT
            val history = account.readingHistory()?.let(ReadingHistoryCodec::decode)?.history ?: return UNREADABLE
            return "${history.mode} ${history.readings.map { it.fuelPercent }}"
        }

        suspend fun view(vehicle: Vehicle = car): HistoryView.Available = recorder.history(vehicle) as HistoryView.Available
    }

    private fun test(block: suspend CoroutineScope.(Rig) -> Unit) = runBlocking<Unit> { block(Rig().apply { login() }) }

    /** CA8. */
    @Test
    fun onlyWithConsentAndSuccess() = test { rig ->
        assertTrue(rig.read(10) is ReadResult.Success)
        assertEquals(ABSENT, rig.disk())
        assertEquals(SavingMode.UNDECIDED, rig.view().mode)

        assertTrue(rig.recorder.turnOn(rig.car))
        assertEquals("ON []", rig.disk())
        rig.read(20)
        assertEquals("ON [20]", rig.disk())
        assertEquals(AT, rig.view().lastAt)

        val error = ApiError.server(ServerErrorKind.NO_DATA, "F", "5921", 200)
        rig.api.enqueue(CACHED_STATUS, CallOutcome.Answered<Nothing>(200, ApiResult.Failure(error)))
        assertTrue(rig.recorder.cachedStatus(rig.car) is ReadResult.Failure)
        assertEquals("ON [20]", rig.disk())

        // Una forzada también se guarda.
        rig.api.enqueue(CACHED_STATUS, FakeReadApi.ok(status(30, AT.plusSeconds(60))))
        assertTrue(rig.recorder.forceRefresh(rig.car) is ReadResult.Success)
        assertEquals("ON [30]", rig.disk())

        assertTrue(rig.recorder.turnOff(rig.car, erase = false))
        rig.read(40, AT.plusSeconds(120))
        assertEquals("OFF [30]", rig.disk())
    }

    /** CA3: una lectura repetida no escribe en disco. */
    @Test
    fun repeatedReadingDoesNotWrite() = test { rig ->
        rig.recorder.turnOn(rig.car)
        rig.read(10)
        val puts = rig.store.log.count { it == "put" }
        rig.read(10)
        assertEquals(puts, rig.store.log.count { it == "put" })
    }

    /** CA8: pedida antes de aceptar y terminada después. */
    @Test
    fun readStartedBeforeConsentIsNotSaved() = test { rig ->
        val (read, hold) = startRead(rig)
        assertTrue(rig.recorder.turnOn(rig.car))
        hold.complete(Unit)

        assertTrue(withTimeout(TIMEOUT) { read.await() } is ReadResult.Success)
        assertEquals("ON []", rig.disk())
    }

    /** CA9. */
    @Test
    fun inFlightReadNeverWritesAfterErase() = runBlocking<Unit> {
        val actions = listOf(
            case("ON []") { it.recorder.clear(it.car) },
            case("OFF [10]") { it.recorder.turnOff(it.car, erase = false) },
            case("OFF []") { it.recorder.turnOff(it.car, erase = true) },
            case(ABSENT) { it.session.forgetSelectedVehicle() },
            case(ABSENT) { it.session.logout() },
        )
        for ((expected, action) in actions) {
            val rig = Rig().apply { login() }
            rig.recorder.turnOn(rig.car)
            rig.read(10)
            val (read, hold) = startRead(rig)
            assertTrue(action(rig))
            assertEquals(expected, rig.disk())
            hold.complete(Unit)
            withTimeout(TIMEOUT) { read.await() }
            assertEquals(expected, rig.disk())
        }
    }

    /** CA6. */
    @Test
    fun keyFailureNeverOverwrites() = test { rig ->
        rig.recorder.turnOn(rig.car)
        rig.read(10)

        rig.store.failGet = { it == SecureEntry.READING_HISTORY }
        assertTrue(rig.read(20, AT.plusSeconds(60)) is ReadResult.Success)
        assertSame(HistoryView.Unreadable, rig.recorder.history(rig.car))
        assertFalse(rig.recorder.turnOn(rig.car))
        rig.store.failGet = { false }
        assertEquals("ON [10]", rig.disk())

        // La clave entera deja de estar disponible con la petición ya en marcha.
        rig.api.beforeSend = { rig.keys.failing = true }
        assertTrue(rig.read(30, AT.plusSeconds(120)) is ReadResult.Success)
        assertSame(HistoryView.Unreadable, rig.recorder.history(rig.car))
        rig.keys.failing = false
        assertEquals("ON [10]", rig.disk())
    }

    /** CA7. */
    @Test
    fun badHistoryDoesNotBreakReads() = test { rig ->
        rig.recorder.turnOn(rig.car)
        rig.read(10)

        // Se descifra y no se entiende: no se sobrescribe, y se puede borrar.
        assertTrue(rig.account.saveReadingHistory("{}"))
        assertTrue(rig.read(20, AT.plusSeconds(60)) is ReadResult.Success)
        assertEquals(SessionState.SignedIn, rig.session.state())
        assertSame(HistoryView.Unreadable, rig.recorder.history(rig.car))
        assertEquals(UNREADABLE, rig.disk())
        assertTrue(rig.recorder.clear(rig.car))
        assertEquals(ABSENT, rig.disk())

        // Entrada dañada: el almacén la quita y se vuelve a preguntar.
        rig.recorder.turnOn(rig.car)
        rig.dataStore.edit {
            it[byteArrayPreferencesKey(SecureEntry.READING_HISTORY.storageKey)] =
                byteArrayOf(AesGcmCipher.FORMAT_VERSION) + ByteArray(40)
        }
        assertTrue(rig.read(20, AT.plusSeconds(60)) is ReadResult.Success)
        assertEquals(SessionState.SignedIn, rig.session.state())
        assertEquals(SavingMode.UNDECIDED, rig.view().mode)
    }

    /** CA4: abrir la app borra lo caducado, también apagado; si no se puede guardar, sigue oculto. */
    @Test
    fun openingTrimsDisk() = runBlocking<Unit> {
        for (off in listOf(false, true)) {
            val rig = Rig().apply { login() }
            rig.recorder.turnOn(rig.car)
            rig.read(10)
            if (off) rig.recorder.turnOff(rig.car, erase = false)
            val mode = if (off) "OFF" else "ON"

            rig.now += DAY * 365
            assertEquals(1, rig.view().readings.size)
            rig.now += DAY
            repeat(2) {
                val view = rig.view()
                assertTrue(view.readings.isEmpty())
                assertNull(view.lastAt)
                assertEquals(1, view.expiring)
                assertEquals("$mode [10]", rig.disk())
            }

            rig.now += DAY
            rig.store.failPut = { true }
            assertEquals(1, rig.view().expiring)
            assertEquals("$mode [10]", rig.disk())
            rig.store.failPut = { false }
            assertEquals(0, rig.view().expiring)
            assertEquals("$mode []", rig.disk())
        }
    }

    /** CA12. */
    @Test
    fun unknownOwnerIsNotShownNorErased() = test { rig ->
        rig.recorder.turnOn(rig.car)
        rig.read(10)

        assertTrue(rig.store.remove(SecureEntry.USERNAME))
        assertSame(HistoryView.Unreadable, rig.recorder.history(rig.car))
        rig.login()
        assertEquals("ON [10]", rig.disk())
        assertEquals(1, rig.view().readings.size)

        assertTrue(rig.store.remove(SecureEntry.USERNAME))
        rig.login("otro-usuario-de-prueba")
        assertEquals("ON [10]", rig.disk())
        val view = rig.view()
        assertEquals(SavingMode.UNDECIDED, view.mode)
        assertTrue(view.readings.isEmpty())
        assertEquals(ABSENT, rig.disk())
    }

    /** CA13. */
    @Test
    fun foreignHistoryIsDropped() = runBlocking<Unit> {
        val actions = listOf(
            case(ABSENT) { it.view(it.otherCar).mode == SavingMode.UNDECIDED },
            case("ON []") { it.recorder.turnOn(it.otherCar) },
            case("OFF []") { it.recorder.turnOff(it.otherCar, erase = false) },
            case("OFF []") { it.recorder.turnOff(it.otherCar, erase = true) },
            case(ABSENT) { it.recorder.clear(it.otherCar) },
            // Una lectura del otro coche ni se mezcla ni borra: eso lo hace la consulta.
            case("ON [10]") { it.read(20, AT.plusSeconds(60), it.otherCar) is ReadResult.Success },
        )
        for ((expected, action) in actions) {
            val rig = Rig().apply { login() }
            rig.recorder.turnOn(rig.car)
            rig.read(10)
            assertTrue(expected, action(rig))
            assertEquals(expected, rig.disk())
        }
    }

    /** Lo ajeno que no se puede borrar no se presenta como «nada guardado», ni se enseña; se puede reintentar. */
    @Test
    fun foreignHistoryNotErasedIsSaid() = test { rig ->
        rig.recorder.turnOn(rig.car)
        rig.read(10)

        rig.store.failRemove = { it == SecureEntry.READING_HISTORY }
        assertSame(HistoryView.NotErased, rig.recorder.history(rig.otherCar))
        assertFalse(rig.recorder.clear(rig.otherCar))
        assertSame(HistoryView.NotErased, rig.recorder.history(rig.otherCar))
        assertEquals("ON [10]", rig.disk())

        rig.store.failRemove = { false }
        assertTrue(rig.recorder.clear(rig.otherCar))
        assertEquals(ABSENT, rig.disk())
        assertEquals(SavingMode.UNDECIDED, rig.view(rig.otherCar).mode)
    }

    /** N4: una consulta del coche anterior que acaba tarde no borra el historial del coche nuevo. */
    @Test
    fun lateQueryOfOldVehicleKeepsNewHistory() = test { rig ->
        rig.recorder.turnOn(rig.car)
        val entered = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val first = AtomicBoolean(true)
        rig.store.failGet = { entry ->
            if (entry == SecureEntry.READING_HISTORY && first.compareAndSet(true, false)) {
                entered.countDown()
                resume.await(TIMEOUT, TimeUnit.MILLISECONDS)
            }
            false
        }
        val late = async(Dispatchers.Default) { rig.recorder.history(rig.car) }
        assertTrue(entered.await(TIMEOUT, TimeUnit.MILLISECONDS))

        assertTrue(rig.session.forgetSelectedVehicle())
        assertTrue(rig.recorder.turnOn(rig.otherCar))
        rig.read(20, vehicle = rig.otherCar)
        resume.countDown()

        val view = withTimeout(TIMEOUT) { late.await() } as HistoryView.Available
        assertTrue(view.readings.isEmpty())
        assertEquals("ON [20]", rig.disk())
        assertEquals(1, rig.view(rig.otherCar).readings.size)
    }

    /** CA15. */
    @Test
    fun concurrentReadsKeepNewest() = runBlocking<Unit> {
        val older = status(20, AT.plusSeconds(60))
        val newer = status(30, AT.plusSeconds(120))
        for ((forced, normal) in listOf(newer to older, older to newer)) {
            val rig = Rig().apply { login() }
            rig.recorder.turnOn(rig.car)
            rig.read(10)
            // La normal empieza antes y acaba después de la forzada.
            val (read, hold) = startRead(rig, enqueue = false)
            rig.api.enqueue(CACHED_STATUS, FakeReadApi.ok(forced), FakeReadApi.ok(normal))
            assertTrue(rig.recorder.forceRefresh(rig.car) is ReadResult.Success)
            hold.complete(Unit)
            withTimeout(TIMEOUT) { read.await() }
            assertEquals("ON [30]", rig.disk())
        }
    }

    /** CA16: la tabla de activar, apagar y borrar. */
    @Test
    fun switchAndEraseTable() = runBlocking<Unit> {
        val turnOn: suspend (Rig) -> Boolean = { it.recorder.turnOn(it.car) }
        val turnOff: suspend (Rig) -> Boolean = { it.recorder.turnOff(it.car, erase = false) }
        val turnOffAndErase: suspend (Rig) -> Boolean = { it.recorder.turnOff(it.car, erase = true) }
        val clear: suspend (Rig) -> Boolean = { it.recorder.clear(it.car) }

        val own: suspend (Rig) -> Unit = {
            it.recorder.turnOn(it.car)
            it.read(10)
        }
        val ownOff: suspend (Rig) -> Unit = {
            own(it)
            it.recorder.turnOff(it.car, erase = false)
        }
        val absent: suspend (Rig) -> Unit = {}
        val unreadable: suspend (Rig) -> Unit = { it.account.saveReadingHistory("{}") }
        val noPut: (Rig) -> Unit = { rig -> rig.store.failPut = { true } }
        val nothing: (Rig) -> Unit = { rig ->
            rig.store.failPut = { true }
            rig.store.failRemove = { true }
        }

        suspend fun check(
            start: suspend (Rig) -> Unit,
            action: suspend (Rig) -> Boolean,
            ok: Boolean,
            disk: String,
            fault: (Rig) -> Unit = {},
        ) {
            val rig = Rig().apply { login() }
            start(rig)
            fault(rig)
            assertEquals(disk, ok, action(rig))
            assertEquals(disk, rig.disk())
        }

        check(ownOff, turnOn, true, "ON [10]")
        check(absent, turnOn, true, "ON []")
        check(unreadable, turnOn, false, UNREADABLE)
        check(ownOff, turnOn, false, "OFF [10]", noPut)
        check(absent, turnOn, false, ABSENT, noPut)

        check(own, turnOff, true, "OFF [10]")
        check(absent, turnOff, true, "OFF []")
        check(unreadable, turnOff, false, UNREADABLE)
        check(own, turnOff, false, "ON [10]", noPut)

        check(own, turnOffAndErase, true, "OFF []")
        check(absent, turnOffAndErase, true, "OFF []")
        check(unreadable, turnOffAndErase, true, ABSENT)
        check(own, turnOffAndErase, true, ABSENT, noPut)
        check(own, turnOffAndErase, false, "ON [10]", nothing)

        check(own, clear, true, "ON []")
        check(ownOff, clear, true, "OFF []")
        check(absent, clear, true, ABSENT)
        check(unreadable, clear, true, ABSENT)
        check(own, clear, true, ABSENT, noPut)
        check(own, clear, false, "ON [10]", nothing)
    }

    /** Lo que tiene que quedar en disco tras [action], que devuelve true si sale bien. */
    private fun case(disk: String, action: suspend (Rig) -> Boolean): Pair<String, suspend (Rig) -> Boolean> = disk to action

    /** Una lectura normal (20 %, un minuto después) detenida cuando la petición ya está en marcha. */
    private suspend fun CoroutineScope.startRead(
        rig: Rig,
        enqueue: Boolean = true,
    ): Pair<Deferred<ReadResult<VehicleStatus>>, CompletableDeferred<Unit>> {
        val started = CompletableDeferred<Unit>()
        val hold = CompletableDeferred<Unit>()
        val first = AtomicBoolean(true)
        rig.api.beforeSend = {
            // Solo espera esta: las siguientes pasan.
            if (first.compareAndSet(true, false)) {
                started.complete(Unit)
                hold.await()
            }
        }
        if (enqueue) rig.api.enqueue(CACHED_STATUS, FakeReadApi.ok(status(20, AT.plusSeconds(60))))
        val read = async(Dispatchers.Default) { rig.recorder.cachedStatus(rig.car) }
        withTimeout(TIMEOUT) { started.await() }
        return read to hold
    }

    private companion object {
        val AT: Instant = Instant.parse("2020-01-01T12:00:00Z")
        val DAY: Long = Duration.ofDays(1).toMillis()
        const val TIMEOUT = 5_000L
        const val USER = "usuario-de-prueba"
        const val ABSENT = "sin entrada"
        const val UNREADABLE = "ilegible"

        fun status(fuel: Int, at: Instant): VehicleStatus {
            val base = FakeReadApi.hevStatus()
            return base.copy(updatedAt = at, fuel = base.fuel.copy(levelPercent = fuel))
        }
    }
}
