package io.github.rayzordragon.recipecatalog.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import io.github.rayzordragon.recipecatalog.designsystem.wallpaperColorsAvailable
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import kotlinx.serialization.modules.subclass
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The Settings screen. */
@Serializable
data object Settings : NavKey

/** Registers this feature's keys so the back stack can be saved on every platform. */
fun PolymorphicModuleBuilder<NavKey>.settingsNavKeys() {
    subclass(Settings::class)
}

/** This feature's destinations; leaving them is reported through [onBack] (ADR 5). */
fun EntryProviderScope<NavKey>.settingsEntries(onBack: () -> Unit) {
    entry<Settings> { SettingsRoute(onBack) }
}

/** This feature's Koin definitions (ADR 4). */
val settingsModule = module {
    viewModelOf(::SettingsViewModel)
}

/** Connects the Settings screen to its ViewModel. */
@Composable
fun SettingsRoute(onBack: () -> Unit) {
    val viewModel = koinViewModel<SettingsViewModel>()
    // Runs again on the way back from the phone's settings, where the permission
    // may have changed, or from an email, where the user may have unsubscribed.
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshNotificationPermission()
        viewModel.refreshEmails()
        onPauseOrDispose {}
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        uiState = uiState,
        onBack = onBack,
        offersWallpaperColors = wallpaperColorsAvailable(),
        onThemeModeSelect = viewModel::selectThemeMode,
        onMatchWallpaperChange = viewModel::setMatchWallpaper,
        onLanguageSelect = viewModel::selectLanguage,
        onOpenLanguageSettings = viewModel::openLanguageSettings,
        onRecipeUpdatesChange = viewModel::setRecipeUpdates,
        onOpenNotificationSettings = viewModel::openNotificationSettings,
        onRecipeUpdateEmailsChange = viewModel::setRecipeUpdateEmails,
        onRetryEmails = viewModel::refreshEmails,
    )
}
