// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py.
package io.github.techtsantana.kiaconnect.core.auth

import okhttp3.HttpUrl

/** Qué significa el `Location` del 302 de `signin`. Ninguna variante guarda texto de la URL salvo el código. */
sealed interface SignInOutcome {
    class Code(val code: AuthCode) : SignInOutcome {
        override fun toString(): String = "Code(<redactado>)"
    }

    /** `error` + `error_description` «invalid credentials» (sin espacios alrededor, sin mayúsculas). */
    data object InvalidCredentials : SignInOutcome

    /** `error` con otra descripción (que no se guarda). */
    data object Rejected : SignInOutcome

    /** Contiene `/web/v1/user/authorization`. */
    data object ConsentRequired : SignInOutcome

    /** Contiene `authorize`: el IDP ha devuelto al formulario de login. */
    data object BackToLogin : SignInOutcome

    data object Unknown : SignInOutcome
}

/**
 * Clasifica la URL ya resuelta (`HttpUrl.resolve`) del `Location` de `signin`. Recibe `HttpUrl?` y no el
 * texto: un `Location` malformado llega aquí como null (S2). Nunca lanza.
 */
object SignInRedirect {
    private const val CONSENT_PATH = "/web/v1/user/authorization"
    private const val INVALID_CREDENTIALS = "invalid credentials"

    fun classify(location: HttpUrl?): SignInOutcome {
        if (location == null) return SignInOutcome.Unknown
        val code = location.queryParameter("code")
        if (!code.isNullOrEmpty()) {
            return if (HeaderValues.AUTH_CODE.matches(code)) SignInOutcome.Code(AuthCode(code)) else SignInOutcome.Unknown
        }
        val error = location.queryParameter("error")
        if (!error.isNullOrEmpty()) {
            val description = location.queryParameter("error_description") ?: ""
            return if (description.trim().lowercase() == INVALID_CREDENTIALS) {
                SignInOutcome.InvalidCredentials
            } else {
                SignInOutcome.Rejected
            }
        }
        val text = location.toString()
        if (CONSENT_PATH in text) return SignInOutcome.ConsentRequired
        if ("authorize" in text) return SignInOutcome.BackToLogin
        return SignInOutcome.Unknown
    }
}
