package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.data.SettingsRepository
import io.github.rayzordragon.recipecatalog.data.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Keeps settings in memory; [failWrites] makes saving throw, like a full disk. */
class FakeSettingsRepository(
    mode: ThemeMode = ThemeMode.SYSTEM,
    var failWrites: Boolean = false,
    matchWallpaper: Boolean = false,
) : SettingsRepository {

    private val state = MutableStateFlow(mode)
    override val themeMode: StateFlow<ThemeMode> = state

    override suspend fun setThemeMode(mode: ThemeMode) {
        if (failWrites) throw IllegalStateException("disk full")
        state.value = mode
    }

    private val wallpaperState = MutableStateFlow(matchWallpaper)
    override val matchWallpaper: StateFlow<Boolean> = wallpaperState

    override suspend fun setMatchWallpaper(on: Boolean) {
        if (failWrites) throw IllegalStateException("disk full")
        wallpaperState.value = on
    }
}
