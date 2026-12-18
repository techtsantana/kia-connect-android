package io.github.techtsantana.kiaconnect.core.auth

/**
 * Las llamadas de autenticación de Kia Connect Europa (región 1). Ningún método lanza salvo la
 * `CancellationException`: los fallos son [AuthResult.Failure].
 */
interface AuthApi {
    /** Registro del dispositivo en `ccapi`: devuelve el `deviceId` que asigna el servidor. */
    suspend fun registerDevice(profile: SigningProfile): AuthResult<String>

    /** authorize (con sus redirecciones) → certs → signin. Devuelve el código OAuth. */
    suspend fun signIn(profile: SigningProfile, username: String, password: String): AuthResult<AuthCode>

    suspend fun exchangeCode(profile: SigningProfile, deviceId: String, code: AuthCode): AuthResult<CciTokens>

    suspend fun exchangeCcs(profile: SigningProfile, deviceId: String, tokens: CciTokens): AuthResult<CcsToken>

    suspend fun refreshCci(profile: SigningProfile, deviceId: String, tokens: CciTokens): AuthResult<CciTokens>
}
