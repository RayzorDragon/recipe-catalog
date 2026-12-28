package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.SignInResult
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.github.rayzordragon.recipecatalog.testing.FakeNotificationRepository
import io.github.rayzordragon.recipecatalog.testing.FakePushNotifications
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class PushSyncTest {

    private val ada = AuthUser("ada", "Ada", null)
    private val push = FakePushNotifications(isAllowed = true)

    private fun TestScope.start(authService: FakeAuthService, notifications: FakeNotificationRepository) =
        backgroundScope.launch { PushSync(authService, notifications, push).run() }.also { runCurrent() }

    @Test
    fun run_signedInWantedAndAllowed_registersThePhone() = runTest {
        val notifications = FakeNotificationRepository("ada" to true)

        start(FakeAuthService(ada), notifications)

        assertEquals(listOf("ada phone-token"), notifications.requests)
    }

    @Test
    fun run_notDecidedOrNotAllowed_registersNothing() = runTest {
        val undecided = FakeNotificationRepository()
        val wanted = FakeNotificationRepository("ada" to true)

        start(FakeAuthService(ada), undecided)
        push.isAllowed = false
        start(FakeAuthService(ada), wanted)

        assertEquals(listOf("none"), undecided.requests)
        assertEquals(listOf("none"), wanted.requests)
    }

    @Test
    fun run_noToken_asksTheServerNothing() = runTest {
        val notifications = FakeNotificationRepository("ada" to true)
        push.currentToken = null

        start(FakeAuthService(ada), notifications)

        assertEquals(emptyList(), notifications.requests)
    }

    @Test
    fun run_userTurnsItOnThenOff_registersThenUnregisters() = runTest {
        val notifications = FakeNotificationRepository("ada" to false)
        start(FakeAuthService(ada), notifications)

        notifications.setRecipeUpdates("ada", true)
        runCurrent()
        notifications.setRecipeUpdates("ada", false)
        runCurrent()

        assertEquals(listOf("none", "ada phone-token", "none"), notifications.requests)
    }

    @Test
    fun run_userSignsOut_unregistersThePhone() = runTest {
        val authService = FakeAuthService(ada)
        val notifications = FakeNotificationRepository("ada" to true)
        start(authService, notifications)

        authService.signOut()
        runCurrent()

        assertEquals(listOf("ada phone-token", "none"), notifications.requests)
    }

    @Test
    fun run_someoneElseSignsIn_followsTheirChoice() = runTest {
        val authService = FakeAuthService(ada, result = { SignInResult.SignedIn(AuthUser("grace", "Grace", null)) })
        val notifications = FakeNotificationRepository("ada" to true, "grace" to true)
        start(authService, notifications)

        authService.signIn(AuthProvider.Google)
        runCurrent()

        assertEquals(listOf("ada phone-token", "grace phone-token"), notifications.requests)
    }

    @Test
    fun run_offlineAtSignOut_triesAgainUntilItWorks() = runTest {
        val notifications = FakeNotificationRepository().apply { error = DataError.Network }
        start(FakeAuthService(), notifications)
        advanceTimeBy(31_000)
        notifications.error = null

        advanceTimeBy(120_000)

        assertEquals(listOf("none", "none", "none"), notifications.requests)
    }

    @Test
    fun run_serverRefuses_waitsForTheNextRun() = runTest {
        val notifications = FakeNotificationRepository("ada" to true).apply { error = DataError.Unauthorized }
        start(FakeAuthService(ada), notifications)

        advanceTimeBy(120_000)

        assertEquals(listOf("ada phone-token"), notifications.requests)
    }
}
