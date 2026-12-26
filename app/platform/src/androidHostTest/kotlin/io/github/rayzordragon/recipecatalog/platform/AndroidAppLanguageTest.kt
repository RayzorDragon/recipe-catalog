package io.github.rayzordragon.recipecatalog.platform

import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import android.provider.Settings
import android.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The app's own choice on Android 12 and older, and the phone's setting from Android 13 (RC-66). */
@RunWith(AndroidJUnit4::class)
class AndroidAppLanguageTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val phoneLocales = LocaleList.getDefault()

    @AfterTest
    fun tearDown() {
        LocaleList.setDefault(phoneLocales)
    }

    @Test
    @Config(sdk = [30])
    fun choose_olderAndroid_isKeptForTheNextStart() {
        AndroidAppLanguage(application).choose("es")

        val restarted = AndroidAppLanguage(application)

        assertEquals("es", restarted.chosen.value)
    }

    @Test
    @Config(sdk = [30])
    fun applyTo_spanishChosen_putsTheActivityAndProcessInSpanish() {
        val activity = ContextThemeWrapper(application, 0)
        val appLanguage = AndroidAppLanguage(application).apply { choose("es") }

        appLanguage.applyTo(activity)

        assertEquals("es", activity.resources.configuration.locales[0].language)
        assertEquals("es", Locale.getDefault().language)
    }

    @Test
    @Config(sdk = [30])
    fun applyTo_choiceCleared_goesBackToThePhonesLanguage() {
        val appLanguage = AndroidAppLanguage(application).apply { choose("es") }
        appLanguage.applyTo(ContextThemeWrapper(application, 0))
        appLanguage.choose(null)
        val activity = ContextThemeWrapper(application, 0)

        appLanguage.applyTo(activity)

        assertEquals("en", activity.resources.configuration.locales[0].language)
        assertEquals("en", Locale.getDefault().language)
    }

    @Test
    @Config(sdk = [30])
    fun current_spanishChosen_isSpanish() {
        val appLanguage = AndroidAppLanguage(application).apply { choose("es") }
        appLanguage.applyTo(ContextThemeWrapper(application, 0))

        val current = appLanguage.current()

        assertEquals("es", current)
    }

    @Test
    fun current_appHasNoTextInThePhonesFirstLanguage_isStillThatLanguage() {
        LocaleList.setDefault(LocaleList.forLanguageTags("fr-CA,en-US"))

        val current = AndroidAppLanguage(application).current()

        assertEquals("fr-CA", current)
    }

    @Test
    @Config(sdk = [33])
    fun init_choiceFromOlderAndroid_movesToThePhonesSetting() {
        val preferences = application.getSharedPreferences("app_language", Context.MODE_PRIVATE)
        preferences.edit().putString("language", "es").commit()

        val appLanguage = AndroidAppLanguage(application)

        assertEquals("es", application.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())
        assertNull(appLanguage.chosen.value)
        assertNull(preferences.getString("language", null))
    }

    @Test
    @Config(sdk = [33])
    fun openPhoneSettings_android13_opensThisAppsLanguagePage() {
        val appLanguage = AndroidAppLanguage(application)

        appLanguage.openPhoneSettings()

        val intent = shadowOf(application).nextStartedActivity
        assertEquals(Settings.ACTION_APP_LOCALE_SETTINGS, intent.action)
        assertEquals("package:${application.packageName}", intent.dataString)
    }
}
