package io.github.techtsantana.kiaconnect.core.auth

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA8 (parte de SignInRedirect). */
class SignInRedirectTest {

    private fun url(text: String): HttpUrl = text.toHttpUrl()

    @Test
    fun codeIsCode() {
        val outcome = SignInRedirect.classify(url("https://test.invalid/cb?code=abc&state=ccsp"))

        assertTrue(outcome is SignInOutcome.Code)
        assertEquals("abc", (outcome as SignInOutcome.Code).code.value)
    }

    @Test
    fun invalidCredentials() {
        val outcome = SignInRedirect.classify(
            url("https://test.invalid/cb?error=x&error_description=%20Invalid%20Credentials%20"),
        )

        assertEquals(SignInOutcome.InvalidCredentials, outcome)
    }

    @Test
    fun otherErrorIsRejected() {
        assertEquals(SignInOutcome.Rejected, SignInRedirect.classify(url("https://test.invalid/cb?error=x&error_description=otra")))
    }

    @Test
    fun consentRequired() {
        assertEquals(
            SignInOutcome.ConsentRequired,
            SignInRedirect.classify(url("https://test.invalid/web/v1/user/authorization?x=1")),
        )
    }

    @Test
    fun backToLogin() {
        assertEquals(
            SignInOutcome.BackToLogin,
            SignInRedirect.classify(url("https://test.invalid/auth/api/v2/user/oauth2/authorize?state=ccsp")),
        )
    }

    @Test
    fun nullIsUnknown() {
        assertEquals(SignInOutcome.Unknown, SignInRedirect.classify(null))
        assertEquals(SignInOutcome.Unknown, SignInRedirect.classify(url("https://test.invalid/otra")))
    }

    @Test
    fun malformedCodeIsUnknown() {
        assertEquals(SignInOutcome.Unknown, SignInRedirect.classify(url("https://test.invalid/cb?code=a%20b")))
        assertEquals(SignInOutcome.Unknown, SignInRedirect.classify(url("https://test.invalid/cb?code=a%0Ab")))
    }
}
