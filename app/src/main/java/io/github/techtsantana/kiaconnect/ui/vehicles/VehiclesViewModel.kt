package io.github.techtsantana.kiaconnect.ui.vehicles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.techtsantana.kiaconnect.core.api.EngineType
import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.read.ReadError
import io.github.techtsantana.kiaconnect.core.read.ReadResult
import io.github.techtsantana.kiaconnect.ui.AppGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Una fila de la lista: solo el final del VIN ([vinTail], `***` y cuatro caracteres) se muestra. */
data class VehicleItem(val vehicle: Vehicle, val title: String?, val engineType: EngineType, val vinTail: String)

sealed interface VehiclesPhase {
    data object Loading : VehiclesPhase

    data class Loaded(val items: List<VehicleItem>) : VehiclesPhase

    data object Empty : VehiclesPhase

    /** [message]: el `userMessage` del error, sin datos. */
    data class Failed(val message: String, val action: VehiclesAction) : VehiclesPhase

    /** Elegido; [saved] false si no se pudo guardar (se usa igualmente en esta sesión). */
    data class Chosen(val vehicle: Vehicle, val saved: Boolean) : VehiclesPhase
}

enum class VehiclesAction { RETRY, LOGIN, IMPORT_PROFILE, LOGOUT, NONE }

/**
 * Lista de vehículos (#8): una petición por visita a la ruta (la instancia vive lo que dure la visita, S1). Los errores
 * de presupuesto o de límite no ofrecen reintentar.
 */
class VehiclesViewModel(private val gateway: AppGateway) : ViewModel() {

    private val _phase = MutableStateFlow<VehiclesPhase>(VehiclesPhase.Loading)
    val phase: StateFlow<VehiclesPhase> = _phase.asStateFlow()
    private var started = false
    private var selecting = false

    /** Solo la primera vez por instancia. */
    fun start() {
        if (started) return
        started = true
        load()
    }

    /** Solo si el error ofrece reintentar. */
    fun retry() {
        val current = _phase.value
        if (current is VehiclesPhase.Failed && current.action == VehiclesAction.RETRY) load()
    }

    fun select(vehicle: Vehicle) {
        if (selecting || _phase.value !is VehiclesPhase.Loaded) return
        selecting = true
        viewModelScope.launch {
            val saved = gateway.selectVehicle(vehicle)
            _phase.value = VehiclesPhase.Chosen(vehicle, saved)
        }
    }

    private fun load() {
        _phase.value = VehiclesPhase.Loading
        viewModelScope.launch {
            _phase.value = when (val result = gateway.vehicles()) {
                is ReadResult.Success -> if (result.value.isEmpty()) {
                    VehiclesPhase.Empty
                } else {
                    VehiclesPhase.Loaded(result.value.map(::itemOf))
                }
                is ReadResult.Failure -> failureOf(result.error)
            }
        }
    }

    private fun failureOf(error: ReadError): VehiclesPhase {
        if (error == ReadError.Cancelled) return VehiclesPhase.Loading
        return VehiclesPhase.Failed(error.userMessage, actionFor(error))
    }

    private fun actionFor(error: ReadError): VehiclesAction = when (error) {
        is ReadError.Auth -> when (error.error) {
            AuthError.NeedsPassword, AuthError.NotSignedIn -> VehiclesAction.LOGIN
            AuthError.SigningProfileMissing,
            is AuthError.SigningProfileInvalid,
            is AuthError.SigningProfileOutdated,
            -> VehiclesAction.IMPORT_PROFILE
            AuthError.StorageUnavailable -> VehiclesAction.LOGOUT
            else -> VehiclesAction.RETRY
        }
        ReadError.StorageUnavailable -> VehiclesAction.LOGOUT
        is ReadError.BudgetExhausted, is ReadError.RateLimited, is ReadError.AccountBlocked -> VehiclesAction.NONE
        ReadError.Network, is ReadError.ServerUnavailable, is ReadError.Api -> VehiclesAction.RETRY
        else -> VehiclesAction.NONE
    }

    private companion object {
        const val VIN_TAIL = 4

        fun itemOf(vehicle: Vehicle): VehicleItem = VehicleItem(
            vehicle = vehicle,
            title = vehicle.nickname?.takeIf { it.isNotBlank() } ?: vehicle.vehicleName?.takeIf { it.isNotBlank() },
            engineType = vehicle.engineType,
            vinTail = vehicle.vin?.takeIf { it.length >= VIN_TAIL }?.let { "***" + it.takeLast(VIN_TAIL) } ?: "",
        )
    }
}
