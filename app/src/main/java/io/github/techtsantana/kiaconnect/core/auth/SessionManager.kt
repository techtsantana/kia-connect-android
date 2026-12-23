// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py y VehicleManager.py.
package io.github.techtsantana.kiaconnect.core.auth

import io.github.techtsantana.kiaconnect.core.secure.AccountSecrets
import io.github.techtsantana.kiaconnect.core.secure.SecureEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

sealed interface SessionState {
    /** No hay blob de SESSION_TOKENS. */
    data object SignedOut : SessionState

    /** SESSION_TOKENS legible. */
    data object SignedIn : SessionState

    /**
     * Hay blob pero get() da null, storedEntries() da null, o hay SESSION_TOKENS sin DEVICE_ID (#8) → ofrecer
     * «Cerrar sesión».
     */
    data object Unreadable : SessionState
}

/** Estado del perfil de firma guardado (#8), sin peticiones. */
enum class ProfileStatus { MISSING, VALID, INVALID, UNREADABLE }

/**
 * El historial de lecturas guardado (#38), sin interpretar. [owner]: marca de la cuenta y el coche con los que se
 * pregunta. [text]: null = no hay historial. `toString` sin marca ni datos.
 */
class HistorySlot(val owner: String, val text: String?) {
    override fun toString(): String = "HistorySlot(<redactado>)"
}

/** Qué hacer con el historial tras verlo bajo el Mutex. La sesión no conoce su formato. */
sealed interface HistoryEdit {
    /** No escribe; true. */
    data object Keep : HistoryEdit

    /** No escribe; false. */
    data object Reject : HistoryEdit

    data object Remove : HistoryEdit

    /** Si no se puede guardar, queda lo anterior; con [removeIfFails], se quita la entrada. `toString` sin el valor. */
    class Put(val value: String, val removeIfFails: Boolean = false) : HistoryEdit {
        override fun toString(): String = "Put(<redactado>)"
    }
}

/**
 * Sesión de Kia Connect Europa: login, renovación del token CCS y cierre de sesión.
 *
 * Todas las operaciones (salvo [state]) se serializan con un [Mutex] y corren en un *scope* propio: dos
 * llamadas concurrentes provocan una sola renovación. [logout] sube la época, cancela lo que esté en marcha,
 * espera y borra; una operación que empieza con un logout en curso, o que ve la época cambiada antes de
 * escribir, devuelve [AuthError.Cancelled] sin tocar la API ni el almacén.
 *
 * Código `suspend`: no se captura `Exception` ni `Throwable`; solo la `CancellationException` del *scope*
 * propio, y se relanza si la cancelación viene del llamante.
 */
class SessionManager(
    private val account: AccountSecrets,
    private val api: AuthApi,
    private val clock: () -> Long,
    /** Obligatorio (#7): persistido en `request_limits`; nada de throttle en memoria en `src/main`. */
    private val throttle: LoginThrottle,
) {
    private val mutex = Mutex()
    private val scopeJob = SupervisorJob()
    private val scope = CoroutineScope(scopeJob)
    private val epoch = AtomicLong(0)
    private val closing = AtomicInteger(0)

    /** Aparte de [epoch] (#38): también cambia al activar, apagar o borrar el historial, y al cambiar de coche o de usuario. */
    private val historyEpoch = AtomicLong(0)

    suspend fun state(): SessionState {
        val entries = account.storedEntries() ?: return SessionState.Unreadable
        if (SecureEntry.SESSION_TOKENS !in entries) return SessionState.SignedOut
        // #8: con tokens y sin DEVICE_ID, accessGrant daría StorageUnavailable; la UI debe ofrecer «Cerrar sesión».
        if (SecureEntry.DEVICE_ID !in entries) return SessionState.Unreadable
        val tokens = account.sessionTokens()?.let(TokenSetCodec::decode)
        return if (tokens == null) SessionState.Unreadable else SessionState.SignedIn
    }

    /**
     * Sin Mutex, como [state]. storedEntries() null → UNREADABLE; sin SIGNING_PROFILE → MISSING; get() null →
     * UNREADABLE; el parser da Invalid → INVALID; Valid → VALID. No hace peticiones.
     */
    suspend fun profileStatus(): ProfileStatus {
        val entries = account.storedEntries() ?: return ProfileStatus.UNREADABLE
        if (SecureEntry.SIGNING_PROFILE !in entries) return ProfileStatus.MISSING
        val json = account.signingProfile() ?: return ProfileStatus.UNREADABLE
        return when (SigningProfileParser.parse(json)) {
            is ProfileParseResult.Valid -> ProfileStatus.VALID
            is ProfileParseResult.Invalid -> ProfileStatus.INVALID
        }
    }

    /** SELECTED_VEHICLE en claro (formato de SelectedVehicleCodec), o null si no está o no se puede leer. Sin Mutex. */
    suspend fun selectedVehicle(): String? = account.selectedVehicle()

    /** Guarda el vehículo elegido bajo el Mutex y con época. Logout en medio → Cancelled; put fallido → StorageUnavailable. */
    suspend fun saveSelectedVehicle(encoded: String): AuthResult<Unit> = runExclusive { started ->
        when {
            isStale(started) -> fail(AuthError.Cancelled)
            account.saveSelectedVehicle(encoded) -> AuthResult.Success(Unit)
            else -> fail(AuthError.StorageUnavailable)
        }
    }

    /**
     * «Cambiar de vehículo», bajo el Mutex: borra primero el historial de lecturas (#38) y después la ficha. Si el
     * historial no se puede borrar, la ficha no se toca. true si ya no está ninguno de los dos.
     */
    suspend fun forgetSelectedVehicle(): Boolean {
        historyEpoch.incrementAndGet()
        val result = runExclusive { started ->
            when {
                isStale(started) -> fail(AuthError.Cancelled)
                account.forgetReadingHistory() && account.forgetSelectedVehicle() -> AuthResult.Success(Unit)
                else -> fail(AuthError.StorageUnavailable)
            }
        }
        return result is AuthResult.Success
    }

    // --- Historial de lecturas (#38) ----------------------------------------------------------------------

    /** Se pide antes de empezar una lectura y se entrega a [updateReadingHistory]. */
    fun historyTicket(): Long = historyEpoch.get()

    /** Lo guardado para esta cuenta y [vehicleId], o null si ahora no se puede saber. Sin Mutex y sin peticiones. */
    suspend fun readingHistory(vehicleId: String): HistorySlot? =
        withContext(Dispatchers.Default) { historySlot(vehicleId) }

    /**
     * Aplica [edit] bajo el Mutex, solo si nadie ha activado, apagado, borrado ni cambiado de coche o de usuario desde
     * [ticket]; si no, false sin escribir. [edit] recibe lo guardado en ese momento y no debe lanzar.
     */
    suspend fun updateReadingHistory(ticket: Long, vehicleId: String, edit: (HistorySlot?) -> HistoryEdit): Boolean =
        editHistory(vehicleId, edit) { historyEpoch.get() == ticket }

    /** Activar, apagar o borrar: invalida las lecturas en marcha **antes** de esperar al Mutex y aplica [edit]. */
    suspend fun resetReadingHistory(vehicleId: String, edit: (HistorySlot?) -> HistoryEdit): Boolean {
        historyEpoch.incrementAndGet()
        return editHistory(vehicleId, edit) { true }
    }

    private suspend fun editHistory(
        vehicleId: String,
        edit: (HistorySlot?) -> HistoryEdit,
        isCurrent: () -> Boolean,
    ): Boolean {
        val result = runExclusive { started ->
            if (!isCurrent()) return@runExclusive fail(AuthError.Cancelled)
            val change = edit(historySlot(vehicleId))
            // Otra vez, justo antes de escribir: leer y descifrar puede tardar.
            if (isStale(started) || !isCurrent()) return@runExclusive fail(AuthError.Cancelled)
            if (apply(change)) AuthResult.Success(Unit) else fail(AuthError.StorageUnavailable)
        }
        return result is AuthResult.Success
    }

    private suspend fun apply(change: HistoryEdit): Boolean = when (change) {
        HistoryEdit.Keep -> true
        HistoryEdit.Reject -> false
        HistoryEdit.Remove -> account.forgetReadingHistory()
        is HistoryEdit.Put ->
            account.saveReadingHistory(change.value) || (change.removeIfFails && account.forgetReadingHistory())
    }

    /**
     * null si no se puede saber de quién es o qué hay: el usuario falta o no se puede leer, o la entrada está y no se deja
     * leer. Una entrada dañada la borra el almacén al leerla: por eso [AccountSecrets.storedEntries] va después.
     */
    private suspend fun historySlot(vehicleId: String): HistorySlot? {
        val username = account.username() ?: return null
        val text = account.readingHistory()
        if (text == null) {
            val entries = account.storedEntries() ?: return null
            if (SecureEntry.READING_HISTORY in entries) return null
        }
        return HistorySlot(historyOwner(username, vehicleId), text)
    }

    suspend fun login(
        username: String,
        password: String,
        rememberPassword: Boolean,
        truncatePasswordTo20: Boolean = false,
    ): AuthResult<Unit> = runExclusive { started ->
        when (val result = fullLogin(started, username, password, rememberPassword, truncatePasswordTo20)) {
            is AuthResult.Success -> AuthResult.Success(Unit)
            is AuthResult.Failure -> result
        }
    }

    suspend fun accessGrant(): AuthResult<AccessGrant> = runExclusive { started -> grant(started, rejectedToken = null) }

    /** #7 la llama una sola vez tras un 401/AUTH con ese grant: fuerza una renovación (o devuelve el token ya renovado). */
    suspend fun onAccessRejected(rejected: AccessGrant): AuthResult<AccessGrant> =
        runExclusive { started -> grant(started, rejectedToken = rejected.ccsAccessToken) }

    /**
     * #7, ante un 4002 de ccapi con ese grant (bajo el Mutex y con la época, como [onAccessRejected]): si el
     * DEVICE_ID guardado ya no es el de [rejected], devuelve el grant actual; si sigue siéndolo, vuelve a registrar el
     * dispositivo (una petición), guarda el nuevo y lo devuelve con el token actual. Un registro fallido devuelve su
     * error, sin plan B aleatorio (upstream tampoco lo tiene aquí); con RateLimited o Blocked el gate ya está cerrado.
     */
    suspend fun onDeviceRejected(rejected: AccessGrant): AuthResult<AccessGrant> = runExclusive { started ->
        when (val current = grant(started, rejectedToken = null)) {
            is AuthResult.Failure -> current
            is AuthResult.Success ->
                if (current.value.deviceId != rejected.deviceId) current else reRegister(started, current.value)
        }
    }

    /** Sube la época, cancela lo que esté en marcha, espera y borra todo (AccountSecrets.logout) bajo el Mutex. */
    suspend fun logout(): Boolean = withContext(NonCancellable) {
        closing.incrementAndGet()
        epoch.incrementAndGet()
        historyEpoch.incrementAndGet()
        try {
            val running = scopeJob.children.toList()
            running.forEach { it.cancel() }
            running.joinAll()
            mutex.withLock { account.logout() }
        } finally {
            closing.decrementAndGet()
        }
    }

    /** Para #8 (S7): valida con SigningProfileParser y guarda bajo el Mutex. Invalid → SigningProfileInvalid. */
    suspend fun importSigningProfile(json: String): AuthResult<Unit> = runExclusive { started ->
        when (val parsed = SigningProfileParser.parse(json)) {
            is ProfileParseResult.Invalid -> fail(AuthError.SigningProfileInvalid(parsed.reason, parsed.field))
            is ProfileParseResult.Valid -> when {
                isStale(started) -> fail(AuthError.Cancelled)
                account.saveSigningProfile(json) -> AuthResult.Success(Unit)
                else -> fail(AuthError.StorageUnavailable)
            }
        }
    }

    /** Para #8 (S7): «Olvidar contraseña» bajo el Mutex. */
    suspend fun forgetPassword(): Boolean {
        val result = runExclusive { started ->
            when {
                isStale(started) -> fail(AuthError.Cancelled)
                account.forgetPassword() -> AuthResult.Success(Unit)
                else -> fail(AuthError.StorageUnavailable)
            }
        }
        return result is AuthResult.Success
    }

    // --- Ejecución exclusiva ------------------------------------------------------------------------------

    /**
     * Ejecuta [block] en el *scope* propio y bajo el [Mutex]. La época se captura al llamar; ya dentro del
     * Mutex, con un logout en curso o con otra época, devuelve Cancelled sin ejecutar [block].
     */
    private suspend fun <T> runExclusive(block: suspend (startedAt: Long) -> AuthResult<T>): AuthResult<T> {
        val started = epoch.get()
        val deferred = scope.async {
            mutex.withLock {
                if (isStale(started)) fail(AuthError.Cancelled) else block(started)
            }
        }
        return try {
            deferred.await()
        } catch (e: CancellationException) {
            // Cancelado por logout (el llamante sigue activo) → Cancelled; si el cancelado es el llamante, se relanza.
            if (currentCoroutineContext().isActive) fail(AuthError.Cancelled) else throw e
        }
    }

    private fun isStale(started: Long): Boolean = closing.get() > 0 || epoch.get() != started

    // --- Login y renovación (siempre dentro del Mutex) -----------------------------------------------------

    private suspend fun fullLogin(
        started: Long,
        username: String,
        password: String,
        rememberPassword: Boolean,
        truncatePasswordTo20: Boolean,
    ): AuthResult<AccessGrant> {
        throttle.blockedUntil()?.let { return fail(AuthError.Throttled(it)) }
        val profile = when (val loaded = loadProfile()) {
            is AuthResult.Success -> loaded.value
            is AuthResult.Failure -> return loaded
        }
        // #38 (N3): si no se sabe quién hay guardado, el login no podría terminar: mejor antes de gastar peticiones.
        if (storedUser(username) == StoredUser.UNREADABLE) return fail(AuthError.StorageUnavailable)

        val deviceId = when (val registered = api.registerDevice(profile)) {
            is AuthResult.Success -> {
                if (isStale(started)) return fail(AuthError.Cancelled)
                if (!account.saveDeviceId(registered.value)) return fail(AuthError.StorageUnavailable)
                registered.value
            }
            is AuthResult.Failure -> when (registered.error) {
                // S1 de #7: con un código de límite o de bloqueo no hay plan B, el login se corta aquí.
                AuthError.Network, AuthError.BudgetExhausted, AuthError.RateLimited, AuthError.Blocked -> return registered
                else -> {
                    // Plan B, como upstream: el UUID aleatorio de AccountSecrets.deviceId() (getOrPut, escribe).
                    if (isStale(started)) return fail(AuthError.Cancelled)
                    account.deviceId() ?: return fail(AuthError.StorageUnavailable)
                }
            }
        }

        val usedPassword = if (truncatePasswordTo20) password.take(MAX_PASSWORD_HINT) else password
        val code = when (val signed = api.signIn(profile, username, usedPassword)) {
            is AuthResult.Success -> signed.value
            is AuthResult.Failure -> {
                if (signed.error is AuthError.InvalidCredentials) throttle.recordInvalidCredentials()
                return signed
            }
        }
        val cci = when (val exchanged = api.exchangeCode(profile, deviceId, code)) {
            is AuthResult.Success -> exchanged.value
            is AuthResult.Failure -> return exchanged
        }
        val ccs = when (val exchanged = api.exchangeCcs(profile, deviceId, cci)) {
            is AuthResult.Success -> exchanged.value
            is AuthResult.Failure -> return exchanged
        }

        if (isStale(started)) return fail(AuthError.Cancelled)
        val tokens = TokenSet(cci, ccs.accessToken, TokenSet.validUntil(clock(), ccs.expiresInSeconds))
        // S3 de #8: otra cuenta no hereda el vehículo elegido ni, desde #38, el historial. El re-login de renew() usa el
        // mismo usuario y los conserva.
        if (!prepareFor(username)) return fail(AuthError.StorageUnavailable)
        if (!account.saveLogin(username, usedPassword, rememberPassword)) return fail(AuthError.StorageUnavailable)
        if (!account.saveSessionTokens(TokenSetCodec.encode(tokens))) return fail(AuthError.StorageUnavailable)
        throttle.reset()
        return AuthResult.Success(AccessGrant(tokens.ccsAccessToken, deviceId, profile))
    }

    private enum class StoredUser { SAME, OTHER, MISSING, UNREADABLE }

    /** `storedEntries()` va después de `username()` (N3 de #38): un usuario dañado lo borra el almacén al leerlo y falta. */
    private suspend fun storedUser(username: String): StoredUser {
        val stored = account.username()
        if (stored != null) return if (stored == username) StoredUser.SAME else StoredUser.OTHER
        val entries = account.storedEntries() ?: return StoredUser.UNREADABLE
        return if (SecureEntry.USERNAME in entries) StoredUser.UNREADABLE else StoredUser.MISSING
    }

    /**
     * Lo guardado que no debe heredar [username] (#38). false = no se ha podido, y el login no sigue. Un usuario guardado
     * que no se puede leer no es otro usuario: no se borra nada. Si falta, no se sabe de quién era el historial: se olvida
     * la ficha, como siempre, y el historial lo decide después su marca.
     */
    private suspend fun prepareFor(username: String): Boolean = when (storedUser(username)) {
        StoredUser.SAME -> true
        StoredUser.OTHER -> {
            historyEpoch.incrementAndGet()
            account.forgetReadingHistory() && account.forgetSelectedVehicle()
        }
        StoredUser.MISSING -> {
            historyEpoch.incrementAndGet()
            account.forgetSelectedVehicle()
        }
        StoredUser.UNREADABLE -> false
    }

    /**
     * Grant vigente o renovado. Con [rejectedToken] (onAccessRejected): si el token guardado sigue siendo ese,
     * renueva sin mirar la caducidad; si ya cambió, sigue como accessGrant con el actual.
     */
    private suspend fun grant(started: Long, rejectedToken: String?): AuthResult<AccessGrant> {
        val entries = account.storedEntries() ?: return fail(AuthError.StorageUnavailable)
        if (SecureEntry.SESSION_TOKENS !in entries) return fail(AuthError.NotSignedIn)
        if (SecureEntry.DEVICE_ID !in entries) return fail(AuthError.StorageUnavailable)
        val tokens = account.sessionTokens()?.let(TokenSetCodec::decode) ?: return fail(AuthError.StorageUnavailable)
        val deviceId = account.deviceId()?.takeIf { HeaderValues.DEVICE_ID.matches(it) }
            ?: return fail(AuthError.StorageUnavailable)
        // #7: el perfil viaja en el grant, también en el camino rápido (sin perfil, sin peticiones).
        val profile = when (val loaded = loadProfile()) {
            is AuthResult.Success -> loaded.value
            is AuthResult.Failure -> return loaded
        }

        val forced = rejectedToken != null && rejectedToken == tokens.ccsAccessToken
        if (!forced && tokens.isValidAt(clock())) {
            return AuthResult.Success(AccessGrant(tokens.ccsAccessToken, deviceId, profile))
        }
        return renew(started, tokens, deviceId, profile)
    }

    /** Nuevo registro del dispositivo para [onDeviceRejected]: una petición, sin plan B. */
    private suspend fun reRegister(started: Long, current: AccessGrant): AuthResult<AccessGrant> =
        when (val registered = api.registerDevice(current.profile)) {
            is AuthResult.Failure -> registered
            is AuthResult.Success -> when {
                isStale(started) -> fail(AuthError.Cancelled)
                !account.saveDeviceId(registered.value) -> fail(AuthError.StorageUnavailable)
                else -> AuthResult.Success(AccessGrant(current.ccsAccessToken, registered.value, current.profile))
            }
        }

    /** Como mucho un ciclo por llamada: refresh + CCS; si no, como mucho un login con la contraseña recordada. */
    private suspend fun renew(
        started: Long,
        tokens: TokenSet,
        deviceId: String,
        profile: SigningProfile,
    ): AuthResult<AccessGrant> {
        val error = when (val refreshed = api.refreshCci(profile, deviceId, tokens.cci)) {
            is AuthResult.Success -> when (val ccs = api.exchangeCcs(profile, deviceId, refreshed.value)) {
                is AuthResult.Success -> {
                    if (isStale(started)) return fail(AuthError.Cancelled)
                    val renewed = TokenSet(
                        refreshed.value,
                        ccs.value.accessToken,
                        TokenSet.validUntil(clock(), ccs.value.expiresInSeconds),
                    )
                    if (!account.saveSessionTokens(TokenSetCodec.encode(renewed))) return fail(AuthError.StorageUnavailable)
                    return AuthResult.Success(AccessGrant(renewed.ccsAccessToken, deviceId, profile))
                }
                is AuthResult.Failure -> ccs.error
            }
            is AuthResult.Failure -> refreshed.error
        }
        if (!allowsRelogin(error)) return fail(error)

        val password = account.rememberedPassword() ?: return fail(AuthError.NeedsPassword)
        val username = account.username() ?: return fail(AuthError.NeedsPassword)
        val relogin = fullLogin(started, username, password, rememberPassword = true, truncatePasswordTo20 = false)
        if (relogin is AuthResult.Failure && relogin.error is AuthError.InvalidCredentials) {
            // S3: una contraseña cambiada en Kia no se reintenta en cada operación hasta el bloqueo.
            if (isStale(started)) return fail(AuthError.Cancelled)
            account.forgetPassword()
            return fail(AuthError.NeedsPassword)
        }
        return relogin
    }

    /** Errores con los que la renovación termina sin login completo. */
    private fun allowsRelogin(error: AuthError): Boolean = when (error) {
        is AuthError.SigningProfileOutdated,
        is AuthError.ServerUnavailable,
        AuthError.Network,
        AuthError.BudgetExhausted,
        AuthError.SigningProfileMissing,
        is AuthError.SigningProfileInvalid,
        AuthError.StorageUnavailable,
        AuthError.Cancelled,
        AuthError.RateLimited,
        AuthError.Blocked,
        -> false
        else -> true
    }

    private suspend fun loadProfile(): AuthResult<SigningProfile> {
        val json = account.signingProfile()
        if (json == null) {
            // M5 de #6: un perfil guardado que no se puede descifrar no es un perfil que falta.
            val entries = account.storedEntries() ?: return fail(AuthError.StorageUnavailable)
            return fail(if (SecureEntry.SIGNING_PROFILE in entries) AuthError.StorageUnavailable else AuthError.SigningProfileMissing)
        }
        return when (val parsed = SigningProfileParser.parse(json)) {
            is ProfileParseResult.Valid -> AuthResult.Success(parsed.profile)
            is ProfileParseResult.Invalid -> fail(AuthError.SigningProfileInvalid(parsed.reason, parsed.field))
        }
    }

    private fun fail(error: AuthError): AuthResult.Failure = AuthResult.Failure(error)

    private companion object {
        const val MAX_PASSWORD_HINT = 20
        const val OWNER_BYTES = 4

        /** Marca de la cuenta y el coche (#38): 8 cifras hexadecimales. Solo vive cifrada y en memoria. */
        fun historyOwner(username: String, vehicleId: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest("kia.history:${username.length}:$username:$vehicleId".toByteArray(Charsets.UTF_8))
                .take(OWNER_BYTES)
                .joinToString("") { "%02x".format(it) }
    }
}
