package io.github.techtsantana.kiaconnect.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/** CA9 (GeoUri) de #9: formato fijo con `Locale.ROOT`, sin etiqueta, y rangos válidos. */
class GeoUriTest {

    @Test
    fun formatsWithRootLocale() {
        val original = Locale.getDefault()
        try {
            for (tag in listOf("es-ES", "de-DE", "ar-EG", "fr-FR")) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                assertEquals(tag, "geo:40.416800,-3.703800?q=40.416800,-3.703800", GeoUri.of(40.4168, -3.7038))
            }
        } finally {
            Locale.setDefault(original)
        }
        assertEquals("geo:90.000000,180.000000?q=90.000000,180.000000", GeoUri.of(90.0, 180.0))
        assertEquals("geo:-90.000000,-180.000000?q=-90.000000,-180.000000", GeoUri.of(-90.0, -180.0))
    }

    @Test
    fun rejectsInvalid() {
        val invalid = listOf(
            null to 1.0,
            1.0 to null,
            Double.NaN to 1.0,
            1.0 to Double.NaN,
            Double.POSITIVE_INFINITY to 1.0,
            1.0 to Double.NEGATIVE_INFINITY,
            90.0001 to 0.0,
            -90.0001 to 0.0,
            0.0 to 180.0001,
            0.0 to -180.0001,
        )
        for ((latitude, longitude) in invalid) {
            assertNull(GeoUri.of(latitude, longitude))
        }
    }
}
