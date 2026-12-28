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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.data.DataError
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
import recipecatalog.app.feature.account.generated.resources.account_notifications
import recipecatalog.app.feature.account.generated.resources.account_notifications_dismiss
import recipecatalog.app.feature.account.generated.resources.account_notifications_open_settings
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
import recipecatalog.app.feature.account.generated.resources.display_name_error_network
import recipecatalog.app.feature.account.generated.resources.display_name_error_too_long
import recipecatalog.app.feature.account.generated.resources.display_name_explanation
import recipecatalog.app.feature.account.generated.resources.display_name_field
import recipecatalog.app.feature.account.generated.resources.display_name_heading
import recipecatalog.app.feature.account.generated.resources.display_name_remove
import recipecatalog.app.feature.account.generated.resources.display_name_retry
import recipecatalog.app.feature.account.generated.resources.display_name_save
import recipecatalog.app.feature.account.generated.resources.display_name_saving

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

    // The display name (RC-129).

    private val ada = AuthUser(id = "ada", name = "Ada Lovelace", email = null)

    private fun signedIn(name: DisplayNameUiState) = AccountUiState(user = ada, displayName = name)

    @Test
    fun content_signedInWithNoDisplayName_explainsItAndOffersNoRemove() = runComposeUiTest {
        setContent { AccountScreen(signedIn(DisplayNameUiState()), onBack = {}) }

        onNodeWithText(getString(Res.string.display_name_explanation)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.display_name_field)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.display_name_remove)).assertDoesNotExist()
    }

    @Test
    fun content_signedOut_showsNoDisplayName() = runComposeUiTest {
        setContent { AccountScreen(AccountUiState(), onBack = {}) }

        onNodeWithText(getString(Res.string.display_name_heading)).assertDoesNotExist()
    }

    @Test
    fun displayNameField_typed_reportsTheText() = runComposeUiTest {
        val typed = mutableListOf<String>()
        setContent {
            AccountScreen(signedIn(DisplayNameUiState()), onBack = {}, displayNameCallbacks = DisplayNameCallbacks(onChange = { typed += it }))
        }

        onNodeWithText(getString(Res.string.display_name_field)).performTextInput("Chef Ada")

        assertEquals(listOf("Chef Ada"), typed)
    }

    @Test
    fun displayNameButtons_tapped_saveAndRemove() = runComposeUiTest {
        val calls = mutableListOf<String>()
        val callbacks = DisplayNameCallbacks(onSave = { calls += "save" }, onRemove = { calls += "remove" })
        setContent { AccountScreen(signedIn(DisplayNameUiState("Ada", saved = "Ada")), onBack = {}, displayNameCallbacks = callbacks) }

        onNodeWithText(getString(Res.string.display_name_save)).performScrollTo().performClick()
        onNodeWithText(getString(Res.string.display_name_remove)).performScrollTo().performClick()

        assertEquals(listOf("save", "remove"), calls)
    }

    @Test
    fun content_savingDisplayName_disablesTheButtons() = runComposeUiTest {
        setContent { AccountScreen(signedIn(DisplayNameUiState("Ada", saved = "Ada", saving = true)), onBack = {}) }

        onNodeWithText(getString(Res.string.display_name_save)).assertIsNotEnabled()
        onNodeWithText(getString(Res.string.display_name_remove)).assertIsNotEnabled()
        // No scrolling to it: a scroll waits for the progress bar to stop moving.
        onNodeWithContentDescription(getString(Res.string.display_name_saving)).assertExists()
    }

    @Test
    fun content_displayNameTooLong_saysTheLimit() = runComposeUiTest {
        val state = DisplayNameUiState("a".repeat(51), fieldError = nameProblem(FieldErrorCode.DISPLAY_NAME_TOO_LONG))

        setContent { AccountScreen(signedIn(state), onBack = {}) }

        onNodeWithText(getString(Res.string.display_name_error_too_long, "50"), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun content_displayNameProblemAddedLater_showsTheServersText() = runComposeUiTest {
        val state = DisplayNameUiState("Ada", fieldError = FieldError("displayName", "Pick another.", "ADDED_LATER"))

        setContent { AccountScreen(signedIn(state), onBack = {}) }

        onNodeWithText("Pick another.", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun displayNameRetry_tapped_loadsAgain() = runComposeUiTest {
        var retries = 0
        val state = signedIn(DisplayNameUiState(loadError = DataError.Network))
        setContent { AccountScreen(state, onBack = {}, displayNameCallbacks = DisplayNameCallbacks(onRetry = { retries++ })) }

        onNodeWithText(getString(Res.string.display_name_retry)).performScrollTo().performClick()

        onNodeWithText(getString(Res.string.display_name_error_network)).assertExists()
        onNodeWithText(getString(Res.string.display_name_field)).assertDoesNotExist()
        assertEquals(1, retries)
    }

    @Test
    fun content_everyDisplayNameStateAt200Percent_cutsNoTextOff() = runComposeUiTest {
        var state by mutableStateOf(nameStates.first())
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { AccountScreen(signedIn(state), onBack = {}) } }

        nameStates.forEach {
            state = it
            waitForIdle()
            assertNoTextCutOff()
        }
    }

    @Test
    fun content_everyDisplayNameStateInLongerText_textFits() = runComposeUiTest {
        var state by mutableStateOf(nameStates.first())
        val screen = setContentInLongerText { AccountScreen(signedIn(state), onBack = {}) }

        nameStates.forEach {
            state = it
            screen.assertTextFits()
        }
    }

    private fun nameProblem(code: FieldErrorCode) = FieldError("displayName", code, "Server text")

    private val nameStates: List<DisplayNameUiState> = buildList {
        val set = DisplayNameUiState("Chef Ada", saved = "Chef Ada")
        listOf(FieldErrorCode.DISPLAY_NAME_REQUIRED, FieldErrorCode.DISPLAY_NAME_TOO_LONG, FieldErrorCode.INVALID_DISPLAY_NAME)
            .forEach { add(set.copy(fieldError = nameProblem(it))) }
        listOf(DataError.Network, DataError.Server, DataError.TooManyRequests, DataError.Unauthorized)
            .forEach { add(set.copy(error = it)); add(DisplayNameUiState(loadError = it)) }
        DisplayNameNotice.entries.forEach { add(set.copy(notice = it)) }
        add(DisplayNameUiState(loading = true))
        add(set.copy(saving = true))
    }

    // Notifications (RC-41).

    private val mentioned = AccountUiState(user = ada, mentionNotifications = true)

    @Test
    fun notificationButtons_tapped_openSettingsOrDismiss() = runComposeUiTest {
        val taps = mutableListOf<String>()
        setContent {
            AccountScreen(
                mentioned,
                onBack = {},
                onOpenNotificationSettings = { taps += "settings" },
                onDismissNotifications = { taps += "dismiss" },
            )
        }

        onNodeWithText(getString(Res.string.account_notifications_open_settings)).performScrollTo().performClick()
        onNodeWithText(getString(Res.string.account_notifications_dismiss)).performScrollTo().performClick()

        assertEquals(listOf("settings", "dismiss"), taps)
    }

    @Test
    fun content_notificationsDecided_mentionsNone() = runComposeUiTest {
        setContent { AccountScreen(mentioned.copy(mentionNotifications = false), onBack = {}) }

        onNodeWithText(getString(Res.string.account_notifications)).assertDoesNotExist()
    }

    @Test
    fun content_notificationsMentionedAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { AccountScreen(mentioned, onBack = {}) } }

        assertNoTextCutOff()
    }

    @Test
    fun content_notificationsMentionedInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { AccountScreen(mentioned, onBack = {}) }

        screen.assertTextFits()
    }
}
