package io.github.rayzordragon.recipecatalog.platform

import io.github.rayzordragon.recipecatalog.RECIPE_LANGUAGES
import io.github.rayzordragon.recipecatalog.Recipe

/**
 * Names of languages from the platform's own locale data (RC-108):
 * `java.util.Locale` on Android, `NSLocale` on iOS. People never see or type
 * language codes; they see these names. Each platform's entry point passes
 * one in (ADR 1, tier 1).
 */
interface LanguageNames {
    /** The language the app is shown in, as a BCP 47 tag such as `en-US`. */
    val appLanguage: String

    /**
     * The name of [languageTag] written in [inLanguage], such as "español"
     * for `es` in `es`, or null when the platform has no name for it.
     */
    fun nameOf(languageTag: String, inLanguage: String): String?
}

/**
 * A language as people see it: [name] written in the language itself
 * ("Español"), and [nameInAppLanguage] ("Spanish") when that differs.
 * [tag] is only what gets saved.
 */
data class LanguageLabel(val tag: String, val name: String, val nameInAppLanguage: String? = null) {
    /** Whether [query] is part of either name, ignoring case. */
    fun matches(query: String): Boolean {
        val wanted = query.trim()
        return name.contains(wanted, ignoreCase = true) ||
            nameInAppLanguage?.contains(wanted, ignoreCase = true) == true
    }
}

/** How [tag] is shown, or null when the platform knows no name for it. */
fun LanguageNames.label(tag: String): LanguageLabel? {
    val name = nameOf(tag, tag)?.capitalized() ?: return null
    val inApp = nameOf(tag, appLanguage)?.capitalized()?.takeIf { it != name }
    return LanguageLabel(tag, name, inApp)
}

/** The languages a recipe can be written in ([RECIPE_LANGUAGES]), by name. */
fun LanguageNames.recipeLanguages(): List<LanguageLabel> =
    RECIPE_LANGUAGES.mapNotNull(::label).sortedBy { it.name.lowercase() }

/**
 * The language a new recipe starts in: the app's language if it's offered,
 * matching the region when one is offered (`pt-BR`) and otherwise the
 * language alone (`es-MX` starts as `es`). [Recipe.DEFAULT_LANGUAGE] if not.
 */
fun LanguageNames.newRecipeLanguage(): String {
    val app = appLanguage
    val language = app.substringBefore('-')
    return RECIPE_LANGUAGES.firstOrNull { it.equals(app, ignoreCase = true) }
        ?: RECIPE_LANGUAGES.firstOrNull { it == language }
        ?: Recipe.DEFAULT_LANGUAGE
}

/** Locale data writes some names in lower case ("español"); a name on its own starts with a capital. */
private fun String.capitalized(): String = replaceFirstChar { it.uppercase() }
