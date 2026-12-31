package io.github.rayzordragon.recipecatalog.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.EmailSettings
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.NotificationRepository
import io.github.rayzordragon.recipecatalog.data.SettingsRepository
import io.github.rayzordragon.recipecatalog.data.ThemeMode
import io.github.rayzordragon.recipecatalog.data.UserRepository
import io.github.rayzordragon.recipecatalog.platform.AppLanguage
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.platform.LanguageNames
import io.github.rayzordragon.recipecatalog.platform.PushNotifications
import io.github.rayzordragon.recipecatalog.platform.label
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * What the Settings screen shows.
 *
 * @property themeMode the saved theme, or null until it has been read.
 * @property language how the app's language is changed, or null while there's only one.
 * @property notifications the notification choices, or null until they have been read.
 * @property matchWallpaper whether the wallpaper's colors are chosen (RC-63), which the screen shows only on phones that have them.
 */
data class SettingsUiState(
    val themeMode: ThemeMode? = null,
    val language: LanguageSetting? = null,
    val notifications: NotificationSetting? = null,
    val matchWallpaper: Boolean = false,
)

/** Which notifications the signed-in user gets on this phone (RC-41). */
sealed interface NotificationSetting {
    /** Notifications are about the user's own recipes, so there are none to choose. */
    data object SignedOut : NotificationSetting

    /**
     * @property recipeUpdates whether the user wants to know when someone edits a recipe theirs use.
     * @property blocked they do, but the phone's settings don't let the app show notifications.
     * @property email the same by email, or null while it's unknown or can't be offered.
     */
    data class Choices(
        val recipeUpdates: Boolean,
        val blocked: Boolean = false,
        val email: EmailSetting? = null,
    ) : NotificationSetting
}

/** "Recipe updates" by email (RC-42). Unlike the rest it's kept on the server, for all of the user's phones. */
sealed interface EmailSetting {
    /** Couldn't be loaded because of [error]. */
    data class LoadFailed(val error: DataError) : EmailSetting

    /**
     * @property on whether the user gets the emails.
     * @property address where they go.
     * @property saving a change is on its way to the server.
     * @property error why the last change wasn't saved, or null.
     */
    data class Choice(
        val on: Boolean,
        val address: String,
        val saving: Boolean = false,
        val error: DataError? = null,
    ) : EmailSetting
}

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
    private val authService: AuthService,
    private val notifications: NotificationRepository,
    private val push: PushNotifications,
    private val users: UserRepository,
) : ViewModel() {

    private val userId = MutableStateFlow(authService.currentUser()?.id)
    private val userSubscription = authService.observeUser { userId.value = it?.id }

    /** Whether the phone allows notifications; true until it has said, and while its question is open. */
    private val allowed = MutableStateFlow(true)
    private var askingPermission = false

    private val email = MutableStateFlow<EmailSetting?>(null)
    private var emailJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val notificationSetting: Flow<NotificationSetting> = userId.flatMapLatest { userId ->
        if (userId == null) {
            flowOf(NotificationSetting.SignedOut)
        } else {
            combine(notifications.recipeUpdates(userId), allowed, email) { on, allowed, email ->
                NotificationSetting.Choices(recipeUpdates = on == true, blocked = on == true && !allowed, email)
            }
        }
    }

    val uiState: StateFlow<SettingsUiState> =
        combine(settings.themeMode, settings.matchWallpaper, appLanguage.chosen, notificationSetting) { mode, wallpaper, chosen, notifications ->
            SettingsUiState(mode, languageSetting(chosen), notifications, wallpaper)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState())

    init {
        viewModelScope.launch {
            userId.collect {
                emailJob?.cancel()
                email.value = null
                refreshEmails()
            }
        }
    }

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

    /** Saves whether the app takes its colors from the wallpaper; it changes as soon as it's stored. */
    fun setMatchWallpaper(on: Boolean) {
        viewModelScope.launch {
            try {
                settings.setMatchWallpaper(on)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The file couldn't be written: the switch keeps showing what's saved.
            }
        }
    }

    /** Shows the app in the language with [tag], or in the phone's for null. */
    fun selectLanguage(tag: String?) = appLanguage.choose(tag)

    /** Opens the phone's setting for the app's language. */
    fun openLanguageSettings() = appLanguage.openPhoneSettings()

    /** Checks again whether the phone allows notifications: call it whenever the screen is back in front. */
    fun refreshNotificationPermission() {
        if (askingPermission) return
        viewModelScope.launch { allowed.value = push.allowed() }
    }

    /**
     * Turns "Recipe updates" on or off for the signed-in user on this phone.
     * Turning it on has the phone ask for permission, if it hasn't yet.
     */
    fun setRecipeUpdates(on: Boolean) {
        val userId = userId.value ?: return
        viewModelScope.launch {
            try {
                notifications.setRecipeUpdates(userId, on)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The file couldn't be written: the switch keeps showing what's saved.
                return@launch
            }
            if (!on || askingPermission) return@launch
            askingPermission = true
            try {
                allowed.value = true
                push.requestPermission()
            } finally {
                askingPermission = false
            }
            allowed.value = push.allowed()
        }
    }

    /**
     * Loads the email choice again: call it whenever the screen is back in
     * front, since an unsubscribe link may have changed it. Also the retry
     * after a failure.
     */
    fun refreshEmails() {
        if (userId.value == null || emailJob?.isActive == true) return
        emailJob = viewModelScope.launch {
            try {
                email.value = users.emailSettings()?.toSetting()
            } catch (e: DataException) {
                // What was loaded before stays; it's still the best guess.
                if (email.value !is EmailSetting.Choice) email.value = EmailSetting.LoadFailed(e.error)
            }
        }
    }

    /** Turns "Recipe updates" by email on or off for the signed-in user. */
    fun setRecipeUpdateEmails(on: Boolean) {
        val before = email.value as? EmailSetting.Choice ?: return
        if (before.saving) return
        // Its answer could be from before this change.
        emailJob?.cancel()
        email.value = before.copy(on = on, saving = true, error = null)
        emailJob = viewModelScope.launch {
            email.value = try {
                users.setRecipeUpdateEmails(on).toSetting()
            } catch (e: DataException) {
                before.copy(error = e.error)
            }
        }
    }

    /** Null when there's nothing to offer: no address to send to. */
    private fun EmailSettings.toSetting(): EmailSetting? = address?.let { EmailSetting.Choice(recipeUpdates, it) }

    /** Opens the phone's settings for the app's notifications. */
    fun openNotificationSettings() = push.openPhoneSettings()

    override fun onCleared() = userSubscription.cancel()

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
