package io.github.rayzordragon.recipecatalog.account

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import kotlinx.serialization.modules.subclass
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The Account screen. */
@Serializable
data object Account : NavKey

/** Registers this feature's keys so the back stack can be saved on every platform. */
fun PolymorphicModuleBuilder<NavKey>.accountNavKeys() {
    subclass(Account::class)
}

/** This feature's destinations; where the user wants to go is reported through the callbacks (ADR 5). */
fun EntryProviderScope<NavKey>.accountEntries(onOpenSettings: () -> Unit, onBack: () -> Unit) {
    entry<Account> { AccountRoute(onOpenSettings, onBack) }
}

/** This feature's Koin definitions (ADR 4). */
val accountModule = module {
    viewModelOf(::AccountViewModel)
}

/** Connects the Account screen to its ViewModel. */
@Composable
fun AccountRoute(onOpenSettings: () -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<AccountViewModel>()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AccountScreen(
        uiState = uiState,
        onBack = onBack,
        onSignIn = viewModel::signIn,
        onSignInWithTestAccount = viewModel::signInWithTestAccount,
        onSignOut = viewModel::signOut,
        onOpenNotificationSettings = {
            viewModel.dismissNotifications()
            onOpenSettings()
        },
        onDismissNotifications = viewModel::dismissNotifications,
        displayNameCallbacks = DisplayNameCallbacks(
            onChange = viewModel::changeDisplayName,
            onSave = viewModel::saveDisplayName,
            onRemove = viewModel::removeDisplayName,
            onRetry = viewModel::loadDisplayName,
        ),
    )
}
