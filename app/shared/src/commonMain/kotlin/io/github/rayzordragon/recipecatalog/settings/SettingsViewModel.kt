package io.github.rayzordragon.recipecatalog.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.data.SettingsRepository
import io.github.rayzordragon.recipecatalog.data.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * What the Settings screen shows.
 *
 * @property themeMode the saved theme, or null until it has been read.
 */
data class SettingsUiState(val themeMode: ThemeMode? = null)

class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = settings.themeMode
        .map { SettingsUiState(themeMode = it) }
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

    private companion object {
        /** Keeps reading through a configuration change instead of starting again. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
