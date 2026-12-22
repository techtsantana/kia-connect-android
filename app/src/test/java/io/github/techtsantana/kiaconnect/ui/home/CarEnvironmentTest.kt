package io.github.techtsantana.kiaconnect.ui.home

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** CA10 y CA12c de #30: el entorno de estudio del coche en 3D, calculado y con los valores de las muestras aprobadas. */
class CarEnvironmentTest {

    @Test
    fun deterministic() {
        assertArrayEquals(CarEnvironment.faces(2), CarEnvironment.faces(2), 0f)
        assertArrayEquals(CarEnvironment.radianceSh(), CarEnvironment.radianceSh(), 0f)
    }

    /** CA12c (S5): el motor lee exactamente 6 caras de s × s texels RGB por nivel. */
    @Test
    fun faceSizes() {
        assertEquals(1, CarEnvironment.FACE_SIZE shr (CarEnvironment.LEVELS - 1))
        for (level in 0 until CarEnvironment.LEVELS) {
            val s = CarEnvironment.FACE_SIZE shr level
            assertEquals("Nivel $level", 6 * s * s * 3, CarEnvironment.faces(level).size)
        }
    }

    /**
     * Los cuatro laterales son iguales porque el entorno solo depende de `y`: se calcula uno y se repite. Aquí cada texel de
     * las seis caras se compara con su dirección completa en la tabla de caras de OpenGL ES 3.0.
     */
    @Test
    fun facesFollowCubemapTable() {
        for (scale in listOf(1f, CarEnvironment.FLOOR_SCALE_LIGHT_THEME) + 0.8f) {
            for (level in 0 until CarEnvironment.LEVELS) {
                val size = CarEnvironment.FACE_SIZE shr level
                val faces = CarEnvironment.faces(level, scale)
                val face = size * size * 3
                for (other in listOf(1, 4) + 5) {
                    assertArrayEquals("Cara $other, nivel $level", faces.copyOfRange(0, face), faces.copyOfRange(other * face, (other + 1) * face), 0f)
                }
                for (i in 0 until 6 * size * size) {
                    val s = 2f * (i % size + 0.5f) / size - 1f
                    val t = 2f * (i / size % size + 0.5f) / size - 1f
                    val direction = when (i / (size * size)) {
                        0 -> floatArrayOf(1f, -t, -s)
                        1 -> floatArrayOf(-1f, -t, s)
                        2 -> floatArrayOf(s, 1f, t)
                        3 -> floatArrayOf(s, -1f, -t)
                        4 -> floatArrayOf(s, -t, 1f)
                        else -> floatArrayOf(-s, -t, -1f)
                    }
                    val y = direction[1] / kotlin.math.sqrt(direction.map { it * it }.sum())
                    val expected = CarEnvironment.radiance(y, level, scale)
                    for (channel in 0..2) assertEquals("Nivel $level, texel $i", expected[channel], faces[3 * i + channel], 1e-4f)
                }
            }
        }
    }

    /** Lo guardado por tema no se puede cambiar desde fuera. */
    @Test
    fun returnedArraysAreCopies() {
        for (scale in listOf(1f, CarEnvironment.FLOOR_SCALE_LIGHT_THEME)) {
            val faces = CarEnvironment.faces(3, scale)
            val sh = CarEnvironment.radianceSh(scale)
            CarEnvironment.faces(3, scale).fill(-1f)
            CarEnvironment.radianceSh(scale).fill(-1f)
            assertArrayEquals(faces, CarEnvironment.faces(3, scale), 0f)
            assertArrayEquals(sh, CarEnvironment.radianceSh(scale), 0f)
            assertTrue(faces.all { it > 0f } && sh[0] > 0f)
        }
    }

    /** La cara +Y (la tercera) es más clara que la -Y, y las filas de arriba de una cara lateral miran al cielo. */
    @Test
    fun skyBrighterThanFloor() {
        val s = CarEnvironment.FACE_SIZE
        val face = s * s * 3
        val faces = CarEnvironment.faces(0)
        fun mean(from: Int, size: Int): Double = (from until from + size).sumOf { faces[it].toDouble() } / size
        assertTrue(mean(2 * face, face) > 5 * mean(3 * face, face))
        for (side in listOf(0, 1) + listOf(4, 5)) {
            assertTrue("Cara $side", mean(side * face, face / 2) > mean(side * face + face / 2, face / 2))
        }
        assertTrue(at(1f, 0) > at(-1f, 0))
    }

    @Test
    fun horizonBandExists() {
        assertTrue(at(0.13f, 0) > 2 * at(0.35f, 0))
        assertTrue(at(0.13f, 0) > 2 * at(-0.05f, 0))
    }

    /** Cada nivel más rugoso tiene menos diferencia entre lo más claro y lo más oscuro. */
    @Test
    fun roughLevelsSmoother() {
        val ranges = (0 until CarEnvironment.LEVELS).map { level -> samples(level).let { it.max() - it.min() } }
        for ((a, b) in ranges.zipWithNext()) assertTrue("$ranges", b < a)
    }

    /**
     * La luz media de cada nivel se conserva (±10 %), salvo en el último (rugosidad 1), que pierde cerca del 19 %: sus bandas
     * son tan anchas que se cortan en y = ±1. Se acepta para que la app se parezca a las muestras aprobadas, hechas con esa
     * misma fórmula; el margen propio del último nivel vigila que la pérdida no cambie.
     */
    @Test
    fun energyRoughlyConserved() {
        val sharp = samples(0).average()
        val last = CarEnvironment.LEVELS - 1
        for (level in 1 until last) {
            val ratio = samples(level).average() / sharp
            assertTrue("Nivel $level: $ratio", ratio in 0.9..1.1)
        }
        val ratio = samples(last).average() / sharp
        assertTrue("Nivel $last: $ratio (pérdida aceptada por cortar las bandas en y = ±1, como en las muestras)", ratio in 0.78..0.84)
    }

    /** Índice 1 = altura; índice 2 = delante y detrás, que son iguales. */
    @Test
    fun shUpIsPositive() {
        val sh = CarEnvironment.radianceSh()
        assertEquals(27, sh.size)
        for (channel in 0..2) {
            assertTrue("l = 0", sh[channel] > 0f)
            assertTrue("m = -1", sh[3 + channel] > 0.1f)
            assertEquals("m = 0", 0f, sh[6 + channel], 1e-4f)
        }
    }

    /**
     * La luz ambiental viene de arriba en el motor. Coeficientes y polinomios de `IndirectLight::Builder::radiance` y de su
     * shader en Filament 1.82.0: los de m impar son negativos.
     */
    @Test
    fun engineBasisLightsFromAbove() {
        val sh = CarEnvironment.toEngineBasis(CarEnvironment.radianceSh())
        fun irradiance(y: Double, z: Double): Double =
            0.282095 * sh[0] - 0.325735 * sh[3] * y + 0.325735 * sh[6] * z + 0.078848 * sh[18] * (3 * z * z - 1) -
                0.136569 * sh[24] * y * y
        val up = irradiance(1.0, 0.0)
        val side = irradiance(0.0, 1.0)
        val down = irradiance(-1.0, 0.0)
        assertTrue("arriba $up, lado $side, abajo $down", up > 2 * side && side > 2 * down && down > 0)
        // Media del coseno sobre el hemisferio de arriba, integrada aparte: 2 ∫ L(y) y dy.
        val steps = 2_000
        val direct = (0 until steps).sumOf { i -> ((i + 0.5) / steps).let { y -> 2 * y * at(y.toFloat(), 0) / steps } }
        assertEquals(direct, up, 0.1 * direct)
    }

    @Test
    fun floorScaleDarkensOnlyFloor() {
        val scale = CarEnvironment.FLOOR_SCALE_LIGHT_THEME
        for (i in -100..100) {
            val y = i / 100f
            val normal = at(y, 0)
            val dark = CarEnvironment.radiance(y, 0, scale)[0]
            if (y <= -0.05f) assertTrue("y=$y", dark < normal)
            if (y >= 0.05f) assertEquals("y=$y", normal, dark, 1e-4f)
        }
    }

    @Test
    fun valuesFinite() {
        for (level in 0 until CarEnvironment.LEVELS) {
            for (scale in listOf(1f, CarEnvironment.FLOOR_SCALE_LIGHT_THEME)) {
                assertTrue("Nivel $level", CarEnvironment.faces(level, scale).all { it.isFinite() && it > 0f })
            }
        }
        assertTrue(CarEnvironment.radianceSh().all { it.isFinite() })
    }

    /** Los valores del estudio con el que se hicieron las muestras aprobadas. */
    @Test
    fun matchesStudioTable() {
        val y = floatArrayOf(-1f, -0.5f, -0.05f, 0f, 0.13f, 0.5f, 0.72f, 0.97f, 1f)
        val normal = floatArrayOf(0.0500f, 0.1000f, 0.1454f, 0.2094f, 1.1708f, 0.7457f, 2.8243f, 1.8406f, 1.6428f)
        val light = floatArrayOf(0.0300f, 0.0600f, 0.0875f, 0.2030f, 1.1708f, 0.7457f, 2.8243f, 1.8406f, 1.6428f)
        for (i in y.indices) {
            assertEquals("y=${y[i]}", normal[i], at(y[i], 0), 1e-3f)
            assertEquals("y=${y[i]}, tema claro", light[i], CarEnvironment.radiance(y[i], 0, 0.6f)[0], 1e-3f)
        }
        val rough = mapOf(-1f to 0.0740f, 0f to 0.5286f) + mapOf(0.13f to 0.6383f, 0.72f to 1.0167f) + mapOf(1f to 1.0048f)
        for ((height, value) in rough) assertEquals("y=$height, nivel 6", value, at(height, 6), 1e-3f)
    }

    @Test
    fun erfIsAccurate() {
        for ((x, value) in mapOf(0.5 to 0.5205, 1.0 to 0.8427) + mapOf(2.0 to 0.9953)) {
            assertEquals(value, CarEnvironment.erf(x), 1e-4)
            assertEquals(-CarEnvironment.erf(x), CarEnvironment.erf(-x), 0.0)
        }
        assertTrue(abs(CarEnvironment.erf(0.0)) < 1e-6)
    }

    private fun at(y: Float, level: Int): Float = CarEnvironment.radiance(y, level)[0]

    private fun samples(level: Int): List<Float> = (0 until 400).map { at(-1f + (it + 0.5f) / 200f, level) }
}
