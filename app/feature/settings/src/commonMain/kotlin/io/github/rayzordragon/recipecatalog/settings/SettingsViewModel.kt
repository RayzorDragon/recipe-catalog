package io.github.rayzordragon.recipecatalog.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.data.SettingsRepository
import io.github.rayzordragon.recipecatalog.data.ThemeMode
import io.github.rayzordragon.recipecatalog.platform.AppLanguage
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.platform.LanguageNames
import io.github.rayzordragon.recipecatalog.platform.label
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * What the Settings screen shows.
 *
 * @property themeMode the saved theme, or null until it has been read.
 * @property language how the app's language is changed, or null while there's only one.
 */
data class SettingsUiState(val themeMode: ThemeMode? = null, val language: LanguageSetting? = null)

/** How the app's language is changed on this phone (RC-66). */
sealed interface LanguageSetting {
    /**
     * The phone's settings have it (iOS, Android 13+), so the app opens those.
     *
     * @property opensLanguagePage false when the screen should also say where to look there.
     */
    data class InPhoneSettings(val opensLanguagePage: Boolean) : LanguageSetting

    /**
     * The app offers [languages] itself (older Android).
     *
     * @property chosen the chosen language's tag, or null to follow the phone.
     */
    data class Picker(val languages: List<LanguageLabel>, val chosen: String?) : LanguageSetting
}

class SettingsViewModel(
    private val settings: SettingsRepository,
    private val appLanguage: AppLanguage,
    private val languageNames: LanguageNames,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = settings.themeMode
        .combine(appLanguage.chosen) { mode, chosen -> SettingsUiState(mode, languageSetting(chosen)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState())

    /** Saves [mode]; the whole app switches as soon as it's stored. */
    fun selectThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            try {
                settings.setThemeMode(mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The file couldn't be written: the old choice stays selected,
                // so the screen already shows what's saved.
            }
        }
    }

    /** Shows the app in the language with [tag], or in the phone's for null. */
    fun selectLanguage(tag: String?) = appLanguage.choose(tag)

    /** Opens the phone's setting for the app's language. */
    fun openLanguageSettings() = appLanguage.openPhoneSettings()

    private fun languageSetting(chosen: String?): LanguageSetting? = when {
        appLanguage.languages.size < 2 -> null
        appLanguage.setInPhoneSettings -> LanguageSetting.InPhoneSettings(appLanguage.opensLanguagePage)
        else -> LanguageSetting.Picker(
            appLanguage.languages.mapNotNull(languageNames::label).sortedBy { it.name.lowercase() },
            chosen,
        )
    }

    private companion object {
        /** Keeps reading through a configuration change instead of starting again. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
