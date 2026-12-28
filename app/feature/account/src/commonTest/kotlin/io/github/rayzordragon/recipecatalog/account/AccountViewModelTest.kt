package io.github.rayzordragon.recipecatalog.account

import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.github.rayzordragon.recipecatalog.testing.FakeNotificationRepository
import io.github.rayzordragon.recipecatalog.testing.FakeUserRepository
import io.github.rayzordragon.recipecatalog.platform.SignInResult
import io.github.rayzordragon.recipecatalog.platform.TEST_ACCOUNTS
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val users = FakeUserRepository()
    private val ada = AuthUser(id = "ada", name = "Ada Lovelace", email = "ada@example.com")

    /** Everyone has decided about notifications, except in the tests about them. */
    private val notifications = FakeNotificationRepository(ada.id to false, TEST_ACCOUNTS[1].email to false)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_alreadySignedIn_showsUser() {
        val authService = FakeAuthService(user = ada)

        val viewModel = AccountViewModel(authService, users, notifications)

        assertEquals(AccountUiState(user = ada, displayName = DisplayNameUiState(loading = true)), viewModel.uiState.value)
    }

    @Test
    fun signIn_providerSucceeds_showsUser() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { SignInResult.SignedIn(ada) }), users, notifications)

        viewModel.signIn(AuthProvider.Google)

        assertEquals(AccountUiState(busy = true), viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(AccountUiState(user = ada), viewModel.uiState.value)
    }

    @Test
    fun signIn_apple_asksForApple() = runTest(dispatcher) {
        val authService = FakeAuthService(result = { SignInResult.SignedIn(ada) })
        val viewModel = AccountViewModel(authService, users, notifications)

        viewModel.signIn(AuthProvider.Apple)

        advanceUntilIdle()
        assertEquals(listOf(AuthProvider.Apple), authService.signIns)
    }

    @Test
    fun signIn_userCancels_returnsToSignedOutWithNoError() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { SignInResult.Cancelled }), users, notifications)

        viewModel.signIn(AuthProvider.Apple)

        advanceUntilIdle()
        assertEquals(AccountUiState(), viewModel.uiState.value)
    }

    @Test
    fun signIn_offline_showsNoConnectionError() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { SignInResult.NoConnection }), users, notifications)

        viewModel.signIn(AuthProvider.Google)

        advanceUntilIdle()
        assertEquals(AccountUiState(error = SignInError.NoConnection), viewModel.uiState.value)
    }

    @Test
    fun signIn_providerFails_showsFailedError() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { SignInResult.Failed }), users, notifications)

        viewModel.signIn(AuthProvider.Google)

        advanceUntilIdle()
        assertEquals(AccountUiState(error = SignInError.Failed), viewModel.uiState.value)
    }

    @Test
    fun signIn_serviceThrows_showsFailedError() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { error("SDK bug") }), users, notifications)

        viewModel.signIn(AuthProvider.Google)

        advanceUntilIdle()
        assertEquals(AccountUiState(error = SignInError.Failed), viewModel.uiState.value)
    }

    @Test
    fun signIn_afterError_clearsErrorWhileTrying() = runTest(dispatcher) {
        val authService = FakeAuthService(result = { SignInResult.Failed })
        val viewModel = AccountViewModel(authService, users, notifications)
        viewModel.signIn(AuthProvider.Google)
        advanceUntilIdle()
        authService.result = { SignInResult.SignedIn(ada) }

        viewModel.signIn(AuthProvider.Google)

        assertEquals(AccountUiState(busy = true), viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(AccountUiState(user = ada), viewModel.uiState.value)
    }

    @Test
    fun signIn_whileSigningIn_isIgnored() = runTest(dispatcher) {
        val answer = CompletableDeferred<SignInResult>()
        val authService = FakeAuthService(result = { answer.await() })
        val viewModel = AccountViewModel(authService, users, notifications)
        viewModel.signIn(AuthProvider.Google)
        advanceUntilIdle()

        viewModel.signIn(AuthProvider.Apple)

        answer.complete(SignInResult.SignedIn(ada))
        advanceUntilIdle()
        assertEquals(listOf(AuthProvider.Google), authService.signIns)
    }

    @Test
    fun signOut_signedIn_clearsUserAndSignsOutOfService() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada)
        val viewModel = AccountViewModel(authService, users, notifications)

        viewModel.signOut()

        advanceUntilIdle()
        assertEquals(AccountUiState(), viewModel.uiState.value)
        assertEquals(1, authService.signOuts)
    }

    @Test
    fun init_signedIn_checksTheSessionOnce() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada)

        AccountViewModel(authService, users, notifications)

        advanceUntilIdle()
        assertEquals(1, authService.refreshes)
    }

    @Test
    fun init_accountEndedSinceLastLaunch_showsSignedOutWithoutError() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada, refresh = { endSession() })

        val viewModel = AccountViewModel(authService, users, notifications)

        advanceUntilIdle()
        assertEquals(AccountUiState(), viewModel.uiState.value)
    }

    @Test
    fun init_sessionCheckThrows_keepsUser() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada, refresh = { error("Firebase unreachable") })

        val viewModel = AccountViewModel(authService, users, notifications)

        advanceUntilIdle()
        assertEquals(AccountUiState(user = ada), viewModel.uiState.value)
    }

    @Test
    fun sessionEnds_whileScreenOpen_showsSignedOut() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada)
        val viewModel = AccountViewModel(authService, users, notifications)
        advanceUntilIdle()

        authService.endSession()

        assertEquals(AccountUiState(), viewModel.uiState.value)
    }

    @Test
    fun sessionEnds_duringSignIn_leavesStateToTheSignIn() = runTest(dispatcher) {
        val answer = CompletableDeferred<SignInResult>()
        val authService = FakeAuthService(user = ada, result = { answer.await() })
        val viewModel = AccountViewModel(authService, users, notifications)
        viewModel.signIn(AuthProvider.Apple)
        advanceUntilIdle()

        authService.endSession()

        assertEquals(AccountUiState(user = ada, busy = true), viewModel.uiState.value)
    }

    @Test
    fun clear_viewModelCleared_stopsObserving() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada)
        val store = ViewModelStore()
        store.put("account", AccountViewModel(authService, users, notifications))

        store.clear()

        assertEquals(0, authService.observerCount)
    }

    @Test
    fun init_emulatorOffersTestAccounts_showsThem() {
        val authService = FakeAuthService().apply { testAccounts = TEST_ACCOUNTS }

        val viewModel = AccountViewModel(authService, users, notifications)

        assertEquals(TEST_ACCOUNTS, viewModel.uiState.value.testAccounts)
    }

    @Test
    fun signInWithTestAccount_succeeds_showsThatAccountAndKeepsTheList() = runTest(dispatcher) {
        val authService = FakeAuthService().apply { testAccounts = TEST_ACCOUNTS }
        val viewModel = AccountViewModel(authService, users, notifications)

        viewModel.signInWithTestAccount(TEST_ACCOUNTS[1])
        advanceUntilIdle()

        assertEquals(listOf(TEST_ACCOUNTS[1]), authService.testSignIns)
        assertEquals(
            AccountUiState(user = AuthUser("test-cook-2@example.com", "Test cook 2", "test-cook-2@example.com"), testAccounts = TEST_ACCOUNTS),
            viewModel.uiState.value,
        )
    }

    @Test
    fun signOut_withTestAccounts_offersThemAgain() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada).apply { testAccounts = TEST_ACCOUNTS }
        val viewModel = AccountViewModel(authService, users, notifications)

        viewModel.signOut()
        advanceUntilIdle()

        assertEquals(AccountUiState(testAccounts = TEST_ACCOUNTS), viewModel.uiState.value)
    }

    // The display name (RC-129).

    /** A ViewModel for Ada, whose display name is [saved], once that has loaded. */
    private fun TestScope.signedInWith(saved: String?, authService: FakeAuthService = FakeAuthService(user = ada)): AccountViewModel {
        users.displayName = saved
        return AccountViewModel(authService, users, notifications).also { advanceUntilIdle() }
    }

    private val AccountViewModel.name get() = uiState.value.displayName

    @Test
    fun init_nameAlreadySet_showsItInTheField() = runTest(dispatcher) {
        val viewModel = signedInWith("Chef Ada")

        assertEquals(DisplayNameUiState(text = "Chef Ada", saved = "Chef Ada"), viewModel.name)
    }

    @Test
    fun init_signedOut_asksForNoName() = runTest(dispatcher) {
        AccountViewModel(FakeAuthService(), users, notifications)

        advanceUntilIdle()
        assertEquals(0, users.nameLoads)
    }

    @Test
    fun init_nameCannotLoad_showsWhy() = runTest(dispatcher) {
        users.error = DataError.Network

        val viewModel = signedInWith("Chef Ada")

        assertEquals(DisplayNameUiState(loadError = DataError.Network), viewModel.name)
    }

    @Test
    fun loadDisplayName_afterAFailure_showsTheName() = runTest(dispatcher) {
        users.error = DataError.Network
        val viewModel = signedInWith("Chef Ada")
        users.error = null

        viewModel.loadDisplayName()

        advanceUntilIdle()
        assertEquals(DisplayNameUiState(text = "Chef Ada", saved = "Chef Ada"), viewModel.name)
    }

    @Test
    fun saveDisplayName_valid_storesItAndSaysSo() = runTest(dispatcher) {
        val viewModel = signedInWith(null)
        viewModel.changeDisplayName(" Chef Ada ")

        viewModel.saveDisplayName()

        assertEquals(true, viewModel.name.saving)
        advanceUntilIdle()
        assertEquals(DisplayNameUiState("Chef Ada", saved = "Chef Ada", notice = DisplayNameNotice.Saved), viewModel.name)
        assertEquals("Chef Ada", users.displayName)
    }

    @Test
    fun saveDisplayName_invalidNames_sayWhyAndSendNothing() = runTest(dispatcher) {
        val viewModel = signedInWith("Chef Ada")

        val codes = listOf("  ", "a".repeat(51), "Ada\u202E").map {
            viewModel.changeDisplayName(it)
            viewModel.saveDisplayName()
            advanceUntilIdle()
            viewModel.name.fieldError?.code
        }

        assertEquals(listOf("DISPLAY_NAME_REQUIRED", "DISPLAY_NAME_TOO_LONG", "INVALID_DISPLAY_NAME"), codes)
        assertEquals(emptyList(), users.nameSaves)
    }

    @Test
    fun saveDisplayName_serverRejectsIt_showsItsErrorOnTheField() = runTest(dispatcher) {
        val problem = FieldError("displayName", "Not that one", "ADDED_LATER")
        val viewModel = signedInWith(null)
        viewModel.changeDisplayName("Ada")
        users.error = DataError.Invalid(listOf(problem))

        viewModel.saveDisplayName()

        advanceUntilIdle()
        assertEquals(DisplayNameUiState(text = "Ada", fieldError = problem), viewModel.name)
    }

    @Test
    fun saveDisplayName_offline_keepsTheTextAndShowsWhy() = runTest(dispatcher) {
        val viewModel = signedInWith("Old")
        viewModel.changeDisplayName("New")
        users.error = DataError.Network

        viewModel.saveDisplayName()

        advanceUntilIdle()
        assertEquals(DisplayNameUiState(text = "New", saved = "Old", error = DataError.Network), viewModel.name)
    }

    @Test
    fun saveDisplayName_whileSaving_isIgnored() = runTest(dispatcher) {
        val viewModel = signedInWith(null)
        viewModel.changeDisplayName("Ada")
        viewModel.saveDisplayName()

        viewModel.saveDisplayName()

        advanceUntilIdle()
        assertEquals(listOf<String?>("Ada"), users.nameSaves)
    }

    @Test
    fun changeDisplayName_afterAnError_clearsIt() = runTest(dispatcher) {
        val viewModel = signedInWith(null)
        viewModel.saveDisplayName()

        viewModel.changeDisplayName("A")

        assertEquals(DisplayNameUiState(text = "A"), viewModel.name)
    }

    @Test
    fun removeDisplayName_nameSet_clearsItAndSaysSo() = runTest(dispatcher) {
        val viewModel = signedInWith("Chef Ada")

        viewModel.removeDisplayName()

        advanceUntilIdle()
        assertEquals(DisplayNameUiState(notice = DisplayNameNotice.Removed), viewModel.name)
        assertEquals(listOf<String?>(null), users.nameSaves)
    }

    @Test
    fun signOut_nameShown_dropsIt() = runTest(dispatcher) {
        val viewModel = signedInWith("Chef Ada")

        viewModel.signOut()

        advanceUntilIdle()
        assertEquals(DisplayNameUiState(), viewModel.name)
    }

    @Test
    fun sessionEnds_whileNameLoads_neverShowsIt() = runTest(dispatcher) {
        val answer = CompletableDeferred<Unit>()
        users.beforeAnswer = { answer.await() }
        val authService = FakeAuthService(user = ada)
        val viewModel = signedInWith("Chef Ada", authService)

        authService.endSession()

        answer.complete(Unit)
        advanceUntilIdle()
        assertEquals(AccountUiState(), viewModel.uiState.value)
    }

    @Test
    fun signIn_anotherUser_loadsTheirName() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada, result = { SignInResult.SignedIn(AuthUser("grace", "Grace", null)) })
        val viewModel = signedInWith("Chef Ada", authService)
        viewModel.signOut()
        advanceUntilIdle()
        users.displayName = "Grace H."

        viewModel.signIn(AuthProvider.Google)

        advanceUntilIdle()
        assertEquals("Grace H.", viewModel.name.saved)
    }

    // Notifications (RC-41).

    @Test
    fun uiState_notDecidedAboutNotifications_mentionsThem() = runTest {
        notifications.choices.value = emptyMap()

        val viewModel = signedInWith(saved = null)

        assertTrue(viewModel.uiState.value.mentionNotifications)
    }

    @Test
    fun uiState_decidedOrSignedOut_mentionsNoNotifications() = runTest {
        notifications.setRecipeUpdates(ada.id, true)

        val viewModels = listOf(signedInWith(saved = null), signedInWith(saved = null, authService = FakeAuthService()))

        assertEquals(listOf(false, false), viewModels.map { it.uiState.value.mentionNotifications })
    }

    @Test
    fun dismissNotifications_mentioned_keepsThemOffAndSaysNoMore() = runTest {
        notifications.choices.value = emptyMap()
        val viewModel = signedInWith(saved = null)

        viewModel.dismissNotifications()
        advanceUntilIdle()

        assertEquals(mapOf(ada.id to false), notifications.choices.value)
        assertFalse(viewModel.uiState.value.mentionNotifications)
    }

    @Test
    fun signOut_notificationsMentioned_mentionsThemNoMore() = runTest {
        notifications.choices.value = emptyMap()
        val viewModel = signedInWith(saved = null)

        viewModel.signOut()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.mentionNotifications)
    }
}
