package io.github.rayzordragon.recipecatalog.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.preferredLanguages
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString

/**
 * [AppLanguage] for iOS: the app's page in the Settings app has its language.
 * iOS restarts the app when it changes there, and the chosen language is then
 * first in `NSLocale.preferredLanguages`, which Compose resources follow.
 */
class IosAppLanguage : AppLanguage {
    override val languages: List<String> = APP_LANGUAGES

    override val setInPhoneSettings: Boolean = true

    override val opensLanguagePage: Boolean = false

    override val chosen: StateFlow<String?> = MutableStateFlow(null)

    override fun current(): String = NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"

    /** Not used: only the Settings app changes it. */
    override fun choose(languageTag: String?) = Unit

    override fun openPhoneSettings() {
        val settings = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(settings, options = emptyMap<Any?, Any>(), completionHandler = null)
    }
}
