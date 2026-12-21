package io.github.rayzordragon.recipecatalog.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.ScreenTest
import io.github.rayzordragon.recipecatalog.data.ThemeMode
import org.jetbrains.compose.resources.getString
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.navigate_back
import recipecatalog.app.shared.generated.resources.settings_appearance
import recipecatalog.app.shared.generated.resources.settings_theme_dark
import recipecatalog.app.shared.generated.resources.settings_theme_light
import recipecatalog.app.shared.generated.resources.settings_theme_system
import recipecatalog.app.shared.generated.resources.settings_title
import io.github.rayzordragon.recipecatalog.AtTextScale
import io.github.rayzordragon.recipecatalog.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.assertNoTextCutOff
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SettingsScreenTest : ScreenTest() {

    @Test
    fun content_anyState_showsAppearanceWithThreeChoices() = runComposeUiTest {
        setContent { SettingsScreen(SettingsUiState(ThemeMode.SYSTEM), onBack = {}) }

        onNodeWithText(getString(Res.string.settings_title)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.settings_appearance)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.settings_theme_system)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.settings_theme_light)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.settings_theme_dark)).assertIsDisplayed()
    }

    @Test
    fun content_darkSaved_selectsOnlyDark() = runComposeUiTest {
        setContent { SettingsScreen(SettingsUiState(ThemeMode.DARK), onBack = {}) }

        onNodeWithText(getString(Res.string.settings_theme_dark)).assertIsSelected()
        onNodeWithText(getString(Res.string.settings_theme_system)).assertIsNotSelected()
        onNodeWithText(getString(Res.string.settings_theme_light)).assertIsNotSelected()
    }

    @Test
    fun content_notReadYet_selectsNothing() = runComposeUiTest {
        setContent { SettingsScreen(SettingsUiState(), onBack = {}) }

        onNodeWithText(getString(Res.string.settings_theme_system)).assertIsNotSelected()
        onNodeWithText(getString(Res.string.settings_theme_light)).assertIsNotSelected()
        onNodeWithText(getString(Res.string.settings_theme_dark)).assertIsNotSelected()
    }

    @Test
    fun lightOption_tapped_selectsLight() = runComposeUiTest {
        val selected = mutableListOf<ThemeMode>()
        setContent { SettingsScreen(SettingsUiState(ThemeMode.SYSTEM), onBack = {}, onThemeModeSelect = { selected += it }) }

        onNodeWithText(getString(Res.string.settings_theme_light)).performClick()

        assertEquals(listOf(ThemeMode.LIGHT), selected)
    }

    @Test
    fun backButton_tapped_callsOnBack() = runComposeUiTest {
        var backs = 0
        setContent { SettingsScreen(SettingsUiState(), onBack = { backs++ }) }

        onNodeWithContentDescription(getString(Res.string.navigate_back)).performClick()

        assertEquals(1, backs)
    }

    @Test
    fun content_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                SettingsScreen(SettingsUiState(ThemeMode.SYSTEM), onBack = {})
            }
        }

        assertNoTextCutOff()
    }
}
