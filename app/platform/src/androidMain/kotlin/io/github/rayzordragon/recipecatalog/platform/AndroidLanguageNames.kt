package io.github.rayzordragon.recipecatalog.platform

import java.util.Locale

/** [LanguageNames] from `java.util.Locale`, which Android backs with ICU's locale data. */
class AndroidLanguageNames : LanguageNames {
    override val appLanguage: String
        get() = Locale.getDefault().toLanguageTag()

    override fun nameOf(languageTag: String, inLanguage: String): String? {
        val locale = Locale.forLanguageTag(languageTag)
        if (locale.language.isEmpty()) return null
        val name = locale.getDisplayName(Locale.forLanguageTag(inLanguage))
        // With no data for a language, Locale returns its code: that's no name.
        return name.takeUnless { it.isBlank() || it.equals(locale.language, ignoreCase = true) || it.equals(languageTag, ignoreCase = true) }
    }
}
