package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.UserRepository
import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.SignInResult
import io.github.rayzordragon.recipecatalog.testing.FakeAppLanguage
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class PreferredLanguageSyncTest {

    private class FakeUserRepository(var error: DataError? = null) : UserRepository {
        val saves = mutableListOf<Pair<String, String>>()

        override suspend fun savePreferredLanguage(userId: String, languageTag: String) {
            saves += userId to languageTag
            error?.let { throw DataException(it) }
        }
    }

    private val ada = AuthUser("ada", "Ada", null)
    private val users = FakeUserRepository()

    private fun TestScope.start(authService: FakeAuthService, language: FakeAppLanguage) =
        backgroundScope.launch { PreferredLanguageSync(authService, language, users).run() }.also { runCurrent() }

    @Test
    fun run_signedInWithAChosenLanguage_savesIt() = runTest {
        start(FakeAuthService(ada), FakeAppLanguage(chosen = "es"))

        assertEquals(listOf("ada" to "es"), users.saves)
    }

    @Test
    fun run_languageNeverChosen_savesThePhonesLanguage() = runTest {
        start(FakeAuthService(ada), FakeAppLanguage(phoneLanguage = "fr-CA-u-fw-mon"))

        assertEquals(listOf("ada" to "fr-CA"), users.saves)
    }

    @Test
    fun run_signedOut_savesNothing() = runTest {
        start(FakeAuthService(), FakeAppLanguage(chosen = "es"))

        assertEquals(emptyList(), users.saves)
    }

    @Test
    fun run_userSignsInLater_savesTheirLanguage() = runTest {
        val authService = FakeAuthService(result = { SignInResult.SignedIn(ada) })
        start(authService, FakeAppLanguage(chosen = "es"))

        authService.signIn(AuthProvider.Google)
        runCurrent()

        assertEquals(listOf("ada" to "es"), users.saves)
    }

    @Test
    fun run_againAfterTheLanguageChanged_savesTheNewOne() = runTest {
        val authService = FakeAuthService(ada)
        val language = FakeAppLanguage(chosen = "es")
        start(authService, language).cancelAndJoin()
        language.choose("en")

        start(authService, language)

        assertEquals(listOf("ada" to "es", "ada" to "en"), users.saves)
    }

    @Test
    fun run_saveFails_stillSavesForTheNextSignIn() = runTest {
        val authService = FakeAuthService(ada, result = { SignInResult.SignedIn(ada) })
        users.error = DataError.Network
        start(authService, FakeAppLanguage(chosen = "es"))

        authService.signOut()
        runCurrent()
        authService.signIn(AuthProvider.Google)
        runCurrent()

        assertEquals(listOf("ada" to "es", "ada" to "es"), users.saves)
    }

    @Test
    fun run_cancelled_stopsObservingTheUser() = runTest {
        val authService = FakeAuthService(ada)
        val job = start(authService, FakeAppLanguage())

        job.cancelAndJoin()

        assertEquals(0, authService.observerCount)
    }
}
