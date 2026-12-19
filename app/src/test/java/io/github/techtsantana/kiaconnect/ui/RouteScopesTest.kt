package io.github.techtsantana.kiaconnect.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** CA21 (S1): un ViewModelStore por visita a una ruta. */
class RouteScopesTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val scopes = RouteScopes()

    @Test
    fun sameRouteSameOwner() {
        val first = scopes.ownerFor(AppRoute.SelectVehicle)
        val probe = probeIn(first)

        val again = scopes.ownerFor(AppRoute.SelectVehicle)

        assertSame(first, again)
        assertSame(probe, probeIn(again))
        assertFalse(probe.cleared)
    }

    @Test
    fun newRouteClearsPrevious() {
        val first = scopes.ownerFor(AppRoute.Login(LoginReason.SIGN_IN))
        val probe = probeIn(first)

        val second = scopes.ownerFor(AppRoute.SelectVehicle)

        assertTrue(probe.cleared)
        assertNotSame(first, second)
        assertNotSame(probe, probeIn(second))
    }

    @Test
    fun clearAllClearsCurrent() {
        val owner = scopes.ownerFor(AppRoute.Unreadable)
        val probe = probeIn(owner)

        scopes.clearAll()

        assertTrue(probe.cleared)
        assertNotSame(owner, scopes.ownerFor(AppRoute.Unreadable))
    }

    @Test
    fun generationGrows() {
        val a = scopes.ownerFor(AppRoute.Loading)
        val b = scopes.ownerFor(AppRoute.Unreadable)
        val c = scopes.ownerFor(AppRoute.Loading)

        assertEquals(a.generation + 1, b.generation)
        assertEquals(b.generation + 1, c.generation)
    }

    /** ViewModel de prueba que anota su onCleared. */
    class ProbeViewModel : ViewModel() {
        var cleared = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }

    companion object {
        fun probeIn(owner: RouteStoreOwner): ProbeViewModel =
            ViewModelProvider.create(owner, viewModelFactory { initializer { ProbeViewModel() } })[ProbeViewModel::class]
    }
}
