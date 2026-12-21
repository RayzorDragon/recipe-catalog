package io.github.rayzordragon.recipecatalog.platform

import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleIdentifier
import platform.Foundation.preferredLanguages

/** [LanguageNames] from `NSLocale`. */
class IosLanguageNames : LanguageNames {
    /** The first language in the phone's list, as Compose resources pick the app's strings. */
    override val appLanguage: String
        get() = NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"

    override fun nameOf(languageTag: String, inLanguage: String): String? {
        val identifier = languageTag.replace('-', '_')
        val name = NSLocale(localeIdentifier = inLanguage.replace('-', '_'))
            .displayNameForKey(NSLocaleIdentifier, identifier)
        // With no data for a language, NSLocale has no name or echoes the code.
        return name?.takeUnless { it.isBlank() || it.equals(identifier, ignoreCase = true) || it.equals(languageTag, ignoreCase = true) }
    }
}
