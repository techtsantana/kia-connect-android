package io.github.techtsantana.kiaconnect.ui

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** Dueño del ViewModelStore de UNA visita a una ruta (#8, S1). [generation] crece con cada visita. */
class RouteStoreOwner internal constructor(val generation: Long) : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

/**
 * Un store por visita (#8, S1): cambiar de ruta vacía el anterior (`onCleared` de sus ViewModel y `viewModelScope`
 * cancelado), así que nada de una pantalla (la lista de vehículos, el estado del login) sobrevive a salir de ella ni a
 * «Cerrar sesión». La misma ruta (un `refresh()` o un giro del móvil) conserva el dueño. Vive en `AppViewModel`; se usa
 * desde el hilo principal.
 */
class RouteScopes {
    private var currentRoute: AppRoute? = null
    private var currentOwner: RouteStoreOwner? = null
    private var lastGeneration = 0L

    /** El dueño de [route]. Si [route] es igual (==) a la última, el mismo; si no, vacía el anterior y crea otro. */
    fun ownerFor(route: AppRoute): RouteStoreOwner {
        val owner = currentOwner
        if (owner != null && currentRoute == route) return owner
        owner?.viewModelStore?.clear()
        lastGeneration++
        val created = RouteStoreOwner(lastGeneration)
        currentRoute = route
        currentOwner = created
        return created
    }

    /** Vacía el actual y no deja ninguno (AppViewModel.onCleared). */
    fun clearAll() {
        currentOwner?.viewModelStore?.clear()
        currentOwner = null
        currentRoute = null
    }
}
