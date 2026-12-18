package io.github.rayzordragon.recipecatalog.settings

import io.github.rayzordragon.recipecatalog.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_darkSaved_showsDark() = runTest {
        val viewModel = SettingsViewModel(FakeSettingsRepository(ThemeMode.DARK))

        val state = viewModel.uiState.first { it.themeMode != null }

        assertEquals(SettingsUiState(themeMode = ThemeMode.DARK), state)
    }

    @Test
    fun selectThemeMode_light_savesAndShowsLight() = runTest {
        val settings = FakeSettingsRepository()
        val viewModel = SettingsViewModel(settings)

        viewModel.selectThemeMode(ThemeMode.LIGHT)
        advanceUntilIdle()

        assertEquals(ThemeMode.LIGHT, settings.themeMode.value)
        assertEquals(ThemeMode.LIGHT, viewModel.uiState.first { it.themeMode != null }.themeMode)
    }

    @Test
    fun selectThemeMode_saveFails_keepsTheSavedChoice() = runTest {
        val settings = FakeSettingsRepository(ThemeMode.DARK, failWrites = true)
        val viewModel = SettingsViewModel(settings)

        viewModel.selectThemeMode(ThemeMode.LIGHT)
        advanceUntilIdle()

        assertEquals(ThemeMode.DARK, viewModel.uiState.first { it.themeMode != null }.themeMode)
    }
}
