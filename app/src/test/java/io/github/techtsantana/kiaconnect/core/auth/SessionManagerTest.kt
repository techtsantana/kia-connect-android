package io.github.techtsantana.kiaconnect.core.auth

import io.github.techtsantana.kiaconnect.core.budget.InMemoryLimitsStore
import io.github.techtsantana.kiaconnect.core.secure.AccountSecrets
import io.github.techtsantana.kiaconnect.core.secure.AesGcmCipher
import io.github.techtsantana.kiaconnect.core.secure.SecureEntry
import io.github.techtsantana.kiaconnect.core.secure.SecureStore
import io.github.techtsantana.kiaconnect.core.secure.SoftwareKeyProvider
import io.github.techtsantana.kiaconnect.data.secure.DataStoreSecureStore
import io.github.techtsantana.kiaconnect.data.secure.InMemoryPreferencesDataStore
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.UUID

/** CA17-CA20 de #6 y CA14-CA16c de #7: SessionManager con FakeAuthApi y el almacén cifrado real en memoria. */
class SessionManagerTest {

    private var now = 1_700_000_000_000L
    private val keys = SoftwareKeyProvider()
    private val dataStore = InMemoryPreferencesDataStore()
    private val store = CountingStore(DataStoreSecureStore(dataStore, AesGcmCipher(keys)))
    private val account = AccountSecrets(store)
    private val api = FakeAuthApi()
    private val limits = InMemoryLimitsStore()
    private val session = SessionManager(account, api, { now }, LoginThrottle(limits, { now }))

    // --- CA17 ---------------------------------------------------------------------------------------------

    @Test
    fun loginPersistsSession() = runBlocking<Unit> {
        withProfile()

        val result = session.login(USER, PASSWORD, rememberPassword = true)

        assertTrue(result.toString(), result is AuthResult.Success)
        val entries = account.storedEntries()!!
        assertTrue(SecureEntry.SESSION_TOKENS in entries)
        assertEquals(FakeAuthApi.SERVER_DEVICE_ID, account.deviceId())
        assertEquals(USER, account.username())
        assertEquals(PASSWORD, account.rememberedPassword())
        val tokens = TokenSetCodec.decode(account.sessionTokens()!!)!!
        assertEquals("token-ccs-1", tokens.ccsAccessToken)
        assertEquals("token-cci-access-login", tokens.cci.accessToken)
        assertEquals(TokenSet.validUntil(now, 3600), tokens.ccsValidUntilEpochMillis)
        assertEquals(listOf("registerDevice", "signIn", "exchangeCode", "exchangeCcs"), api.calls)
        assertEquals(FakeAuthApi.SERVER_DEVICE_ID, api.lastDeviceId)
    }

    @Test
    fun loginWithoutRememberStoresNoPassword() = runBlocking<Unit> {
        withProfile()

        assertTrue(session.login(USER, PASSWORD, rememberPassword = false) is AuthResult.Success)

        assertFalse(SecureEntry.PASSWORD in account.storedEntries()!!)
        assertEquals(USER, account.username())
    }

    @Test
    fun registerFailureFallsBackToRandomDeviceId() = runBlocking<Unit> {
        withProfile()
        api.registerResult = AuthResult.Failure(AuthError.Unexpected(AuthStep.REGISTER_DEVICE, 400, null))

        assertTrue(session.login(USER, PASSWORD, rememberPassword = false) is AuthResult.Success)

        val deviceId = account.deviceId()!!
        assertNotEquals(FakeAuthApi.SERVER_DEVICE_ID, deviceId)
        assertEquals(4, UUID.fromString(deviceId).version())
        assertEquals(deviceId, api.lastDeviceId)
    }

    @Test
    fun registerNetworkErrorStopsTheLogin() = runBlocking<Unit> {
        withProfile()
        api.registerResult = AuthResult.Failure(AuthError.Network)

        assertEquals(AuthResult.Failure(AuthError.Network), session.login(USER, PASSWORD, rememberPassword = false))
        assertEquals(listOf("registerDevice"), api.calls)
    }

    @Test
    fun missingProfileMakesNoCalls() = runBlocking<Unit> {
        assertEquals(
            AuthResult.Failure(AuthError.SigningProfileMissing),
            session.login(USER, PASSWORD, rememberPassword = false),
        )
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun invalidProfileMakesNoCalls() = runBlocking<Unit> {
        assertTrue(account.saveSigningProfile("{}"))

        assertEquals(
            AuthResult.Failure(AuthError.SigningProfileInvalid(ProfileInvalidReason.MISSING_FIELD, ProfileField.FORMAT)),
            session.login(USER, PASSWORD, rememberPassword = false),
        )
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun truncatesWhenAsked() = runBlocking<Unit> {
        withProfile()
        val long = "a".repeat(20) + "bcdef"

        assertTrue(session.login(USER, long, rememberPassword = true, truncatePasswordTo20 = true) is AuthResult.Success)

        assertEquals("a".repeat(20), api.lastSignInPassword)
        assertEquals("a".repeat(20), account.rememberedPassword())
    }

    // --- CA18 ---------------------------------------------------------------------------------------------

    @Test
    fun validTokenNoCalls() = runBlocking<Unit> {
        loggedIn()

        val grant = successOf(session.accessGrant())

        assertEquals("token-ccs-1", grant.ccsAccessToken)
        assertEquals(FakeAuthApi.SERVER_DEVICE_ID, grant.deviceId)
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun expiredRefreshes() = runBlocking<Unit> {
        loggedIn()
        expire()

        val grant = successOf(session.accessGrant())

        assertEquals("token-ccs-2", grant.ccsAccessToken)
        assertEquals(listOf("refreshCci", "exchangeCcs"), api.calls)
        val stored = TokenSetCodec.decode(account.sessionTokens()!!)!!
        assertEquals("token-ccs-2", stored.ccsAccessToken)
        assertEquals("token-cci-access-refresh", stored.cci.accessToken)
        assertEquals(TokenSet.validUntil(now, 3600), stored.ccsValidUntilEpochMillis)
    }

    @Test
    fun refreshFailureRelogsWithRememberedPassword() = runBlocking<Unit> {
        loggedIn(remember = true)
        expire()
        api.refreshResult = AuthResult.Failure(AuthError.Unexpected(AuthStep.REFRESH, 400, 9034))

        val grant = successOf(session.accessGrant())

        assertEquals("token-ccs-2", grant.ccsAccessToken)
        assertEquals(listOf("refreshCci", "registerDevice", "signIn", "exchangeCode", "exchangeCcs"), api.calls)
        assertEquals(PASSWORD, api.lastSignInPassword)
    }

    @Test
    fun refreshFailureWithoutPasswordNeedsPassword() = runBlocking<Unit> {
        loggedIn(remember = false)
        expire()
        api.refreshResult = AuthResult.Failure(AuthError.Unexpected(AuthStep.REFRESH, 400, 9034))

        assertEquals(AuthResult.Failure(AuthError.NeedsPassword), session.accessGrant())
        assertEquals(listOf("refreshCci"), api.calls)
    }

    @Test
    fun noReloginOnProfileOutdatedServerOrNetwork() = runBlocking<Unit> {
        loggedIn(remember = true)
        expire()
        val errors = listOf(
            AuthError.SigningProfileOutdated(9036),
            AuthError.ServerUnavailable(AuthStep.REFRESH, 502),
            AuthError.Network,
        )
        for (error in errors) {
            api.refreshResult = AuthResult.Failure(error)

            assertEquals(AuthResult.Failure(error), session.accessGrant())
        }
        // Y si el fallo es del canje CCS tras un refresh correcto, tampoco.
        api.refreshResult = AuthResult.Success(FakeAuthApi.cciTokens("refresh"))
        api.ccsFailure = AuthError.ServerUnavailable(AuthStep.CCS_EXCHANGE, 503)
        assertEquals(AuthResult.Failure(AuthError.ServerUnavailable(AuthStep.CCS_EXCHANGE, 503)), session.accessGrant())

        assertEquals(0, api.count("signIn"))
        assertEquals(4, api.count("refreshCci"))
    }

    @Test
    fun onAccessRejectedRefreshesOnce() = runBlocking<Unit> {
        loggedIn()
        val grant = successOf(session.accessGrant())

        val renewed = successOf(session.onAccessRejected(grant))

        assertEquals("token-ccs-2", renewed.ccsAccessToken)
        assertEquals(listOf("refreshCci", "exchangeCcs"), api.calls)
    }

    @Test
    fun onAccessRejectedWithStaleGrantReturnsCurrent() = runBlocking<Unit> {
        loggedIn()
        val old = successOf(session.accessGrant())
        val current = successOf(session.onAccessRejected(old))
        api.calls.clear()

        val again = successOf(session.onAccessRejected(old))

        assertEquals(current.ccsAccessToken, again.ccsAccessToken)
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun reloginInvalidCredentialsForgetsPassword() = runBlocking<Unit> {
        loggedIn(remember = true)
        expire()
        api.refreshResult = AuthResult.Failure(AuthError.Unexpected(AuthStep.REFRESH, 400, 9034))
        api.signInResult = AuthResult.Failure(AuthError.InvalidCredentials(false))

        assertEquals(AuthResult.Failure(AuthError.NeedsPassword), session.accessGrant())

        assertFalse(SecureEntry.PASSWORD in account.storedEntries()!!)
        assertEquals(1, api.count("signIn"))
    }

    @Test
    fun reloginBlockedKeepsPasswordAndStops() = runBlocking<Unit> {
        loggedIn(remember = true)
        expire()
        api.refreshResult = AuthResult.Failure(AuthError.Unexpected(AuthStep.REFRESH, 400, 9034))
        api.signInResult = AuthResult.Failure(AuthError.Blocked)

        assertEquals(AuthResult.Failure(AuthError.Blocked), session.accessGrant())

        assertEquals(PASSWORD, account.rememberedPassword())
        assertEquals(1, api.count("signIn"))
    }

    // --- CA19 ---------------------------------------------------------------------------------------------

    @Test
    fun concurrentGrantsSingleFlight() = runBlocking<Unit> {
        loggedIn()
        expire()
        val gate = CompletableDeferred<Unit>()
        api.refreshGate = gate

        val first = async(Dispatchers.Default) { session.accessGrant() }
        withTimeout(TIMEOUT) { api.refreshStarted.await() }
        val second = async(Dispatchers.Default) { session.accessGrant() }
        delay(50)
        gate.complete(Unit)

        val a = successOf(withTimeout(TIMEOUT) { first.await() })
        val b = successOf(withTimeout(TIMEOUT) { second.await() })
        assertEquals(1, api.count("refreshCci"))
        assertEquals(a.ccsAccessToken, b.ccsAccessToken)
        assertEquals(a.deviceId, b.deviceId)
    }

    @Test
    fun logoutDuringRefreshLeavesNothing() = runBlocking<Unit> {
        loggedIn()
        expire()
        val gate = CompletableDeferred<Unit>()
        api.refreshGate = gate

        val grant = async(Dispatchers.Default) { session.accessGrant() }
        withTimeout(TIMEOUT) { api.refreshStarted.await() }

        assertTrue(withTimeout(TIMEOUT) { session.logout() })
        val result = withTimeout(TIMEOUT) { grant.await() }
        gate.complete(Unit)
        delay(50)

        assertTrue(
            result.toString(),
            result == AuthResult.Failure(AuthError.Cancelled) || result == AuthResult.Failure(AuthError.Network),
        )
        assertEquals(emptySet<SecureEntry>(), account.storedEntries())
        assertEquals(0, api.count("exchangeCcs"))
    }

    @Test
    fun operationStartedDuringLogoutIsCancelled() = runBlocking<Unit> {
        loggedIn()
        expire()
        val gate = CompletableDeferred<Unit>()
        api.refreshGate = gate
        api.refreshNonCancellable = true

        val first = async(Dispatchers.Default) { session.accessGrant() }
        withTimeout(TIMEOUT) { api.refreshStarted.await() }
        val storeCallsBefore = store.log.size
        val apiCallsBefore = api.calls.size

        val logout = async(Dispatchers.Default) { session.logout() }
        // logout ya ha cancelado la operación en marcha y espera su join (la espera no se puede cancelar).
        withTimeout(TIMEOUT) { while (api.refreshJob?.isCancelled != true) delay(5) }
        val second = async(Dispatchers.Default) { session.accessGrant() }
        delay(50)
        gate.complete(Unit)

        assertEquals(AuthResult.Failure(AuthError.Cancelled), withTimeout(TIMEOUT) { second.await() })
        assertEquals(AuthResult.Failure(AuthError.Cancelled), withTimeout(TIMEOUT) { first.await() })
        assertTrue(withTimeout(TIMEOUT) { logout.await() })
        assertEquals(apiCallsBefore, api.calls.size)
        assertEquals(listOf("clear"), store.log.drop(storeCallsBefore))
        assertEquals(emptySet<SecureEntry>(), account.storedEntries())
    }

    @Test
    fun importSigningProfileValidates() = runBlocking<Unit> {
        assertEquals(
            AuthResult.Failure(AuthError.SigningProfileInvalid(ProfileInvalidReason.MISSING_FIELD, ProfileField.FORMAT)),
            session.importSigningProfile("{}"),
        )
        assertFalse(SecureEntry.SIGNING_PROFILE in account.storedEntries()!!)

        val json = TestProfiles.json()
        assertTrue(session.importSigningProfile(json) is AuthResult.Success)

        assertEquals(json, account.signingProfile())
    }

    @Test
    fun forgetPasswordGoesThroughSession() = runBlocking<Unit> {
        loggedIn(remember = true)

        assertTrue(session.forgetPassword())

        val entries = account.storedEntries()!!
        assertFalse(SecureEntry.PASSWORD in entries)
        assertTrue(SecureEntry.USERNAME in entries)
        assertTrue(SecureEntry.SESSION_TOKENS in entries)
        assertTrue(SecureEntry.SIGNING_PROFILE in entries)
    }

    // --- CA20 ---------------------------------------------------------------------------------------------

    @Test
    fun stateTransitions() = runBlocking<Unit> {
        assertEquals(SessionState.SignedOut, session.state())

        loggedIn()
        assertEquals(SessionState.SignedIn, session.state())

        assertTrue(session.logout())
        assertEquals(SessionState.SignedOut, session.state())
    }

    @Test
    fun unreadableOffersLogout() = runBlocking<Unit> {
        loggedIn()
        keys.failing = true

        assertEquals(SessionState.Unreadable, session.state())
        assertEquals(AuthResult.Failure(AuthError.StorageUnavailable), session.accessGrant())
        assertTrue(api.calls.isEmpty())

        keys.failing = false
        assertTrue(session.logout())
        assertEquals(SessionState.SignedOut, session.state())
    }

    @Test
    fun throttleBlocksFourthLogin() = runBlocking<Unit> {
        withProfile()
        api.signInResult = AuthResult.Failure(AuthError.InvalidCredentials(false))
        repeat(3) {
            assertEquals(
                AuthResult.Failure(AuthError.InvalidCredentials(false)),
                session.login(USER, PASSWORD, rememberPassword = false),
            )
        }
        api.calls.clear()

        val blocked = session.login(USER, PASSWORD, rememberPassword = false)

        assertEquals(AuthResult.Failure(AuthError.Throttled(now + 15 * 60_000L)), blocked)
        assertTrue(api.calls.isEmpty())

        now += 15 * 60_000L
        api.signInResult = AuthResult.Success(AuthCode("codigo-de-prueba"))
        assertTrue(session.login(USER, PASSWORD, rememberPassword = false) is AuthResult.Success)
        assertEquals(1, api.count("signIn"))
    }

    // --- #7: el perfil en el grant (CA14) -----------------------------------------------------------------

    @Test
    fun grantCarriesProfile() = runBlocking<Unit> {
        loggedIn()

        val grant = successOf(session.accessGrant())

        assertEquals(TestProfiles.synthetic.ccspServiceId, grant.profile.ccspServiceId)
        assertEquals(TestProfiles.synthetic.ccapiUserAgent, grant.profile.ccapiUserAgent)
        assertEquals("AccessGrant(<redactado>)", grant.toString())

        assertTrue(store.remove(SecureEntry.SIGNING_PROFILE))
        assertEquals(AuthResult.Failure(AuthError.SigningProfileMissing), session.accessGrant())
        expire()
        assertEquals(AuthResult.Failure(AuthError.SigningProfileMissing), session.accessGrant())
        assertTrue(api.calls.isEmpty())
    }

    // --- #7: 4002 → onDeviceRejected (CA15) ---------------------------------------------------------------

    @Test
    fun deviceRejectedReRegistersOnce() = runBlocking<Unit> {
        loggedIn()
        val rejected = successOf(session.accessGrant())
        api.registerResult = AuthResult.Success(NEW_DEVICE_ID)

        val first = async(Dispatchers.Default) { session.onDeviceRejected(rejected) }
        val second = async(Dispatchers.Default) { session.onDeviceRejected(rejected) }
        val a = successOf(withTimeout(TIMEOUT) { first.await() })
        val b = successOf(withTimeout(TIMEOUT) { second.await() })

        assertEquals(listOf("registerDevice"), api.calls)
        assertEquals(NEW_DEVICE_ID, a.deviceId)
        assertEquals(NEW_DEVICE_ID, b.deviceId)
        assertEquals(rejected.ccsAccessToken, a.ccsAccessToken)
        assertEquals(NEW_DEVICE_ID, account.deviceId())
        assertEquals(NEW_DEVICE_ID, successOf(session.accessGrant()).deviceId)
    }

    @Test
    fun deviceRejectedStaleGrant() = runBlocking<Unit> {
        loggedIn()
        val old = successOf(session.accessGrant())
        assertTrue(account.saveDeviceId(NEW_DEVICE_ID))

        val current = successOf(session.onDeviceRejected(old))

        assertEquals(NEW_DEVICE_ID, current.deviceId)
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun deviceRejectedFailure() = runBlocking<Unit> {
        loggedIn()
        val rejected = successOf(session.accessGrant())
        val error = AuthError.Unexpected(AuthStep.REGISTER_DEVICE, 400, null)
        api.registerResult = AuthResult.Failure(error)

        assertEquals(AuthResult.Failure(error), session.onDeviceRejected(rejected))

        assertEquals(FakeAuthApi.SERVER_DEVICE_ID, account.deviceId())
        assertEquals(listOf("registerDevice"), api.calls)
    }

    // --- #7: límite en el registro, sin plan B (CA16c) ----------------------------------------------------

    @Test
    fun rateLimitOnRegisterNoPlanB() = runBlocking<Unit> {
        withProfile()
        for (error in listOf(AuthError.RateLimited, AuthError.Blocked)) {
            api.calls.clear()
            api.registerResult = AuthResult.Failure(error)

            assertEquals(AuthResult.Failure(error), session.login(USER, PASSWORD, rememberPassword = true))

            assertEquals(listOf("registerDevice"), api.calls)
            assertFalse(SecureEntry.DEVICE_ID in account.storedEntries()!!)
            assertFalse(SecureEntry.SESSION_TOKENS in account.storedEntries()!!)
        }
    }

    @Test
    fun deviceRejectedRateLimited() = runBlocking<Unit> {
        loggedIn()
        val rejected = successOf(session.accessGrant())
        api.registerResult = AuthResult.Failure(AuthError.RateLimited)

        assertEquals(AuthResult.Failure(AuthError.RateLimited), session.onDeviceRejected(rejected))

        assertEquals(FakeAuthApi.SERVER_DEVICE_ID, account.deviceId())
    }

    @Test
    fun noReloginOnRateLimitOrBlocked() = runBlocking<Unit> {
        loggedIn(remember = true)
        expire()
        for (error in listOf(AuthError.RateLimited, AuthError.Blocked)) {
            api.refreshResult = AuthResult.Failure(error)

            assertEquals(AuthResult.Failure(error), session.accessGrant())
        }
        assertEquals(0, api.count("signIn"))
    }

    @Test
    fun throttleIsPersisted() = runBlocking<Unit> {
        withProfile()
        api.signInResult = AuthResult.Failure(AuthError.InvalidCredentials(false))
        repeat(3) { session.login(USER, PASSWORD, rememberPassword = false) }

        assertEquals(now + 15 * 60_000L, limits.state.loginLockedUntilEpochMillis)
        val restarted = SessionManager(account, api, { now }, LoginThrottle(limits, { now }))
        api.calls.clear()
        assertEquals(
            AuthResult.Failure(AuthError.Throttled(now + 15 * 60_000L)),
            restarted.login(USER, PASSWORD, rememberPassword = false),
        )
        assertTrue(api.calls.isEmpty())
    }

    // --- #8: M5, caso límite de state(), profileStatus y vehículo elegido (CA5, CA6, CA16) --------------------

    @Test
    fun unreadableProfileIsStorageUnavailable() = runBlocking<Unit> {
        withProfile()
        keys.failing = true

        assertEquals(
            AuthResult.Failure(AuthError.StorageUnavailable),
            session.login(USER, PASSWORD, rememberPassword = false),
        )
        assertTrue(api.calls.isEmpty())
        assertTrue(SecureEntry.SIGNING_PROFILE in account.storedEntries()!!)
    }

    @Test
    fun tokensWithoutDeviceIdAreUnreadable() = runBlocking<Unit> {
        loggedIn()
        assertTrue(store.remove(SecureEntry.DEVICE_ID))

        assertEquals(SessionState.Unreadable, session.state())
        assertEquals(AuthResult.Failure(AuthError.StorageUnavailable), session.accessGrant())
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun profileStatusCases() = runBlocking<Unit> {
        assertEquals(ProfileStatus.MISSING, session.profileStatus())

        assertTrue(account.saveSigningProfile("{}"))
        assertEquals(ProfileStatus.INVALID, session.profileStatus())

        withProfile()
        assertEquals(ProfileStatus.VALID, session.profileStatus())

        keys.failing = true
        assertEquals(ProfileStatus.UNREADABLE, session.profileStatus())
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun selectedVehicleRoundTripAndLogout() = runBlocking<Unit> {
        loggedIn()
        assertEquals(null, session.selectedVehicle())

        assertTrue(session.saveSelectedVehicle(SELECTION) is AuthResult.Success)
        assertEquals(SELECTION, session.selectedVehicle())
        assertTrue(api.calls.isEmpty())

        assertTrue(session.forgetSelectedVehicle())
        assertEquals(null, session.selectedVehicle())

        assertTrue(session.saveSelectedVehicle(SELECTION) is AuthResult.Success)
        assertTrue(session.logout())
        assertEquals(null, session.selectedVehicle())
        assertEquals(emptySet<SecureEntry>(), account.storedEntries())
    }

    @Test
    fun selectionDuringLogoutIsNotKept() = runBlocking<Unit> {
        loggedIn()
        expire()
        val gate = CompletableDeferred<Unit>()
        api.refreshGate = gate
        api.refreshNonCancellable = true

        val running = async(Dispatchers.Default) { session.accessGrant() }
        withTimeout(TIMEOUT) { api.refreshStarted.await() }
        val logout = async(Dispatchers.Default) { session.logout() }
        withTimeout(TIMEOUT) { while (api.refreshJob?.isCancelled != true) delay(5) }
        val save = async(Dispatchers.Default) { session.saveSelectedVehicle(SELECTION) }
        delay(50)
        gate.complete(Unit)

        assertEquals(AuthResult.Failure(AuthError.Cancelled), withTimeout(TIMEOUT) { save.await() })
        withTimeout(TIMEOUT) { running.await() }
        assertTrue(withTimeout(TIMEOUT) { logout.await() })
        assertEquals(null, session.selectedVehicle())
        assertEquals(emptySet<SecureEntry>(), account.storedEntries())
    }

    @Test
    fun loginWithOtherUserForgetsSelectedVehicle() = runBlocking<Unit> {
        loggedIn()
        assertTrue(session.saveSelectedVehicle(SELECTION) is AuthResult.Success)

        assertTrue(session.login(OTHER_USER, PASSWORD, rememberPassword = false) is AuthResult.Success)

        assertEquals(null, session.selectedVehicle())
        assertFalse(SecureEntry.SELECTED_VEHICLE in account.storedEntries()!!)
        assertEquals(OTHER_USER, account.username())
    }

    @Test
    fun loginWithSameUserKeepsSelection() = runBlocking<Unit> {
        loggedIn()
        assertTrue(session.saveSelectedVehicle(SELECTION) is AuthResult.Success)

        assertTrue(session.login(USER, PASSWORD, rememberPassword = false) is AuthResult.Success)

        assertEquals(SELECTION, session.selectedVehicle())
    }

    @Test
    fun reloginSameUserKeepsSelection() = runBlocking<Unit> {
        loggedIn(remember = true)
        assertTrue(session.saveSelectedVehicle(SELECTION) is AuthResult.Success)
        expire()
        api.refreshResult = AuthResult.Failure(AuthError.Unexpected(AuthStep.REFRESH, 400, 9034))

        successOf(session.accessGrant())

        assertEquals(1, api.count("signIn"))
        assertEquals(SELECTION, session.selectedVehicle())
    }

    @Test
    fun failedLoginWithOtherUserKeepsSelection() = runBlocking<Unit> {
        loggedIn()
        assertTrue(session.saveSelectedVehicle(SELECTION) is AuthResult.Success)
        api.signInResult = AuthResult.Failure(AuthError.InvalidCredentials(false))

        assertEquals(
            AuthResult.Failure(AuthError.InvalidCredentials(false)),
            session.login(OTHER_USER, PASSWORD, rememberPassword = false),
        )

        assertEquals(SELECTION, session.selectedVehicle())
        assertEquals(USER, account.username())
    }

    // --- Historial de lecturas (#38) ----------------------------------------------------------------------

    /** CA10: un usuario guardado que no se puede leer no es otro usuario. Se ve antes de gastar peticiones (N3). */
    @Test
    fun unreadableUserErasesNothing() = runBlocking<Unit> {
        loggedInWithHistory()

        store.failGet = { it == SecureEntry.USERNAME }
        assertEquals(AuthResult.Failure(AuthError.StorageUnavailable), session.login(OTHER_USER, PASSWORD, rememberPassword = false))
        assertTrue(api.calls.isEmpty())

        // Y si deja de poder leerse a mitad del login, tampoco borra ni entra.
        store.failGet = { it == SecureEntry.USERNAME && api.count("exchangeCcs") > 0 }
        assertEquals(AuthResult.Failure(AuthError.StorageUnavailable), session.login(OTHER_USER, PASSWORD, rememberPassword = false))
        assertEquals(1, api.count("exchangeCcs"))

        store.failGet = { false }
        assertEquals(USER, account.username())
        assertEquals(SELECTION, session.selectedVehicle())
        assertEquals(HISTORY, session.readingHistory(VEHICLE)!!.text)
    }

    /** N3: un usuario dañado lo borra el almacén al leerlo; cuenta como ausente y el login sigue. */
    @Test
    fun damagedUserCountsAsMissing() = runBlocking<Unit> {
        loggedInWithHistory()
        dataStore.edit {
            it[byteArrayPreferencesKey(SecureEntry.USERNAME.storageKey)] = byteArrayOf(AesGcmCipher.FORMAT_VERSION) + ByteArray(40)
        }

        assertTrue(session.login(USER, PASSWORD, rememberPassword = false) is AuthResult.Success)

        assertEquals(null, session.selectedVehicle())
        assertEquals(HISTORY, session.readingHistory(VEHICLE)!!.text)
    }

    /** CA11. */
    @Test
    fun otherUserErasesHistory() = runBlocking<Unit> {
        loggedInWithHistory()
        val ticket = session.historyTicket()

        assertTrue(session.login(USER, PASSWORD, rememberPassword = false) is AuthResult.Success)
        assertEquals(HISTORY, session.readingHistory(VEHICLE)!!.text)
        assertEquals(ticket, session.historyTicket())

        store.failRemove = { it == SecureEntry.READING_HISTORY }
        assertEquals(AuthResult.Failure(AuthError.StorageUnavailable), session.login(OTHER_USER, PASSWORD, rememberPassword = false))
        assertEquals(USER, account.username())
        assertEquals(SELECTION, session.selectedVehicle())

        store.failRemove = { false }
        assertTrue(session.login(OTHER_USER, PASSWORD, rememberPassword = false) is AuthResult.Success)
        assertEquals(null, session.readingHistory(VEHICLE)!!.text)
        assertEquals(null, session.selectedVehicle())
        assertFalse(session.updateReadingHistory(ticket, VEHICLE) { HistoryEdit.Put(HISTORY) })
        assertFalse(SecureEntry.READING_HISTORY in account.storedEntries()!!)
    }

    /** CA14. */
    @Test
    fun changingVehicleErasesHistoryFirst() = runBlocking<Unit> {
        loggedInWithHistory()
        val ticket = session.historyTicket()

        store.failRemove = { it == SecureEntry.READING_HISTORY }
        assertFalse(session.forgetSelectedVehicle())
        assertEquals(SELECTION, session.selectedVehicle())
        assertEquals(HISTORY, session.readingHistory(VEHICLE)!!.text)

        // Falla la ficha: el historial ya no está.
        store.failRemove = { it == SecureEntry.SELECTED_VEHICLE }
        assertFalse(session.forgetSelectedVehicle())
        assertEquals(null, session.readingHistory(VEHICLE)!!.text)

        store.failRemove = { false }
        assertTrue(session.forgetSelectedVehicle())
        assertEquals(null, session.selectedVehicle())
        assertFalse(session.updateReadingHistory(ticket, VEHICLE) { HistoryEdit.Put(HISTORY) })
        assertFalse(SecureEntry.READING_HISTORY in account.storedEntries()!!)
    }

    /** CA16: «Cerrar sesión» no deja ninguna entrada, y una escritura anterior ya no vale. */
    @Test
    fun logoutErasesHistory() = runBlocking<Unit> {
        loggedInWithHistory()
        val ticket = session.historyTicket()

        assertTrue(session.logout())

        assertEquals(emptySet<SecureEntry>(), account.storedEntries())
        assertFalse(session.updateReadingHistory(ticket, VEHICLE) { HistoryEdit.Put(HISTORY) })
        assertEquals(emptySet<SecureEntry>(), account.storedEntries())
    }

    /** Qué hace cada [HistoryEdit], y cuándo no se sabe qué hay. */
    @Test
    fun historyEdits() = runBlocking<Unit> {
        loggedInWithHistory()
        val ticket = session.historyTicket()
        assertTrue(session.updateReadingHistory(ticket, VEHICLE) { HistoryEdit.Keep })
        assertFalse(session.updateReadingHistory(ticket, VEHICLE) { HistoryEdit.Reject })
        assertEquals(HISTORY, session.readingHistory(VEHICLE)!!.text)

        store.failPut = { it == SecureEntry.READING_HISTORY }
        assertFalse(session.resetReadingHistory(VEHICLE) { HistoryEdit.Put("otro-texto-de-prueba") })
        assertEquals(HISTORY, session.readingHistory(VEHICLE)!!.text)
        // El reset ha invalidado el ticket aunque no haya escrito.
        assertFalse(session.updateReadingHistory(ticket, VEHICLE) { HistoryEdit.Keep })

        assertTrue(session.resetReadingHistory(VEHICLE) { HistoryEdit.Put("otro-texto-de-prueba", removeIfFails = true) })
        assertEquals(null, session.readingHistory(VEHICLE)!!.text)
        store.failPut = { false }

        assertTrue(session.resetReadingHistory(VEHICLE) { HistoryEdit.Put(HISTORY) })
        store.failGet = { it == SecureEntry.READING_HISTORY }
        assertEquals(null, session.readingHistory(VEHICLE))
        store.failGet = { it == SecureEntry.USERNAME }
        assertEquals(null, session.readingHistory(VEHICLE))
        store.failGet = { false }
        assertEquals(HISTORY, session.readingHistory(VEHICLE)!!.text)
    }

    /** CA25: la marca distingue cuenta y coche, no los lleva en claro, y ningún toString la imprime. */
    @Test
    fun historyOwnerIsOpaque() = runBlocking<Unit> {
        loggedInWithHistory()
        val slot = session.readingHistory(VEHICLE)!!
        assertTrue(Regex("[0-9a-f]{8}").matches(slot.owner))
        assertEquals(slot.owner, session.readingHistory(VEHICLE)!!.owner)
        assertNotEquals(slot.owner, session.readingHistory(OTHER_VEHICLE)!!.owner)
        assertEquals("HistorySlot(<redactado>)", slot.toString())
        assertEquals("Put(<redactado>)", HistoryEdit.Put(HISTORY).toString())

        assertTrue(session.login(OTHER_USER, PASSWORD, rememberPassword = false) is AuthResult.Success)
        assertNotEquals(slot.owner, session.readingHistory(VEHICLE)!!.owner)
    }

    // --- Ayudantes ----------------------------------------------------------------------------------------

    private suspend fun loggedInWithHistory() {
        loggedIn()
        assertTrue(session.saveSelectedVehicle(SELECTION) is AuthResult.Success)
        assertTrue(session.resetReadingHistory(VEHICLE) { HistoryEdit.Put(HISTORY) })
    }

    private suspend fun withProfile() {
        assertTrue(account.saveSigningProfile(TestProfiles.json()))
    }

    private suspend fun loggedIn(remember: Boolean = false) {
        withProfile()
        assertTrue(session.login(USER, PASSWORD, rememberPassword = remember) is AuthResult.Success)
        api.calls.clear()
    }

    /** Pasa la caducidad del token CCS (3600 s - 360 de margen). */
    private fun expire() {
        now += 2 * 60 * 60 * 1000L
    }

    private fun <T> successOf(result: AuthResult<T>): T {
        assertTrue(result.toString(), result is AuthResult.Success)
        return (result as AuthResult.Success).value
    }

    private companion object {
        const val USER = "usuario-de-prueba"
        const val OTHER_USER = "otro-usuario-de-prueba"
        const val SELECTION = "ficha-de-prueba"
        const val HISTORY = "historial-de-prueba"
        const val VEHICLE = "00000000-0000-0000-0000-000000000001"
        const val OTHER_VEHICLE = "00000000-0000-0000-0000-000000000002"
        const val PASSWORD = "contraseña-de-prueba"
        const val TIMEOUT = 5_000L
        const val NEW_DEVICE_ID = "00000000-0000-0000-0000-000000000011"
    }
}

/**
 * [SecureStore] que anota el nombre de cada llamada antes de delegar. Con [failGet], [failPut] o [failRemove], esa entrada
 * falla sin tocar el almacén (#38), como con la clave no disponible o el disco lleno. Solo existe bajo `src/test`.
 */
internal class CountingStore(private val delegate: SecureStore) : SecureStore {
    val log: MutableList<String> = Collections.synchronizedList(mutableListOf())

    @Volatile var failGet: (SecureEntry) -> Boolean = { false }
    @Volatile var failPut: (SecureEntry) -> Boolean = { false }
    @Volatile var failRemove: (SecureEntry) -> Boolean = { false }

    override suspend fun get(entry: SecureEntry): String? {
        log += "get"
        return if (failGet(entry)) null else delegate.get(entry)
    }

    override suspend fun put(entry: SecureEntry, value: String): Boolean {
        log += "put"
        return !failPut(entry) && delegate.put(entry, value)
    }

    override suspend fun remove(entry: SecureEntry): Boolean {
        log += "remove"
        return !failRemove(entry) && delegate.remove(entry)
    }

    override suspend fun getOrPut(entry: SecureEntry, produce: () -> String): String? {
        log += "getOrPut"
        return delegate.getOrPut(entry, produce)
    }

    override suspend fun clear(): Boolean {
        log += "clear"
        return delegate.clear()
    }

    override suspend fun storedEntries(): Set<SecureEntry>? {
        log += "storedEntries"
        return delegate.storedEntries()
    }
}
