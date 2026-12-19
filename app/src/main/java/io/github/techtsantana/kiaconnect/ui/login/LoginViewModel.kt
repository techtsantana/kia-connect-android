package io.github.techtsantana.kiaconnect.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.ui.AppGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estado de la pantalla de login. Sin usuario, contraseña ni nada que el usuario haya escrito (CA11). */
data class LoginUiState(val rememberPassword: Boolean = false, val phase: LoginPhase = LoginPhase.Idle)

sealed interface LoginPhase {
    data object Idle : LoginPhase

    data object Submitting : LoginPhase

    /** Kia pide aceptar condiciones: aviso propio, sin enlace (Decisión 6). */
    data object ConsentRequired : LoginPhase

    /** [message] es siempre el `userMessage` del error, que no lleva datos. */
    data class Failed(val message: String, val action: LoginAction, val offerTruncate: Boolean) : LoginPhase

    data object Done : LoginPhase
}

enum class LoginAction { NONE, IMPORT_PROFILE, LOGOUT }

/**
 * Login (#8). Usuario y contraseña llegan como argumentos de [submit] y no se guardan en el estado: viven en los campos
 * del *composable*, fuera del estado restaurable. Un solo login a la vez. Si «Cerrar sesión» lo deshace, la sesión
 * devuelve Cancelled y la pantalla vuelve a Idle sin mensaje (S12).
 */
class LoginViewModel(private val gateway: AppGateway) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun setRememberPassword(value: Boolean) {
        _state.update { it.copy(rememberPassword = value) }
    }

    /** Ignorado si ya está en Submitting. Usuario o contraseña en blanco → no llama. */
    fun submit(username: String, password: String, truncateTo20: Boolean = false) {
        if (_state.value.phase == LoginPhase.Submitting) return
        if (username.isBlank() || password.isBlank()) return
        val remember = _state.value.rememberPassword
        _state.update { it.copy(phase = LoginPhase.Submitting) }
        viewModelScope.launch {
            val result = gateway.login(username, password, remember, truncateTo20)
            _state.update { it.copy(phase = phaseFor(result)) }
        }
    }

    fun dismissError() {
        _state.update {
            if (it.phase is LoginPhase.Failed || it.phase == LoginPhase.ConsentRequired) it.copy(phase = LoginPhase.Idle) else it
        }
    }

    private fun phaseFor(result: AuthResult<Unit>): LoginPhase = when (result) {
        is AuthResult.Success -> LoginPhase.Done
        is AuthResult.Failure -> when (val error = result.error) {
            AuthError.ConsentRequired -> LoginPhase.ConsentRequired
            AuthError.Cancelled -> LoginPhase.Idle
            is AuthError.InvalidCredentials -> LoginPhase.Failed(error.userMessage, LoginAction.NONE, error.passwordLongerThan20)
            AuthError.SigningProfileMissing,
            is AuthError.SigningProfileInvalid,
            is AuthError.SigningProfileOutdated,
            -> LoginPhase.Failed(error.userMessage, LoginAction.IMPORT_PROFILE, offerTruncate = false)
            AuthError.StorageUnavailable -> LoginPhase.Failed(error.userMessage, LoginAction.LOGOUT, offerTruncate = false)
            else -> LoginPhase.Failed(error.userMessage, LoginAction.NONE, offerTruncate = false)
        }
    }
}
