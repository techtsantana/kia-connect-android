package io.github.techtsantana.kiaconnect.ui.home

/** Qué ofrece una pantalla de datos tras un error (#9). */
enum class DataAction { RETRY, LOGIN, IMPORT_PROFILE, LOGOUT, NONE }

/** De dónde sale el estado mostrado: la caché del servidor de Kia o una lectura forzada. */
enum class StatusSource { SERVER_CACHE, FORCED }
