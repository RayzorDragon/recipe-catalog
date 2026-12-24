package io.github.rayzordragon.recipecatalog.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.TEST_ACCOUNTS
import io.github.rayzordragon.recipecatalog.platform.TestAccount
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getString
import recipecatalog.app.designsystem.generated.resources.Res as SharedRes
import recipecatalog.app.designsystem.generated.resources.navigate_back
import recipecatalog.app.feature.account.generated.resources.Res
import recipecatalog.app.feature.account.generated.resources.account_error_failed
import recipecatalog.app.feature.account.generated.resources.account_error_no_connection
import recipecatalog.app.feature.account.generated.resources.account_sign_in_apple
import recipecatalog.app.feature.account.generated.resources.account_sign_in_google
import recipecatalog.app.feature.account.generated.resources.account_sign_in_test_account
import recipecatalog.app.feature.account.generated.resources.account_sign_out
import recipecatalog.app.feature.account.generated.resources.account_signed_in
import recipecatalog.app.feature.account.generated.resources.account_signed_in_as
import recipecatalog.app.feature.account.generated.resources.account_signed_out
import recipecatalog.app.feature.account.generated.resources.account_signing_in
import recipecatalog.app.feature.account.generated.resources.account_test_accounts
import recipecatalog.app.feature.account.generated.resources.account_title

@OptIn(ExperimentalTestApi::class)
class AccountScreenTest : ScreenTest() {

    @Test
    fun content_signedOut_showsTitleAndBothSignInButtons() = runComposeUiTest {
        setContent { AccountScreen(AccountUiState(), onBack = {}) }

        onNodeWithText(getString(Res.string.account_title)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.account_signed_out)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.account_sign_in_apple)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.account_sign_in_google)).assertIsDisplayed()
    }

    @Test
    fun appleButton_tapped_signsInWithApple() = runComposeUiTest {
        val providers = mutableListOf<AuthProvider>()
        setContent { AccountScreen(AccountUiState(), onBack = {}, onSignIn = { providers += it }) }

        onNodeWithText(getString(Res.string.account_sign_in_apple)).performClick()

        assertEquals(listOf(AuthProvider.Apple), providers)
    }

    @Test
    fun googleButton_tapped_signsInWithGoogle() = runComposeUiTest {
        val providers = mutableListOf<AuthProvider>()
        setContent { AccountScreen(AccountUiState(), onBack = {}, onSignIn = { providers += it }) }

        onNodeWithText(getString(Res.string.account_sign_in_google)).performClick()

        assertEquals(listOf(AuthProvider.Google), providers)
    }

    @Test
    fun content_signingIn_disablesButtonsAndShowsProgress() = runComposeUiTest {
        setContent { AccountScreen(AccountUiState(busy = true), onBack = {}) }

        onNodeWithText(getString(Res.string.account_sign_in_apple)).assertIsNotEnabled()
        onNodeWithText(getString(Res.string.account_sign_in_google)).assertIsNotEnabled()
        onNodeWithContentDescription(getString(Res.string.account_signing_in)).assertIsDisplayed()
    }

    @Test
    fun content_noConnection_showsNoConnectionMessage() = runComposeUiTest {
        setContent { AccountScreen(AccountUiState(error = SignInError.NoConnection), onBack = {}) }

        onNodeWithText(getString(Res.string.account_error_no_connection)).assertIsDisplayed()
    }

    @Test
    fun content_signInFailed_showsTryAgainMessage() = runComposeUiTest {
        setContent { AccountScreen(AccountUiState(error = SignInError.Failed), onBack = {}) }

        onNodeWithText(getString(Res.string.account_error_failed)).assertIsDisplayed()
    }

    @Test
    fun content_signedInWithName_showsNameEmailAndSignOut() = runComposeUiTest {
        val user = AuthUser(id = "ada", name = "Ada Lovelace", email = "ada@example.com")
        setContent { AccountScreen(AccountUiState(user = user), onBack = {}) }

        onNodeWithText(getString(Res.string.account_signed_in_as, "Ada Lovelace")).assertIsDisplayed()
        onNodeWithText("ada@example.com").assertIsDisplayed()
        onNodeWithText(getString(Res.string.account_sign_out)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.account_sign_in_google)).assertDoesNotExist()
    }

    @Test
    fun content_signedInWithEmailOnly_showsEmail() = runComposeUiTest {
        val user = AuthUser(id = "ada", name = null, email = "ada@example.com")
        setContent { AccountScreen(AccountUiState(user = user), onBack = {}) }

        onNodeWithText(getString(Res.string.account_signed_in_as, "ada@example.com")).assertIsDisplayed()
    }

    @Test
    fun content_signedInWithNeitherNameNorEmail_saysSignedIn() = runComposeUiTest {
        setContent { AccountScreen(AccountUiState(user = AuthUser("ada", null, null)), onBack = {}) }

        onNodeWithText(getString(Res.string.account_signed_in)).assertIsDisplayed()
    }

    @Test
    fun signOutButton_tapped_callsOnSignOut() = runComposeUiTest {
        var signOuts = 0
        val user = AuthUser(id = "ada", name = "Ada Lovelace", email = null)
        setContent { AccountScreen(AccountUiState(user = user), onBack = {}, onSignOut = { signOuts++ }) }

        onNodeWithText(getString(Res.string.account_sign_out)).performClick()

        assertEquals(1, signOuts)
    }

    @Test
    fun backButton_tapped_callsOnBack() = runComposeUiTest {
        var backs = 0
        setContent { AccountScreen(AccountUiState(), onBack = { backs++ }) }

        onNodeWithContentDescription(getString(SharedRes.string.navigate_back)).performClick()

        assertEquals(1, backs)
    }

    @Test
    fun content_noTestAccounts_offersNone() = runComposeUiTest {
        setContent { AccountScreen(AccountUiState(), onBack = {}) }

        onNodeWithText(getString(Res.string.account_test_accounts)).assertDoesNotExist()
    }

    @Test
    fun testAccountButton_tapped_signsInAsThatAccount() = runComposeUiTest {
        val accounts = mutableListOf<TestAccount>()
        setContent {
            AccountScreen(
                AccountUiState(testAccounts = TEST_ACCOUNTS),
                onBack = {},
                onSignInWithTestAccount = { accounts += it },
            )
        }

        onNodeWithText(getString(Res.string.account_sign_in_test_account, "Test cook 2")).performClick()

        assertEquals(listOf(TEST_ACCOUNTS[1]), accounts)
    }

    @Test
    fun content_signedOutWithTestAccountsAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                AccountScreen(AccountUiState(testAccounts = TEST_ACCOUNTS, error = SignInError.NoConnection), onBack = {})
            }
        }

        assertNoTextCutOff()
    }

    // Longer text, as in a translation (RC-70).

    @Test
    fun content_signedOutWithErrorInLongerText_textFits() = runComposeUiTest {
        var error by mutableStateOf(SignInError.NoConnection)

        val screen = setContentInLongerText { AccountScreen(AccountUiState(testAccounts = TEST_ACCOUNTS, error = error), onBack = {}) }

        SignInError.entries.forEach {
            error = it
            screen.assertTextFits()
        }
    }

    @Test
    fun content_signedInInLongerText_textFits() = runComposeUiTest {
        val state = AccountUiState(AuthUser("1", name = "Ana Cruz", email = "ana@example.com"))

        val screen = setContentInLongerText { AccountScreen(state, onBack = {}) }

        screen.assertTextFits()
    }
}
