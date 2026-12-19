package io.github.techtsantana.kiaconnect.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.SigningProfileParser
import io.github.techtsantana.kiaconnect.ui.AppGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Qué pasó con el portapapeles después de leerlo (S2). */
enum class ClipboardNotice { CLEARED, CLEAR_IT_YOURSELF }

/** Fase de la importación. Ninguna lleva el texto del perfil (CA11). */
sealed interface ImportPhase {
    data object Idle : ImportPhase

    data object Importing : ImportPhase

    /** [message]: el `userMessage` del error (nombra el campo, nunca el valor) o un texto fijo. */
    data class Failed(val message: String) : ImportPhase

    data object Done : ImportPhase
}

/** Problemas de la fuente antes de validar el perfil. */
enum class SourceProblem { TOO_LARGE, NOT_TEXT, UNREADABLE, EMPTY }

/**
 * Importación del perfil de firma (#8) desde un fichero o desde el portapapeles. El texto solo pasa por aquí de camino
 * a `AppGateway.importSigningProfile`; no se guarda en el estado. Si se ha leído texto del portapapeles, se pide
 * borrarlo, salga bien o mal la importación (S2, QT8-3).
 */
class ProfileImportViewModel(private val gateway: AppGateway) : ViewModel() {

    private val _phase = MutableStateFlow<ImportPhase>(ImportPhase.Idle)
    private val _clipboardClearRequested = MutableStateFlow(false)
    private val _clipboardNotice = MutableStateFlow<ClipboardNotice?>(null)

    val phase: StateFlow<ImportPhase> = _phase.asStateFlow()

    /** true cuando la pantalla debe borrar el portapapeles: se ha leído texto del clip (S2), salga bien o mal. */
    val clipboardClearRequested: StateFlow<Boolean> = _clipboardClearRequested.asStateFlow()
    val clipboardNotice: StateFlow<ClipboardNotice?> = _clipboardNotice.asStateFlow()

    /** Fichero ya leído con BoundedTextReader. Ignorado si Importing. No guarda el texto. */
    fun importFromFile(json: String) {
        if (_phase.value == ImportPhase.Importing) return
        if (json.isEmpty()) {
            onSourceProblem(SourceProblem.EMPTY)
            return
        }
        import(json)
    }

    /**
     * Pulsación de «Pegar»: null o vacío → EMPTY (no pide borrar); más largo que `MAX_CHARS` → TOO_LARGE sin
     * convertirlo a String, y pide borrar; si no, importa y pide borrar. Ignorado si Importing.
     */
    fun importFromClipboard(text: CharSequence?) {
        if (_phase.value == ImportPhase.Importing) return
        if (text == null || text.isEmpty()) {
            onSourceProblem(SourceProblem.EMPTY)
            return
        }
        _clipboardNotice.value = null
        _clipboardClearRequested.value = true
        if (text.length > SigningProfileParser.MAX_CHARS) {
            onSourceProblem(SourceProblem.TOO_LARGE)
            return
        }
        import(text.toString())
    }

    /** La pantalla informa del borrado: true → CLEARED; false (API 26-27 o fallo) → CLEAR_IT_YOURSELF. */
    fun onClipboardCleared(cleared: Boolean) {
        _clipboardClearRequested.value = false
        _clipboardNotice.value = if (cleared) ClipboardNotice.CLEARED else ClipboardNotice.CLEAR_IT_YOURSELF
    }

    fun onSourceProblem(problem: SourceProblem) {
        if (_phase.value == ImportPhase.Importing) return
        _phase.value = ImportPhase.Failed(messageFor(problem))
    }

    private fun import(json: String) {
        _phase.value = ImportPhase.Importing
        viewModelScope.launch {
            _phase.value = when (val result = gateway.importSigningProfile(json)) {
                is AuthResult.Success -> ImportPhase.Done
                is AuthResult.Failure -> ImportPhase.Failed(result.error.userMessage)
            }
        }
    }

    companion object {
        const val MESSAGE_TOO_LARGE = "El perfil de firma es demasiado grande."
        const val MESSAGE_NOT_TEXT = "El fichero no es texto UTF-8."
        const val MESSAGE_UNREADABLE = "No se ha podido leer el fichero."
        const val MESSAGE_EMPTY = "No hay ningún texto que importar."

        fun messageFor(problem: SourceProblem): String = when (problem) {
            SourceProblem.TOO_LARGE -> MESSAGE_TOO_LARGE
            SourceProblem.NOT_TEXT -> MESSAGE_NOT_TEXT
            SourceProblem.UNREADABLE -> MESSAGE_UNREADABLE
            SourceProblem.EMPTY -> MESSAGE_EMPTY
        }
    }
}
