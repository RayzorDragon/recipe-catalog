package io.github.rayzordragon.recipecatalog.translations

import java.io.File

/** Writes a language's Compose resources from its translations. */
object AppResources {

    /**
     * A module's strings.xml, or null if it has no translations. A string
     * without a usable translation is left out, so the app shows the English.
     */
    fun render(english: List<EnglishString>, translations: Translations, language: Language): String? {
        val entries = english.groupBy { it.name }.mapNotNull { (name, forms) ->
            val texts = forms.associateWith { source ->
                translations.strings[source.id]?.text?.takeIf { TranslationCheck.problem(source, it, language) == null }
            }
            // A plural needs all its forms: half a translation would mix two languages.
            if (texts.values.any { it == null }) return@mapNotNull null
            if (forms.first().quantity == null) {
                """    <string name="$name">${escape(texts.values.first()!!)}</string>"""
            } else {
                texts.entries.joinToString("\n", """    <plurals name="$name">""" + "\n", "\n    </plurals>") { (source, text) ->
                    """        <item quantity="${source.quantity}">${escape(text!!)}</item>"""
                }
            }
        }
        if (entries.isEmpty()) return null
        return entries.joinToString(
            separator = "\n",
            prefix = "<!-- Generated from translations/${language.tag}.json by :tools:translations. Don't edit; see translations/README.md. -->\n<resources>\n",
            postfix = "\n</resources>\n",
        )
    }

    /** The files a language should have, with their content. */
    fun files(modules: List<ResourceModule>, translations: Translations, language: Language): Map<File, String> =
        modules.mapNotNull { module ->
            render(module.strings, translations, language)
                ?.let { File(module.composeResources, "${language.resourceFolder}/strings.xml") to it }
        }.toMap()

    /** The languages the app offers, from `APP_LANGUAGES`. Others are drafted and reviewed but not in the app yet. */
    fun appLanguages(root: File): Set<String> {
        val source = File(root, APP_LANGUAGE_FILE).readText()
        val list = Regex("""APP_LANGUAGES = listOf\(([^)]*)\)""").find(source)
            ?: error("Found no APP_LANGUAGES in $APP_LANGUAGE_FILE")
        return Regex(""""([^"]+)"""").findAll(list.groupValues[1]).map { it.groupValues[1] }.toSet()
    }

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private const val APP_LANGUAGE_FILE =
        "app/platform/src/commonMain/kotlin/io/github/rayzordragon/recipecatalog/platform/AppLanguage.kt"
}
