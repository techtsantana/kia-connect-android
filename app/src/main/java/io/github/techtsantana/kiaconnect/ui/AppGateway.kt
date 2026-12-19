package io.github.techtsantana.kiaconnect.ui

import io.github.techtsantana.kiaconnect.core.api.Vehicle
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.ProfileStatus
import io.github.techtsantana.kiaconnect.core.auth.SessionState
import io.github.techtsantana.kiaconnect.core.read.ReadResult

/**
 * Lo único que la UI puede pedir a la app (#8). Lo implementa el contenedor de la app. No expone la sesión del núcleo
 * ni su cierre directo (S7 de #7): [logout] cancela antes el lector.
 */
interface AppGateway {
    suspend fun sessionState(): SessionState

    suspend fun profileStatus(): ProfileStatus

    suspend fun importSigningProfile(json: String): AuthResult<Unit>

    suspend fun login(
        username: String,
        password: String,
        rememberPassword: Boolean,
        truncatePasswordTo20: Boolean,
    ): AuthResult<Unit>

    suspend fun forgetPassword(): Boolean

    /** Primero el lector, después la sesión. */
    suspend fun logout(): Boolean

    suspend fun vehicles(): ReadResult<List<Vehicle>>

    /** Decodificado con SelectedVehicleCodec; null si no hay o no se puede leer. */
    suspend fun selectedVehicle(): Vehicle?

    suspend fun selectVehicle(vehicle: Vehicle): Boolean

    suspend fun forgetSelectedVehicle(): Boolean
}
