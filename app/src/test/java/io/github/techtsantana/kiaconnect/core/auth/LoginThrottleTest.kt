package io.github.techtsantana.kiaconnect.core.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** CA20 (límite de intentos). */
class LoginThrottleTest {

    private var now = 1_000_000L
    private val throttle = LoginThrottle({ now })

    @Test
    fun locksAfterThreeAndUnlocksAfter15Min() {
        repeat(2) { throttle.recordInvalidCredentials() }
        assertNull(throttle.blockedUntil())

        throttle.recordInvalidCredentials()
        assertEquals(now + 15 * 60_000L, throttle.blockedUntil())

        now += 15 * 60_000L - 1
        assertEquals(1_000_000L + 15 * 60_000L, throttle.blockedUntil())

        now += 1
        assertNull(throttle.blockedUntil())
        throttle.recordInvalidCredentials()
        assertNull(throttle.blockedUntil())
    }

    @Test
    fun successResets() {
        repeat(2) { throttle.recordInvalidCredentials() }
        throttle.reset()
        repeat(2) { throttle.recordInvalidCredentials() }

        assertNull(throttle.blockedUntil())
    }
}
