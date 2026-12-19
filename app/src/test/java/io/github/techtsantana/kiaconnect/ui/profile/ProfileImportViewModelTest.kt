package io.github.techtsantana.kiaconnect.ui.profile

import io.github.techtsantana.kiaconnect.core.auth.AuthError
import io.github.techtsantana.kiaconnect.core.auth.AuthResult
import io.github.techtsantana.kiaconnect.core.auth.ProfileField
import io.github.techtsantana.kiaconnect.core.auth.ProfileInvalidReason
import io.github.techtsantana.kiaconnect.core.auth.SigningProfileParser
import io.github.techtsantana.kiaconnect.ui.FakeAppGateway
import io.github.techtsantana.kiaconnect.ui.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/** CA11 y CA22: ProfileImportViewModel con FakeAppGateway. */
class ProfileImportViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val gateway = FakeAppGateway()
    private val vm = ProfileImportViewModel(gateway)

    @Test
    fun validIsDone() {
        vm.importFromFile(PROFILE)

        assertEquals(ImportPhase.Done, vm.phase.value)
        assertEquals(listOf(PROFILE), gateway.imported)
        assertFalse(vm.clipboardClearRequested.value)
    }

    @Test
    fun invalidMessageNamesFieldNotValue() {
        val error = AuthError.SigningProfileInvalid(ProfileInvalidReason.BAD_FORMAT, ProfileField.ONE_APP_CLIENT_ID)
        gateway.importResult = AuthResult.Failure(error)

        vm.importFromFile(PROFILE)

        val failed = vm.phase.value as ImportPhase.Failed
        assertEquals(error.userMessage, failed.message)
        assertTrue(failed.message.contains(ProfileField.ONE_APP_CLIENT_ID.name))
        assertFalse(failed.message.contains(SECRET_VALUE))
        assertFalse(failed.toString().contains(SECRET_VALUE))
    }

    @Test
    fun storageFailure() {
        gateway.importResult = AuthResult.Failure(AuthError.StorageUnavailable)

        vm.importFromFile(PROFILE)

        assertEquals(ImportPhase.Failed(AuthError.StorageUnavailable.userMessage), vm.phase.value)
    }

    @Test
    fun doubleImportIsOne() {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val slow = object : io.github.techtsantana.kiaconnect.ui.AppGateway by gateway {
            override suspend fun importSigningProfile(json: String): AuthResult<Unit> {
                gate.await()
                return gateway.importSigningProfile(json)
            }
        }
        val slowVm = ProfileImportViewModel(slow)

        slowVm.importFromFile(PROFILE)
        slowVm.importFromFile(PROFILE)
        slowVm.importFromClipboard(PROFILE)
        assertEquals(ImportPhase.Importing, slowVm.phase.value)
        gate.complete(Unit)

        assertEquals(1, gateway.count("importSigningProfile"))
        assertEquals(ImportPhase.Done, slowVm.phase.value)
    }

    @Test
    fun sourceProblemsHaveFixedMessages() {
        val expected = mapOf(
            SourceProblem.TOO_LARGE to ProfileImportViewModel.MESSAGE_TOO_LARGE,
            SourceProblem.NOT_TEXT to ProfileImportViewModel.MESSAGE_NOT_TEXT,
            SourceProblem.UNREADABLE to ProfileImportViewModel.MESSAGE_UNREADABLE,
            SourceProblem.EMPTY to ProfileImportViewModel.MESSAGE_EMPTY,
        )
        for ((problem, message) in expected) {
            vm.onSourceProblem(problem)
            assertEquals(ImportPhase.Failed(message), vm.phase.value)
        }
        assertEquals(4, expected.values.toSet().size)
        assertEquals(0, gateway.count("importSigningProfile"))
    }

    @Test
    fun phaseNeverHoldsJson() {
        val seen = mutableListOf(vm.phase.value.toString())
        vm.importFromFile(PROFILE)
        seen += vm.phase.value.toString()
        gateway.importResult = AuthResult.Failure(AuthError.SigningProfileInvalid(ProfileInvalidReason.NOT_JSON, null))
        vm.importFromClipboard(PROFILE)
        seen += vm.phase.value.toString()

        for (text in seen) assertFalse(text, text.contains(SECRET_VALUE))
    }

    @Test
    fun clipboardIsClearedOnEveryRead() {
        val cases = listOf<Pair<CharSequence?, Boolean>>(
            PROFILE to true,
            "{}" to true,
            "x".repeat(SigningProfileParser.MAX_CHARS + 1) to true,
            null to false,
            "" to false,
        )
        for ((text, expected) in cases) {
            val fake = FakeAppGateway()
            if (text == "{}") {
                fake.importResult =
                    AuthResult.Failure(AuthError.SigningProfileInvalid(ProfileInvalidReason.MISSING_FIELD, ProfileField.FORMAT))
            }
            val fresh = ProfileImportViewModel(fake)

            fresh.importFromClipboard(text)

            assertEquals("len=${text?.length}", expected, fresh.clipboardClearRequested.value)
        }
    }

    @Test
    fun tooLongClipboardIsNotConverted() {
        val tooLong = object : CharSequence {
            override val length: Int = SigningProfileParser.MAX_CHARS + 1

            override fun get(index: Int): Char = 'x'

            override fun subSequence(startIndex: Int, endIndex: Int): CharSequence {
                fail("subSequence no debe llamarse")
                return ""
            }

            override fun toString(): String {
                fail("toString no debe llamarse")
                return ""
            }
        }

        vm.importFromClipboard(tooLong)

        assertEquals(ImportPhase.Failed(ProfileImportViewModel.MESSAGE_TOO_LARGE), vm.phase.value)
        assertTrue(vm.clipboardClearRequested.value)
        assertEquals(0, gateway.count("importSigningProfile"))
    }

    @Test
    fun clipboardNotice() {
        assertNull(vm.clipboardNotice.value)
        vm.importFromClipboard(PROFILE)

        vm.onClipboardCleared(true)
        assertEquals(ClipboardNotice.CLEARED, vm.clipboardNotice.value)
        assertFalse(vm.clipboardClearRequested.value)

        vm.onClipboardCleared(false)
        assertEquals(ClipboardNotice.CLEAR_IT_YOURSELF, vm.clipboardNotice.value)
    }

    private companion object {
        const val SECRET_VALUE = "VALOR-DE-PRUEBA-NO-SECRETO"
        const val PROFILE = """{"campo": "$SECRET_VALUE"}"""
    }
}
