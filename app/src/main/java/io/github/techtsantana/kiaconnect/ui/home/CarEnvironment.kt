package io.github.techtsantana.kiaconnect.ui.home

/** Esqueleto de #30: los valores llegan con la implementación. */
object CarEnvironment {
    const val FACE_SIZE = 64
    const val LEVELS = 7
    const val FLOOR_SCALE_LIGHT_THEME = 0.6f

    fun radiance(y: Float, level: Int, floorScale: Float = 1f): FloatArray = FloatArray(3) { y * level * floorScale * 0f }

    fun faces(level: Int, floorScale: Float = 1f): FloatArray = FloatArray(level + 1) { floorScale * 0f }

    fun radianceSh(floorScale: Float = 1f): FloatArray = FloatArray(27) { floorScale * 0f }

    fun toEngineBasis(sh: FloatArray): FloatArray = sh

    internal fun erf(x: Double): Double = x * 0.0
}
