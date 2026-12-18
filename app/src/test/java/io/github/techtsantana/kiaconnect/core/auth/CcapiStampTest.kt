package io.github.techtsantana.kiaconnect.core.auth

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

/** CA4: vector sintético del plan de #6. */
class CcapiStampTest {

    @Test
    fun knownAnswer() {
        val stamp = CcapiStamp.compute(TestProfiles.synthetic, EPOCH_SECONDS)

        assertEquals(EXPECTED_STAMP, stamp)
        assertEquals(MESSAGE_BYTES, Base64.getDecoder().decode(stamp).size)
    }

    @Test
    fun truncatesToShorter() {
        val shortKey = TestProfiles.parse(
            TestProfiles.json(overrides = mapOf("stampKeyBase64" to JsonPrimitive(TestProfiles.STAMP_KEY_32))),
        )

        val stamp = CcapiStamp.compute(shortKey, EPOCH_SECONDS)

        assertEquals(32, Base64.getDecoder().decode(stamp).size)
        assertEquals(EXPECTED_STAMP_32, stamp)
    }

    private companion object {
        const val EPOCH_SECONDS = 1_700_000_000L
        const val MESSAGE_BYTES = 47

        // Mismo vector que el plan de #6 (clave «TEST» × 13).
        const val EXPECTED_STAMP =
            "ZHVjZGR1Y2R5dWNkZGhjZGR1fmRkdWN5ZHVjZGR1Y2RkdWNmbnRkZGR1Y2RkdWM="

        // Clave «TEST» × 8: los 32 primeros bytes del anterior.
        const val EXPECTED_STAMP_32 =
            "ZHVjZGR1Y2R5dWNkZGhjZGR1fmRkdWN5ZHVjZGR1Y2Q="
    }
}
