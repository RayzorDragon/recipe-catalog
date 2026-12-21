package io.github.rayzordragon.recipecatalog.account

import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.FakeAuthService
import io.github.rayzordragon.recipecatalog.platform.SignInResult
import io.github.rayzordragon.recipecatalog.platform.TEST_ACCOUNTS
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val ada = AuthUser(id = "ada", name = "Ada Lovelace", email = "ada@example.com")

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

        val viewModel = AccountViewModel(authService)

        assertEquals(AccountUiState(user = ada), viewModel.uiState.value)
    }

    @Test
    fun signIn_providerSucceeds_showsUser() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { SignInResult.SignedIn(ada) }))

        viewModel.signIn(AuthProvider.Google)

        assertEquals(AccountUiState(busy = true), viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(AccountUiState(user = ada), viewModel.uiState.value)
    }

    @Test
    fun signIn_apple_asksForApple() = runTest(dispatcher) {
        val authService = FakeAuthService(result = { SignInResult.SignedIn(ada) })
        val viewModel = AccountViewModel(authService)

        viewModel.signIn(AuthProvider.Apple)

        advanceUntilIdle()
        assertEquals(listOf(AuthProvider.Apple), authService.signIns)
    }

    @Test
    fun signIn_userCancels_returnsToSignedOutWithNoError() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { SignInResult.Cancelled }))

        viewModel.signIn(AuthProvider.Apple)

        advanceUntilIdle()
        assertEquals(AccountUiState(), viewModel.uiState.value)
    }

    @Test
    fun signIn_offline_showsNoConnectionError() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { SignInResult.NoConnection }))

        viewModel.signIn(AuthProvider.Google)

        advanceUntilIdle()
        assertEquals(AccountUiState(error = SignInError.NoConnection), viewModel.uiState.value)
    }

    @Test
    fun signIn_providerFails_showsFailedError() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { SignInResult.Failed }))

        viewModel.signIn(AuthProvider.Google)

        advanceUntilIdle()
        assertEquals(AccountUiState(error = SignInError.Failed), viewModel.uiState.value)
    }

    @Test
    fun signIn_serviceThrows_showsFailedError() = runTest(dispatcher) {
        val viewModel = AccountViewModel(FakeAuthService(result = { error("SDK bug") }))

        viewModel.signIn(AuthProvider.Google)

        advanceUntilIdle()
        assertEquals(AccountUiState(error = SignInError.Failed), viewModel.uiState.value)
    }

    @Test
    fun signIn_afterError_clearsErrorWhileTrying() = runTest(dispatcher) {
        val authService = FakeAuthService(result = { SignInResult.Failed })
        val viewModel = AccountViewModel(authService)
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
        val viewModel = AccountViewModel(authService)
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
        val viewModel = AccountViewModel(authService)

        viewModel.signOut()

        advanceUntilIdle()
        assertEquals(AccountUiState(), viewModel.uiState.value)
        assertEquals(1, authService.signOuts)
    }

    @Test
    fun init_signedIn_checksTheSessionOnce() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada)

        AccountViewModel(authService)

        advanceUntilIdle()
        assertEquals(1, authService.refreshes)
    }

    @Test
    fun init_accountEndedSinceLastLaunch_showsSignedOutWithoutError() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada, refresh = { endSession() })

        val viewModel = AccountViewModel(authService)

        advanceUntilIdle()
        assertEquals(AccountUiState(), viewModel.uiState.value)
    }

    @Test
    fun init_sessionCheckThrows_keepsUser() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada, refresh = { error("Firebase unreachable") })

        val viewModel = AccountViewModel(authService)

        advanceUntilIdle()
        assertEquals(AccountUiState(user = ada), viewModel.uiState.value)
    }

    @Test
    fun sessionEnds_whileScreenOpen_showsSignedOut() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada)
        val viewModel = AccountViewModel(authService)
        advanceUntilIdle()

        authService.endSession()

        assertEquals(AccountUiState(), viewModel.uiState.value)
    }

    @Test
    fun sessionEnds_duringSignIn_leavesStateToTheSignIn() = runTest(dispatcher) {
        val answer = CompletableDeferred<SignInResult>()
        val authService = FakeAuthService(user = ada, result = { answer.await() })
        val viewModel = AccountViewModel(authService)
        viewModel.signIn(AuthProvider.Apple)
        advanceUntilIdle()

        authService.endSession()

        assertEquals(AccountUiState(user = ada, busy = true), viewModel.uiState.value)
    }

    @Test
    fun clear_viewModelCleared_stopsObserving() = runTest(dispatcher) {
        val authService = FakeAuthService(user = ada)
        val store = ViewModelStore()
        store.put("account", AccountViewModel(authService))

        store.clear()

        assertEquals(0, authService.observerCount)
    }

    @Test
    fun init_emulatorOffersTestAccounts_showsThem() {
        val authService = FakeAuthService().apply { testAccounts = TEST_ACCOUNTS }

        val viewModel = AccountViewModel(authService)

        assertEquals(TEST_ACCOUNTS, viewModel.uiState.value.testAccounts)
    }

    @Test
    fun signInWithTestAccount_succeeds_showsThatAccountAndKeepsTheList() = runTest(dispatcher) {
        val authService = FakeAuthService().apply { testAccounts = TEST_ACCOUNTS }
        val viewModel = AccountViewModel(authService)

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
        val viewModel = AccountViewModel(authService)

        viewModel.signOut()
        advanceUntilIdle()

        assertEquals(AccountUiState(testAccounts = TEST_ACCOUNTS), viewModel.uiState.value)
    }
}
