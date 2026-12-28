package io.github.rayzordragon.recipecatalog.settings

import io.github.rayzordragon.recipecatalog.data.ThemeMode
import io.github.rayzordragon.recipecatalog.platform.AppLanguage
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.testing.FakeAppLanguage
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.github.rayzordragon.recipecatalog.testing.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.testing.FakeNotificationRepository
import io.github.rayzordragon.recipecatalog.testing.FakePushNotifications
import io.github.rayzordragon.recipecatalog.testing.FakeSettingsRepository
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertNull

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
        val viewModel = settingsViewModel(FakeSettingsRepository(ThemeMode.DARK))

        val state = viewModel.uiState.first { it.themeMode != null }

        assertEquals(ThemeMode.DARK, state.themeMode)
    }

    @Test
    fun selectThemeMode_light_savesAndShowsLight() = runTest {
        val settings = FakeSettingsRepository()
        val viewModel = settingsViewModel(settings)

        viewModel.selectThemeMode(ThemeMode.LIGHT)
        advanceUntilIdle()

        assertEquals(ThemeMode.LIGHT, settings.themeMode.value)
        assertEquals(ThemeMode.LIGHT, viewModel.uiState.first { it.themeMode != null }.themeMode)
    }

    @Test
    fun selectThemeMode_saveFails_keepsTheSavedChoice() = runTest {
        val settings = FakeSettingsRepository(ThemeMode.DARK, failWrites = true)
        val viewModel = settingsViewModel(settings)

        viewModel.selectThemeMode(ThemeMode.LIGHT)
        advanceUntilIdle()

        assertEquals(ThemeMode.DARK, viewModel.uiState.first { it.themeMode != null }.themeMode)
    }

    @Test
    fun uiState_oneLanguage_hidesTheLanguageSetting() = runTest {
        val viewModel = settingsViewModel(appLanguage = FakeAppLanguage(languages = listOf("en")))

        val state = viewModel.uiState.first { it.themeMode != null }

        assertNull(state.language)
    }

    @Test
    fun uiState_phoneHasTheSetting_opensItInstead() = runTest {
        val viewModel = settingsViewModel(appLanguage = FakeAppLanguage(setInPhoneSettings = true, opensLanguagePage = false))

        val state = viewModel.uiState.first { it.themeMode != null }

        assertEquals(LanguageSetting.InPhoneSettings(opensLanguagePage = false), state.language)
    }

    @Test
    fun uiState_appInEnglish_listsLanguagesByTheirOwnNames() = runTest {
        val viewModel = settingsViewModel(appLanguage = FakeAppLanguage(languages = listOf("es", "fil", "en"), chosen = "es"))

        val picker = viewModel.uiState.first { it.themeMode != null }.language as LanguageSetting.Picker

        assertEquals(listOf("English", "Español", "Filipino"), picker.languages.map(LanguageLabel::name))
        assertEquals("es", picker.chosen)
    }

    @Test
    fun selectLanguage_spanish_choosesAndShowsSpanish() = runTest {
        val appLanguage = FakeAppLanguage()
        val viewModel = settingsViewModel(appLanguage = appLanguage)

        viewModel.selectLanguage("es")

        assertEquals("es", appLanguage.chosen.value)
        val picker = viewModel.uiState.first { it.themeMode != null }.language as LanguageSetting.Picker
        assertEquals("es", picker.chosen)
    }

    @Test
    fun openLanguageSettings_called_opensThePhonesSettings() = runTest {
        val appLanguage = FakeAppLanguage(setInPhoneSettings = true)
        val viewModel = settingsViewModel(appLanguage = appLanguage)

        viewModel.openLanguageSettings()

        assertEquals(1, appLanguage.phoneSettingsOpened)
    }

    private fun settingsViewModel(
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        appLanguage: AppLanguage = FakeAppLanguage(),
        authService: FakeAuthService = FakeAuthService(),
        notifications: FakeNotificationRepository = FakeNotificationRepository(),
        push: FakePushNotifications = FakePushNotifications(),
    ) = SettingsViewModel(settings, appLanguage, FakeLanguageNames(), authService, notifications, push)

    private suspend fun SettingsViewModel.notifications() = uiState.first { it.themeMode != null }.notifications

    // Notifications (RC-41).

    private val ada = AuthUser("ada", "Ada", null)

    @Test
    fun uiState_signedOut_offersNoNotifications() = runTest {
        val viewModel = settingsViewModel(authService = FakeAuthService())

        val setting = viewModel.notifications()

        assertEquals(NotificationSetting.SignedOut, setting)
    }

    @Test
    fun uiState_signedInAndNotDecided_showsRecipeUpdatesOff() = runTest {
        val viewModel = settingsViewModel(authService = FakeAuthService(ada))

        val setting = viewModel.notifications()

        assertEquals(NotificationSetting.Choices(recipeUpdates = false), setting)
    }

    @Test
    fun setRecipeUpdates_onAndAllowed_savesItAfterThePhonesQuestion() = runTest {
        val notifications = FakeNotificationRepository()
        val push = FakePushNotifications(isAllowed = false, answer = true)
        val viewModel = settingsViewModel(authService = FakeAuthService(ada), notifications = notifications, push = push)

        viewModel.setRecipeUpdates(true)
        advanceUntilIdle()

        assertEquals(1, push.questions)
        assertEquals(mapOf("ada" to true), notifications.choices.value)
        assertEquals(NotificationSetting.Choices(recipeUpdates = true), viewModel.notifications())
    }

    @Test
    fun setRecipeUpdates_onButRefused_saysThePhoneBlocksThem() = runTest {
        val push = FakePushNotifications(isAllowed = false, answer = false)
        val viewModel = settingsViewModel(authService = FakeAuthService(ada), push = push)

        viewModel.setRecipeUpdates(true)
        advanceUntilIdle()

        assertEquals(NotificationSetting.Choices(recipeUpdates = true, blocked = true), viewModel.notifications())
    }

    @Test
    fun setRecipeUpdates_questionStillOpen_doesNotSayBlocked() = runTest {
        val answered = CompletableDeferred<Unit>()
        val push = FakePushNotifications(isAllowed = false, answer = false).apply { beforeAnswer = { answered.await() } }
        val viewModel = settingsViewModel(authService = FakeAuthService(ada), push = push)
        viewModel.refreshNotificationPermission()

        viewModel.setRecipeUpdates(true)
        viewModel.refreshNotificationPermission()

        assertEquals(NotificationSetting.Choices(recipeUpdates = true), viewModel.notifications())
        answered.complete(Unit)
    }

    @Test
    fun setRecipeUpdates_off_savesItWithoutAsking() = runTest {
        val notifications = FakeNotificationRepository("ada" to true)
        val push = FakePushNotifications(isAllowed = true)
        val viewModel = settingsViewModel(authService = FakeAuthService(ada), notifications = notifications, push = push)

        viewModel.setRecipeUpdates(false)
        advanceUntilIdle()

        assertEquals(mapOf("ada" to false), notifications.choices.value)
        assertEquals(0, push.questions)
    }

    @Test
    fun setRecipeUpdates_saveFails_keepsTheSavedChoiceAndAsksNothing() = runTest {
        val notifications = FakeNotificationRepository().apply { failWrites = true }
        val push = FakePushNotifications()
        val viewModel = settingsViewModel(authService = FakeAuthService(ada), notifications = notifications, push = push)

        viewModel.setRecipeUpdates(true)
        advanceUntilIdle()

        assertEquals(NotificationSetting.Choices(recipeUpdates = false), viewModel.notifications())
        assertEquals(0, push.questions)
    }

    @Test
    fun refreshNotificationPermission_allowedInThePhonesSettings_clearsTheWarning() = runTest {
        val push = FakePushNotifications(isAllowed = false)
        val viewModel = settingsViewModel(
            authService = FakeAuthService(ada),
            notifications = FakeNotificationRepository("ada" to true),
            push = push,
        )
        viewModel.refreshNotificationPermission()
        val before = viewModel.notifications()
        push.isAllowed = true

        viewModel.refreshNotificationPermission()

        assertEquals(NotificationSetting.Choices(recipeUpdates = true, blocked = true), before)
        assertEquals(NotificationSetting.Choices(recipeUpdates = true), viewModel.notifications())
    }

    @Test
    fun openNotificationSettings_called_opensThePhonesSettings() = runTest {
        val push = FakePushNotifications()
        val viewModel = settingsViewModel(push = push)

        viewModel.openNotificationSettings()

        assertEquals(1, push.phoneSettingsOpened)
    }
}
