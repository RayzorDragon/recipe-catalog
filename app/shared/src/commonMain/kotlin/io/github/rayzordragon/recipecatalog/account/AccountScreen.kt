package io.github.rayzordragon.recipecatalog.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.TestAccount
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.account_error_failed
import recipecatalog.app.shared.generated.resources.account_error_no_connection
import recipecatalog.app.shared.generated.resources.account_sign_in_apple
import recipecatalog.app.shared.generated.resources.account_sign_in_google
import recipecatalog.app.shared.generated.resources.account_sign_in_test_account
import recipecatalog.app.shared.generated.resources.account_sign_out
import recipecatalog.app.shared.generated.resources.account_signed_in
import recipecatalog.app.shared.generated.resources.account_signed_in_as
import recipecatalog.app.shared.generated.resources.account_signed_out
import recipecatalog.app.shared.generated.resources.account_signing_in
import recipecatalog.app.shared.generated.resources.account_test_accounts
import recipecatalog.app.shared.generated.resources.account_title
import recipecatalog.app.shared.generated.resources.ic_arrow_back
import recipecatalog.app.shared.generated.resources.navigate_back

/**
 * The account screen: sign in with Apple or Google, or see who is signed in
 * and sign out. A debug build started with the emulator flag also offers the
 * Auth Emulator's test accounts (RC-122).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    uiState: AccountUiState,
    onBack: () -> Unit,
    onSignIn: (AuthProvider) -> Unit = {},
    onSignInWithTestAccount: (TestAccount) -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.account_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(Res.drawable.ic_arrow_back),
                            contentDescription = stringResource(Res.string.navigate_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(MaterialTheme.spacing.medium),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
        ) {
            val user = uiState.user
            if (user == null) {
                SignedOut(uiState, onSignIn, onSignInWithTestAccount)
            } else {
                SignedIn(user, uiState.busy, onSignOut)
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
    if (user.name != null && user.email != null) {
        Text(user.email, style = MaterialTheme.typography.bodyMedium)
    }
    OutlinedButton(onClick = onSignOut, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.account_sign_out))
    }
}
