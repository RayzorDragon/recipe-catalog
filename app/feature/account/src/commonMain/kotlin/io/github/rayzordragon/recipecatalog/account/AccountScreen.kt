package io.github.rayzordragon.recipecatalog.account

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.designsystem.BackButton
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.TestAccount
import org.jetbrains.compose.resources.stringResource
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

/**
 * The account screen: sign in with Apple or Google, or see who is signed in
 * and sign out, choose the name others see (RC-129), and hear once about
 * notifications (RC-41). A debug build started with the emulator flag also
 * offers the Auth Emulator's test accounts (RC-122).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    uiState: AccountUiState,
    onBack: () -> Unit,
    onSignIn: (AuthProvider) -> Unit = {},
    onSignInWithTestAccount: (TestAccount) -> Unit = {},
    onSignOut: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onDismissNotifications: () -> Unit = {},
    displayNameCallbacks: DisplayNameCallbacks = DisplayNameCallbacks(),
) {
    val focusManager = LocalFocusManager.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.account_title)) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // Tapping outside the field closes the keyboard.
                .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(MaterialTheme.spacing.medium),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
        ) {
            val user = uiState.user
            if (user == null) {
                SignedOut(uiState, onSignIn, onSignInWithTestAccount)
            } else {
                SignedIn(user, uiState.busy, onSignOut)
                DisplayNameSection(uiState.displayName, displayNameCallbacks)
                if (uiState.mentionNotifications) NotificationsMention(onOpenNotificationSettings, onDismissNotifications)
            }
        }
    }
}

@Composable
private fun SignedOut(
    uiState: AccountUiState,
    onSignIn: (AuthProvider) -> Unit,
    onSignInWithTestAccount: (TestAccount) -> Unit,
) {
    Text(stringResource(Res.string.account_signed_out), style = MaterialTheme.typography.bodyLarge)
    Button(
        onClick = { onSignIn(AuthProvider.Apple) },
        enabled = !uiState.busy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(Res.string.account_sign_in_apple))
    }
    Button(
        onClick = { onSignIn(AuthProvider.Google) },
        enabled = !uiState.busy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(Res.string.account_sign_in_google))
    }
    if (uiState.testAccounts.isNotEmpty()) {
        Text(
            stringResource(Res.string.account_test_accounts),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        uiState.testAccounts.forEach { account ->
            OutlinedButton(
                onClick = { onSignInWithTestAccount(account) },
                enabled = !uiState.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.account_sign_in_test_account, account.name))
            }
        }
    }
    if (uiState.busy) {
        val signingIn = stringResource(Res.string.account_signing_in)
        LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = signingIn })
    }
    uiState.error?.let { error ->
        Text(
            stringResource(
                when (error) {
                    SignInError.NoConnection -> Res.string.account_error_no_connection
                    SignInError.Failed -> Res.string.account_error_failed
                },
            ),
            // Read out by TalkBack and VoiceOver as soon as it appears.
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun SignedIn(user: AuthUser, busy: Boolean, onSignOut: () -> Unit) {
    val who = user.name ?: user.email
    Text(
        if (who == null) {
            stringResource(Res.string.account_signed_in)
        } else {
            stringResource(Res.string.account_signed_in_as, who)
        },
        style = MaterialTheme.typography.bodyLarge,
    )
    val email = user.email
    if (user.name != null && email != null) {
        Text(email, style = MaterialTheme.typography.bodyMedium)
    }
    OutlinedButton(onClick = onSignOut, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.account_sign_out))
    }
}

/** Says that there are notifications, which are off until the user turns them on in Settings. */
@Composable
private fun NotificationsMention(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    Column {
        Text(stringResource(Res.string.account_notifications), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onOpenSettings) { Text(stringResource(Res.string.account_notifications_open_settings)) }
        TextButton(onClick = onDismiss) { Text(stringResource(Res.string.account_notifications_dismiss)) }
    }
}
