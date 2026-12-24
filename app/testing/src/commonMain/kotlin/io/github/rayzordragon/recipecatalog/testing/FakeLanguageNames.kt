package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.platform.LanguageNames

/**
 * Names for the offered languages written in English, Spanish and the
 * language itself, lower-cased where locale data does ("español"). Any other
 * pair has no name.
 */
class FakeLanguageNames(override var appLanguage: String = "en-US") : LanguageNames {

    override fun nameOf(languageTag: String, inLanguage: String): String? =
        NAMES[languageTag]?.get(inLanguage.substringBefore('-').takeIf { it in IN_LANGUAGES } ?: inLanguage)

    private companion object {
        val IN_LANGUAGES = setOf("en", "es")

        /** Tag to (language written in → name). The tag itself gives the name in its own language. */
        val NAMES: Map<String, Map<String, String>> = mapOf(
            "en" to mapOf("en" to "English", "es" to "inglés"),
            "es" to mapOf("es" to "español", "en" to "Spanish"),
            "fil" to mapOf("fil" to "Filipino", "en" to "Filipino", "es" to "filipino"),
            "fr" to mapOf("fr" to "français", "en" to "French", "es" to "francés"),
            "pt-BR" to mapOf("pt-BR" to "português (Brasil)", "en" to "Portuguese (Brazil)", "es" to "portugués (Brasil)"),
            "de" to mapOf("de" to "Deutsch", "en" to "German", "es" to "alemán"),
        )
    }
}
