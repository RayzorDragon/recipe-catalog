package io.github.rayzordragon.recipecatalog.translations

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Checks this repository's own strings and translation files. */
class ProjectTranslationsTest {

    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
    private val modules = EnglishStrings.findModules(root)
    private val english = modules.flatMap { it.strings }

    @Test
    fun englishStrings_everyModule_haveANoteForTranslators() {
        val withoutNote = english.filter { it.note == null }.map { it.id }

        assertEquals(emptyList(), withoutNote, "Each string needs a comment right above it that tells translators where it appears")
    }

    @Test
    fun englishStrings_pluralForms_areTheOnesEveryLanguageHas() {
        val others = english.filter { it.quantity !in setOf(null, "one", "other") }.map { it.id }

        assertEquals(emptyList(), others, "The tool translates each English form, so a new one needs Language to say how it's used")
    }

    @Test
    fun translations_everyLanguage_wouldShowCorrectly() {
        val problems = Language.entries.flatMap { language ->
            val strings = Translations.load(root, language).strings
            // Text for an older English version is left out of the app until it's redone.
            english.filter { strings[it.id]?.english == it.text }.mapNotNull { source ->
                TranslationCheck.problem(source, strings.getValue(source.id).text, language)?.let { "${language.tag} ${source.id}: $it" }
            }
        }

        assertEquals(emptyList(), problems)
    }

    @Test
    fun appResources_everyOfferedLanguage_matchTheTranslationFiles() {
        val offered = AppResources.appLanguages(root)

        val outdated = Language.entries.filter { it.tag in offered }.flatMap { language ->
            AppResources.files(modules, Translations.load(root, language), language)
                .filter { (file, content) -> !file.exists() || file.readText() != content }
                .map { (file, _) -> file.relativeTo(root).path }
        }

        assertEquals(emptyList(), outdated, "Run ./gradlew :tools:translations:run --args=\"resources\"; edit translations/, not these files")
    }
}
