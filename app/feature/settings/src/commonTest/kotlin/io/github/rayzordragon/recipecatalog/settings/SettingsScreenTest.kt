package io.github.rayzordragon.recipecatalog.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.ThemeMode
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getString
import recipecatalog.app.designsystem.generated.resources.Res as SharedRes
import recipecatalog.app.designsystem.generated.resources.navigate_back
import recipecatalog.app.feature.settings.generated.resources.Res
import recipecatalog.app.feature.settings.generated.resources.settings_appearance
import recipecatalog.app.feature.settings.generated.resources.settings_email_error_network
import recipecatalog.app.feature.settings.generated.resources.settings_email_error_server
import recipecatalog.app.feature.settings.generated.resources.settings_email_recipe_updates
import recipecatalog.app.feature.settings.generated.resources.settings_email_recipe_updates_hint
import recipecatalog.app.feature.settings.generated.resources.settings_email_retry
import recipecatalog.app.feature.settings.generated.resources.settings_language
import recipecatalog.app.feature.settings.generated.resources.settings_language_open
import recipecatalog.app.feature.settings.generated.resources.settings_language_open_hint
import recipecatalog.app.feature.settings.generated.resources.settings_language_open_steps
import recipecatalog.app.feature.settings.generated.resources.settings_language_phone
import recipecatalog.app.feature.settings.generated.resources.settings_match_wallpaper
import recipecatalog.app.feature.settings.generated.resources.settings_match_wallpaper_hint
import recipecatalog.app.feature.settings.generated.resources.settings_notifications_blocked
import recipecatalog.app.feature.settings.generated.resources.settings_notifications_open_phone
import recipecatalog.app.feature.settings.generated.resources.settings_notifications_signed_out
import recipecatalog.app.feature.settings.generated.resources.settings_recipe_updates
import recipecatalog.app.feature.settings.generated.resources.settings_theme_dark
import recipecatalog.app.feature.settings.generated.resources.settings_theme_light
import recipecatalog.app.feature.settings.generated.resources.settings_theme_system
import recipecatalog.app.feature.settings.generated.resources.settings_title

@OptIn(ExperimentalTestApi::class)
class SettingsScreenTest : ScreenTest() {

    private val languages = listOf(LanguageLabel("en", "English"), LanguageLabel("es", "Español", "Spanish"))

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

        onNodeWithContentDescription(getString(SharedRes.string.navigate_back)).performClick()

        assertEquals(1, backs)
    }

    @Test
    fun content_oneLanguage_showsNoLanguageSetting() = runComposeUiTest {
        setContent { SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, language = null), onBack = {}) }

        onNodeWithText(getString(Res.string.settings_language)).assertDoesNotExist()
    }

    @Test
    fun languageRow_tapped_opensThePhonesSettings() = runComposeUiTest {
        var opened = 0
        setContent {
            SettingsScreen(
                SettingsUiState(ThemeMode.SYSTEM, LanguageSetting.InPhoneSettings(opensLanguagePage = true)),
                onBack = {},
                onOpenLanguageSettings = { opened++ },
            )
        }

        onNodeWithText(getString(Res.string.settings_language_open)).performClick()

        assertEquals(1, opened)
        onNodeWithText(getString(Res.string.settings_language_open_hint)).assertIsDisplayed()
    }

    @Test
    fun languageRow_linkOpensElsewhere_saysWhereToLook() = runComposeUiTest {
        setContent { SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, LanguageSetting.InPhoneSettings(opensLanguagePage = false)), onBack = {}) }

        onNodeWithText(getString(Res.string.settings_language_open_steps)).assertIsDisplayed()
    }

    @Test
    fun languagePicker_noChoice_selectsThePhonesLanguage() = runComposeUiTest {
        setContent {
            SettingsScreen(SettingsUiState(ThemeMode.LIGHT, LanguageSetting.Picker(languages, chosen = null)), onBack = {})
        }

        onNodeWithText(getString(Res.string.settings_language_phone)).assertIsSelected()
        onNodeWithText("English").assertIsNotSelected()
        onNodeWithText("Español").assertIsNotSelected()
    }

    @Test
    fun languagePicker_languagesTapped_selectsEachAndThePhones() = runComposeUiTest {
        val selected = mutableListOf<String?>()
        setContent {
            SettingsScreen(
                SettingsUiState(ThemeMode.LIGHT, LanguageSetting.Picker(languages, chosen = "en")),
                onBack = {},
                onLanguageSelect = { selected += it },
            )
        }

        onNodeWithText("Español").performClick()
        onNodeWithText(getString(Res.string.settings_language_phone)).performClick()

        assertEquals(listOf("es", null), selected)
    }

    @Test
    fun languageRow_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, LanguageSetting.InPhoneSettings(opensLanguagePage = false)), onBack = {})
            }
        }

        assertNoTextCutOff()
    }

    @Test
    fun languagePicker_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, LanguageSetting.Picker(languages, "es")), onBack = {})
            }
        }

        assertNoTextCutOff()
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

    // Longer text, as in a translation (RC-70).

    @Test
    fun content_languageInPhoneSettingsInLongerText_textFits() = runComposeUiTest {
        var opensLanguagePage by mutableStateOf(false)

        val screen = setContentInLongerText {
            SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, LanguageSetting.InPhoneSettings(opensLanguagePage)), onBack = {})
        }

        listOf(false, true).forEach {
            opensLanguagePage = it
            screen.assertTextFits()
        }
    }

    @Test
    fun languagePicker_longerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText {
            SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, LanguageSetting.Picker(languages, "es")), onBack = {})
        }

        screen.assertTextFits()
    }

    // Wallpaper colors (RC-63).

    @Test
    fun wallpaperSwitch_phoneHasNoSuchColors_isNotShownEvenWhenOn() = runComposeUiTest {
        setContent {
            SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, matchWallpaper = true), onBack = {}, offersWallpaperColors = false)
        }

        onNodeWithText(getString(Res.string.settings_match_wallpaper)).assertDoesNotExist()
    }

    @Test
    fun wallpaperSwitch_tapped_reportsTheNewChoice() = runComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setContent {
            SettingsScreen(
                SettingsUiState(ThemeMode.SYSTEM),
                onBack = {},
                offersWallpaperColors = true,
                onMatchWallpaperChange = { changes += it },
            )
        }

        onNodeWithText(getString(Res.string.settings_match_wallpaper)).performScrollTo().assertIsOff().performClick()

        assertEquals(listOf(true), changes)
        onNodeWithText(getString(Res.string.settings_match_wallpaper_hint)).assertExists()
    }

    @Test
    fun wallpaperSwitch_savedAsOn_isOn() = runComposeUiTest {
        setContent {
            SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, matchWallpaper = true), onBack = {}, offersWallpaperColors = true)
        }

        onNodeWithText(getString(Res.string.settings_match_wallpaper)).assertIsOn()
    }

    @Test
    fun wallpaperSwitch_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                SettingsScreen(SettingsUiState(ThemeMode.SYSTEM), onBack = {}, offersWallpaperColors = true)
            }
        }

        assertNoTextCutOff()
    }

    @Test
    fun wallpaperSwitch_longerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText {
            SettingsScreen(SettingsUiState(ThemeMode.SYSTEM), onBack = {}, offersWallpaperColors = true)
        }

        screen.assertTextFits()
    }

    // Notifications (RC-41).

    private val everyNotificationSetting = listOf(
        NotificationSetting.SignedOut,
        NotificationSetting.Choices(recipeUpdates = false),
        NotificationSetting.Choices(recipeUpdates = true),
        NotificationSetting.Choices(recipeUpdates = true, blocked = true),
        NotificationSetting.Choices(recipeUpdates = false, email = EmailSetting.Choice(on = true, address = "ada@example.com")),
        NotificationSetting.Choices(
            recipeUpdates = false,
            email = EmailSetting.Choice(on = false, address = "ada@example.com", error = DataError.Network),
        ),
        NotificationSetting.Choices(recipeUpdates = false, email = EmailSetting.LoadFailed(DataError.Server)),
    )

    @Test
    fun notifications_signedOut_saysToSignIn() = runComposeUiTest {
        setContent { SettingsScreen(SettingsUiState(notifications = NotificationSetting.SignedOut), onBack = {}) }

        onNodeWithText(getString(Res.string.settings_notifications_signed_out)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.settings_recipe_updates)).assertDoesNotExist()
    }

    @Test
    fun recipeUpdatesSwitch_tapped_reportsTheNewChoice() = runComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setContent {
            SettingsScreen(
                SettingsUiState(notifications = NotificationSetting.Choices(recipeUpdates = false)),
                onBack = {},
                onRecipeUpdatesChange = { changes += it },
            )
        }

        onNodeWithText(getString(Res.string.settings_recipe_updates)).performScrollTo().assertIsOff().performClick()

        assertEquals(listOf(true), changes)
        onNodeWithText(getString(Res.string.settings_notifications_blocked)).assertDoesNotExist()
    }

    @Test
    fun recipeUpdatesSwitch_blockedByThePhone_saysSoAndOpensItsSettings() = runComposeUiTest {
        var opened = 0
        setContent {
            SettingsScreen(
                SettingsUiState(notifications = NotificationSetting.Choices(recipeUpdates = true, blocked = true)),
                onBack = {},
                onOpenNotificationSettings = { opened++ },
            )
        }

        onNodeWithText(getString(Res.string.settings_notifications_open_phone)).performScrollTo().performClick()

        assertEquals(1, opened)
        onNodeWithText(getString(Res.string.settings_recipe_updates)).assertIsOn()
        onNodeWithText(getString(Res.string.settings_notifications_blocked)).assertExists()
    }

    @Test
    fun notifications_everyStateAt200Percent_cutsNoTextOff() = runComposeUiTest {
        var setting by mutableStateOf(everyNotificationSetting.first())
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, notifications = setting), onBack = {})
            }
        }

        everyNotificationSetting.forEach {
            setting = it
            assertNoTextCutOff()
        }
    }

    @Test
    fun notifications_everyStateInLongerText_textFits() = runComposeUiTest {
        var setting by mutableStateOf(everyNotificationSetting.first())
        val screen = setContentInLongerText {
            SettingsScreen(SettingsUiState(ThemeMode.SYSTEM, notifications = setting), onBack = {})
        }

        everyNotificationSetting.forEach {
            setting = it
            screen.assertTextFits()
        }
    }

    // By email (RC-42).

    private fun withEmail(email: EmailSetting?) = SettingsUiState(notifications = NotificationSetting.Choices(recipeUpdates = true, email = email))

    @Test
    fun emailSwitch_tapped_reportsTheNewChoice() = runComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setContent {
            SettingsScreen(
                withEmail(EmailSetting.Choice(on = false, address = "ada@example.com")),
                onBack = {},
                onRecipeUpdateEmailsChange = { changes += it },
            )
        }

        onNodeWithText(getString(Res.string.settings_email_recipe_updates)).performScrollTo().assertIsOff().performClick()

        assertEquals(listOf(true), changes)
        onNodeWithText(getString(Res.string.settings_email_recipe_updates_hint, "ada@example.com")).assertExists()
    }

    @Test
    fun emailSwitch_saving_cannotBeTapped() = runComposeUiTest {
        setContent {
            SettingsScreen(withEmail(EmailSetting.Choice(on = true, address = "ada@example.com", saving = true)), onBack = {})
        }

        onNodeWithText(getString(Res.string.settings_email_recipe_updates)).assertIsOn().assertIsNotEnabled()
    }

    @Test
    fun emailSwitch_saveFailed_saysWhy() = runComposeUiTest {
        setContent {
            SettingsScreen(
                withEmail(EmailSetting.Choice(on = false, address = "ada@example.com", error = DataError.Network)),
                onBack = {},
            )
        }

        onNodeWithText(getString(Res.string.settings_email_error_network)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun emailSetting_loadFailed_offersToTryAgain() = runComposeUiTest {
        var retries = 0
        setContent {
            SettingsScreen(withEmail(EmailSetting.LoadFailed(DataError.Server)), onBack = {}, onRetryEmails = { retries++ })
        }

        onNodeWithText(getString(Res.string.settings_email_retry)).performScrollTo().performClick()

        assertEquals(1, retries)
        onNodeWithText(getString(Res.string.settings_email_error_server)).assertExists()
    }

    @Test
    fun emailSetting_notOffered_showsNoSwitch() = runComposeUiTest {
        setContent { SettingsScreen(withEmail(null), onBack = {}) }

        onNodeWithText(getString(Res.string.settings_email_recipe_updates)).assertDoesNotExist()
    }
}
