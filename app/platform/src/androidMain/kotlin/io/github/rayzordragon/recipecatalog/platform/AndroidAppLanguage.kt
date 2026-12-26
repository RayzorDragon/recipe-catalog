package io.github.rayzordragon.recipecatalog.platform

import android.app.LocaleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import android.view.ContextThemeWrapper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * [AppLanguage] for Android. Android 13+ has a setting per app, which also
 * restarts the activity in the new language. Before that, the choice is kept
 * here and each activity puts it in place as it's created ([applyTo]).
 *
 * The choice is in SharedPreferences, not the settings DataStore, because
 * [applyTo] needs it at once, before the activity has any resources.
 *
 * Create one per process, in the `Application`.
 */
class AndroidAppLanguage(private val context: Context) : AppLanguage {

    private val preferences = context.getSharedPreferences("app_language", Context.MODE_PRIVATE)

    override val languages: List<String> = APP_LANGUAGES

    override val setInPhoneSettings: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    override val opensLanguagePage: Boolean = setInPhoneSettings

    private val _chosen = MutableStateFlow(preferences.getString(KEY_LANGUAGE, null))
    override val chosen: StateFlow<String?> = _chosen.asStateFlow()

    init {
        // A choice made before the phone was updated to Android 13, or restored
        // from an older phone's backup, moves to the phone's own setting.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            _chosen.value?.let { tag ->
                context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
                choose(null)
            }
        }
    }

    /**
     * The first of the process's languages. Android 13+ puts the app's own
     * setting there and [applyTo] a choice made in the app. `Locale.getDefault()`
     * can be a later one, when the app has no text in the first.
     */
    override fun current(): String = LocaleList.getDefault()[0].toLanguageTag()

    override fun choose(languageTag: String?) {
        preferences.edit().putString(KEY_LANGUAGE, languageTag).apply()
        _chosen.value = languageTag
    }

    /**
     * Puts the chosen language in place for [activity]; call it from
     * `attachBaseContext`. Without a choice it goes back to the phone's
     * languages. Does nothing on Android 13+, where the system does this.
     */
    fun applyTo(activity: ContextThemeWrapper) {
        if (setInPhoneSettings) return
        val phone = Resources.getSystem().configuration.locales
        val phoneLocales = List(phone.size()) { phone[it] }
        val locales = LocaleList(*(listOfNotNull(_chosen.value?.let(Locale::forLanguageTag)) + phoneLocales).distinct().toTypedArray())
        // Compose resources and java.util.Locale read the process's default.
        LocaleList.setDefault(locales)
        activity.applyOverrideConfiguration(Configuration().apply { setLocales(locales) })
    }

    override fun openPhoneSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            open(Settings.ACTION_APP_LOCALE_SETTINGS)
        } catch (_: ActivityNotFoundException) {
            // Some phones leave that screen out; the app's own page links to its language.
            open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        }
    }

    private fun open(action: String) {
        context.startActivity(
            Intent(action, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private companion object {
        const val KEY_LANGUAGE = "language"
    }
}
