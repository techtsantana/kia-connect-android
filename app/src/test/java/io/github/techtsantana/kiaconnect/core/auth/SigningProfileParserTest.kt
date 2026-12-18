package io.github.techtsantana.kiaconnect.core.auth

import io.github.techtsantana.kiaconnect.core.api.Fixtures
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA1 y CA2 del plan de #6. */
class SigningProfileParserTest {

    @Test
    fun syntheticFixtureIsValid() {
        val result = SigningProfileParser.parse(Fixtures.read("signing_profile_synthetic.json"))

        assertTrue("se esperaba Valid", result is ProfileParseResult.Valid)
        val profile = (result as ProfileParseResult.Valid).profile
        assertEquals("00000000-0000-0000-0000-000000000001", profile.oneAppClientId)
        assertEquals("https://test.invalid/redirect", profile.oneAppRedirectUri)
        assertEquals("test.package.eu", profile.cciPackageId)
        assertEquals("TestEU", profile.cciClientName)
        assertEquals("9.9.9", profile.cciClientVersion)
        assertEquals("android", profile.cciClientOsCode)
        assertEquals("99", profile.cciClientOsVersion)
        assertEquals("TEST-MODEL", profile.cciDeviceModel)
        assertEquals("TEST_PROVIDER", profile.cciNotificationProvider)
        assertEquals("TEST-cci-agent/1", profile.cciUserAgent)
        assertEquals("TEST-idp-agent/1", profile.idpUserAgent)
        assertEquals("TEST-ccapi-agent/1", profile.ccapiUserAgent)
        assertEquals("TESTsecret01", profile.fingerprintSecret)
        assertEquals("TESTpiece002", profile.fingerprintPiece)
        assertEquals("TESTsuffix3", profile.fingerprintSuffix)
        assertEquals("00000000-0000-0000-0000-000000000003", profile.ccspServiceId)
        assertEquals("00000000-0000-0000-0000-000000000002", profile.ccspApplicationId)
        assertArrayEquals("TEST".repeat(13).toByteArray(Charsets.US_ASCII), profile.stampKey)
        assertEquals("TEST", profile.pushType)
    }

    @Test
    fun codeProfileMatchesFixture() {
        val fromFixture = TestProfiles.parse(Fixtures.read("signing_profile_synthetic.json"))
        val fromCode = TestProfiles.synthetic

        assertEquals(fromFixture.cciPackageId, fromCode.cciPackageId)
        assertArrayEquals(fromFixture.stampKey, fromCode.stampKey)
    }

    @Test
    fun missingFieldIsReported() {
        for (field in ProfileField.entries) {
            val result = SigningProfileParser.parse(TestProfiles.json(remove = setOf(field.jsonKey)))

            assertEquals(field.name, ProfileParseResult.Invalid(ProfileInvalidReason.MISSING_FIELD, field), result)
        }
    }

    @Test
    fun badFormatIsReported() {
        val bad: Map<ProfileField, List<JsonElement>> = mapOf(
            ProfileField.FORMAT to listOf(JsonPrimitive("otro-formato"), JsonPrimitive(1)),
            ProfileField.VERSION to listOf(JsonPrimitive("1"), JsonPrimitive(1.5), JsonNull),
            ProfileField.ONE_APP_CLIENT_ID to listOf(JsonPrimitive("no-es-un-uuid"), JsonPrimitive(7)),
            ProfileField.ONE_APP_REDIRECT_URI to listOf(
                JsonPrimitive("http://test.invalid/redirect"),
                JsonPrimitive("https://test.invalid/" + "a".repeat(200)),
                JsonPrimitive("https://test.invalid/a b"),
            ),
            ProfileField.CCI_PACKAGE_ID to listOf(JsonPrimitive("Test.Package"), JsonPrimitive("sinpunto")),
            ProfileField.CCI_CLIENT_NAME to listOf(JsonPrimitive("T"), JsonPrimitive("Test EU")),
            ProfileField.CCI_CLIENT_VERSION to listOf(JsonPrimitive("9"), JsonPrimitive("9.x")),
            ProfileField.CCI_CLIENT_OS_CODE to listOf(JsonPrimitive("Android"), JsonPrimitive("a")),
            ProfileField.CCI_CLIENT_OS_VERSION to listOf(JsonPrimitive(".9"), JsonPrimitive("9a")),
            ProfileField.CCI_DEVICE_MODEL to listOf(JsonPrimitive(""), JsonPrimitive("TEST/MODEL")),
            ProfileField.CCI_NOTIFICATION_PROVIDER to listOf(JsonPrimitive("test"), JsonPrimitive("T")),
            ProfileField.CCI_USER_AGENT to listOf(JsonPrimitive(""), JsonPrimitive("TEST\nagent")),
            ProfileField.IDP_USER_AGENT to listOf(JsonPrimitive("TEST-agent-ñ"), JsonPrimitive("x".repeat(201))),
            ProfileField.CCAPI_USER_AGENT to listOf(JsonPrimitive("TEST\tagent")),
            ProfileField.FINGERPRINT_SECRET to listOf(JsonPrimitive("TEST"), JsonPrimitive("TEST-secret")),
            ProfileField.FINGERPRINT_PIECE to listOf(JsonPrimitive("TEST" + "x".repeat(29))),
            ProfileField.FINGERPRINT_SUFFIX to listOf(JsonPrimitive(12345678)),
            ProfileField.CCSP_SERVICE_ID to listOf(JsonPrimitive("00000000-0000-0000-0000-00000000000")),
            ProfileField.CCSP_APPLICATION_ID to listOf(JsonPrimitive("00000000000000000000000000000002")),
            ProfileField.STAMP_KEY_BASE64 to listOf(
                JsonPrimitive("VEVTVA=="),
                JsonPrimitive(TestProfiles.STAMP_KEY_52.dropLast(2)),
                JsonPrimitive("VEVTV" + "!".repeat(43)),
                // 132 bytes: más de 128.
                JsonPrimitive("VEVT".repeat(44)),
            ),
            ProfileField.PUSH_TYPE to listOf(JsonPrimitive("test"), JsonPrimitive("T")),
        )
        assertEquals(ProfileField.entries.toSet(), bad.keys)

        for ((field, values) in bad) {
            for ((index, value) in values.withIndex()) {
                val result = SigningProfileParser.parse(TestProfiles.json(overrides = mapOf(field.jsonKey to value)))

                assertEquals("${field.name} n.º $index", ProfileParseResult.Invalid(ProfileInvalidReason.BAD_FORMAT, field), result)
            }
        }
    }

    @Test
    fun unknownFieldIsRejected() {
        val result = SigningProfileParser.parse(TestProfiles.json(overrides = mapOf("campoNuevo" to JsonPrimitive("x"))))

        assertEquals(ProfileParseResult.Invalid(ProfileInvalidReason.UNKNOWN_FIELD, null), result)
    }

    @Test
    fun oversizedIsRejected() {
        val big = TestProfiles.json() + " ".repeat(SigningProfileParser.MAX_CHARS)

        assertEquals(ProfileParseResult.Invalid(ProfileInvalidReason.TOO_LARGE, null), SigningProfileParser.parse(big))
    }

    @Test
    fun notJsonAndNotObject() {
        assertEquals(ProfileParseResult.Invalid(ProfileInvalidReason.NOT_JSON, null), SigningProfileParser.parse("{"))
        assertEquals(ProfileParseResult.Invalid(ProfileInvalidReason.NOT_AN_OBJECT, null), SigningProfileParser.parse("[]"))
        // El lector de árbol de kotlinx acepta literales sin comillas: «x» es un primitivo, no un error de JSON.
        assertEquals(ProfileParseResult.Invalid(ProfileInvalidReason.NOT_AN_OBJECT, null), SigningProfileParser.parse("x"))
    }

    @Test
    fun wrongVersion() {
        val result = SigningProfileParser.parse(TestProfiles.json(overrides = mapOf("version" to JsonPrimitive(2))))

        assertEquals(ProfileParseResult.Invalid(ProfileInvalidReason.BAD_FORMAT, ProfileField.VERSION), result)
    }

    @Test
    fun toStringIsRedacted() {
        val marker = "MARCADORSECRETO1"
        val withMarker = SigningProfileParser.parse(
            TestProfiles.json(overrides = mapOf("fingerprintSecret" to JsonPrimitive(marker))),
        )
        assertTrue(withMarker is ProfileParseResult.Valid)
        assertFalse(withMarker.toString().contains(marker))
        assertFalse((withMarker as ProfileParseResult.Valid).profile.toString().contains(marker))

        val invalid = SigningProfileParser.parse(TestProfiles.json(overrides = mapOf("pushType" to JsonPrimitive(marker))))
        assertTrue(invalid is ProfileParseResult.Invalid)
        assertFalse(invalid.toString().contains(marker))

        val unknown = SigningProfileParser.parse(TestProfiles.json(overrides = mapOf(marker to JsonPrimitive("x"))))
        assertFalse(unknown.toString().contains(marker))
    }
}
