package io.github.techtsantana.kiaconnect.core.auth

import io.github.techtsantana.kiaconnect.core.budget.InMemoryLimitsStore
import io.github.techtsantana.kiaconnect.core.budget.LimitsState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** CA20 de #6 y CA13 de #7 (límite de intentos, persistido). */
class LoginThrottleTest {

    private var now = 1_000_000L
    private val store = InMemoryLimitsStore()
    private val throttle = LoginThrottle(store, { now })

    @Test
    fun locksAfterThreeAndUnlocksAfter15Min() = runBlocking<Unit> {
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
    fun successResets() = runBlocking<Unit> {
        repeat(2) { throttle.recordInvalidCredentials() }
        throttle.reset()
        repeat(2) { throttle.recordInvalidCredentials() }

        assertNull(throttle.blockedUntil())
    }

    @Test
    fun locksAfterThreeAndSurvivesRestart() = runBlocking<Unit> {
        repeat(3) { throttle.recordInvalidCredentials() }
        val until = now + 15 * 60_000L

        val restarted = LoginThrottle(store, { now })

        assertEquals(until, restarted.blockedUntil())
        assertEquals(3, store.state.loginFailures)
        assertEquals(until, store.state.loginLockedUntilEpochMillis)

        now = until
        assertNull(restarted.blockedUntil())
        assertEquals(0, store.state.loginFailures)
        assertNull(store.state.loginLockedUntilEpochMillis)
    }

    @Test
    fun ioFailureOrCorruptNeverBlocks() = runBlocking<Unit> {
        store.failWithIOException = true
        repeat(3) { throttle.recordInvalidCredentials() }
        assertNull(throttle.blockedUntil())

        store.failWithIOException = false
        store.state = LimitsState.DEFAULT.copy(corrupt = true, loginLockedUntilEpochMillis = now + 60_000L)
        assertNull(throttle.blockedUntil())
    }
}
