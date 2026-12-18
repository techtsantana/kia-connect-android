package io.github.techtsantana.kiaconnect

import android.app.Application

/** Application de la app: dueña del [AppContainer] (una instancia por proceso). */
class KiaConnectApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
