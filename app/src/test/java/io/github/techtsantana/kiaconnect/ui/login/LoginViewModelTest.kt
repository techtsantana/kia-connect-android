package io.github.techtsantana.kiaconnect.ui.login

import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.AuthStep
import io.github.techtsantana.kiaconnect.core.auth.ProfileField
import io.github.techtsantana.kiaconnect.core.auth.ProfileInvalidReason
import io.github.techtsantana.kiaconnect.ui.FakeAppGateway
import io.github.techtsantana.kiaconnect.ui.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** CA4, CA11, CA12 y CA13: LoginViewModel con FakeAppGateway. */
class LoginViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val gateway = FakeAppGateway()
    private val vm = LoginViewModel(gateway)

    @Test
    fun rememberIsOffByDefault() {
        assertFalse(vm.state.value.rememberPassword)

        vm.submit(USER, PASSWORD)
        assertEquals(false, gateway.lastRemember)

        vm.setRememberPassword(true)
        vm.submit(USER, PASSWORD)
        assertEquals(true, gateway.lastRemember)
    }

    @Test
    fun successIsDone() {
        vm.submit(USER, PASSWORD)

        assertEquals(LoginPhase.Done, vm.state.value.phase)
        assertEquals(1, gateway.count("login"))
        assertEquals(false, gateway.lastTruncate)
    }

    @Test
    fun doubleSubmitIsOneLogin() {
        val gate = CompletableDeferred<AuthResult<Unit>>()
        gateway.loginGate = gate

        vm.submit(USER, PASSWORD)
        vm.submit(USER, PASSWORD)
        assertEquals(LoginPhase.Submitting, vm.state.value.phase)
        gate.complete(AuthResult.Success(Unit))

        assertEquals(1, gateway.count("login"))
        assertEquals(LoginPhase.Done, vm.state.value.phase)
    }

    @Test
    fun blankFieldsDoNotCall() {
        vm.submit("", PASSWORD)
        vm.submit("   ", PASSWORD)
        vm.submit(USER, "")
        vm.submit(USER, " ")

        assertEquals(0, gateway.count("login"))
        assertEquals(LoginPhase.Idle, vm.state.value.phase)
    }

    @Test
    fun invalidCredentialsOffersTruncateOnlyWhenLong() {
        gateway.loginResult = AuthResult.Failure(AuthError.InvalidCredentials(passwordLongerThan20 = false))
        vm.submit(USER, PASSWORD)
        val short = vm.state.value.phase as LoginPhase.Failed
        assertFalse(short.offerTruncate)
        assertEquals(LoginAction.NONE, short.action)
        assertEquals(AuthError.InvalidCredentials(false).userMessage, short.message)

        gateway.loginResult = AuthResult.Failure(AuthError.InvalidCredentials(passwordLongerThan20 = true))
        vm.submit(USER, PASSWORD)
        val long = vm.state.value.phase as LoginPhase.Failed
        assertTrue(long.offerTruncate)
    }

    @Test
    fun truncateRetryPassesFlag() {
        gateway.loginResult = AuthResult.Failure(AuthError.InvalidCredentials(passwordLongerThan20 = true))
        vm.submit(USER, PASSWORD)

        gateway.loginResult = AuthResult.Success(Unit)
        vm.submit(USER, PASSWORD, truncateTo20 = true)

        assertEquals(true, gateway.lastTruncate)
        assertEquals(LoginPhase.Done, vm.state.value.phase)
    }

    @Test
    fun consentRequiredHasNoLink() {
        gateway.loginResult = AuthResult.Failure(AuthError.ConsentRequired)

        vm.submit(USER, PASSWORD)

        assertEquals(LoginPhase.ConsentRequired, vm.state.value.phase)
        val message = AuthError.ConsentRequired.userMessage
        for (link in listOf("http", "www.", "://")) assertFalse(link, message.contains(link))
        vm.dismissError()
        assertEquals(LoginPhase.Idle, vm.state.value.phase)
    }

    @Test
    fun profileErrorsOfferImport() {
        val errors = listOf(
            AuthError.SigningProfileMissing,
            AuthError.SigningProfileInvalid(ProfileInvalidReason.BAD_FORMAT, ProfileField.FORMAT),
            AuthError.SigningProfileOutdated(9036),
        )
        for (error in errors) {
            gateway.loginResult = AuthResult.Failure(error)
            vm.submit(USER, PASSWORD)

            val failed = vm.state.value.phase as LoginPhase.Failed
            assertEquals(error.toString(), LoginAction.IMPORT_PROFILE, failed.action)
            assertEquals(error.userMessage, failed.message)
        }
    }

    @Test
    fun storageOffersLogout() {
        gateway.loginResult = AuthResult.Failure(AuthError.StorageUnavailable)
        vm.submit(USER, PASSWORD)
        assertEquals(LoginAction.LOGOUT, (vm.state.value.phase as LoginPhase.Failed).action)

        gateway.loginResult = AuthResult.Failure(AuthError.ServerUnavailable(AuthStep.SIGN_IN, 503))
        vm.submit(USER, PASSWORD)
        assertEquals(LoginAction.NONE, (vm.state.value.phase as LoginPhase.Failed).action)
    }

    @Test
    fun cancelledByLogoutIsIdle() = runBlocking<Unit> {
        gateway.loginGate = CompletableDeferred()
        vm.submit(USER, PASSWORD)
        assertEquals(LoginPhase.Submitting, vm.state.value.phase)

        assertTrue(gateway.logout())

        assertEquals(LoginPhase.Idle, vm.state.value.phase)
    }

    @Test
    fun stateNeverHoldsCredentials() {
        val states = mutableListOf(vm.state.value.toString())
        vm.setRememberPassword(true)
        gateway.loginGate = CompletableDeferred()
        vm.submit(USER, PASSWORD)
        states += vm.state.value.toString()
        gateway.loginGate!!.complete(AuthResult.Failure(AuthError.InvalidCredentials(true)))
        states += vm.state.value.toString()
        gateway.loginGate = null
        gateway.loginResult = AuthResult.Success(Unit)
        vm.submit(USER, PASSWORD)
        states += vm.state.value.toString()

        for (text in states) {
            assertFalse(text, text.contains(USER))
            assertFalse(text, text.contains(PASSWORD))
        }
    }

    private companion object {
        const val USER = "usuario-de-prueba"
        const val PASSWORD = "contraseña-de-prueba-larga"
    }
}
