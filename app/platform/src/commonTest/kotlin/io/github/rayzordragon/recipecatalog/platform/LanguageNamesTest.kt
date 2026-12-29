package io.github.rayzordragon.recipecatalog.platform

import io.github.rayzordragon.recipecatalog.testing.FakeLanguageNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LanguageNamesTest {

    @Test
    fun label_spanishInAnEnglishApp_givesBothNamesCapitalized() {
        val names = FakeLanguageNames(appLanguage = "en-US")

        val label = names.label("es")

        assertEquals(LanguageLabel("es", "Español", "Spanish"), label)
    }

    @Test
    fun label_appLanguageItself_givesOneName() {
        val names = FakeLanguageNames(appLanguage = "en-GB")

        val label = names.label("en")

        assertEquals(LanguageLabel("en", "English", null), label)
    }

    @Test
    fun label_languageThePhoneCantName_isNull() {
        val names = FakeLanguageNames()

        val label = names.label("xx")

        assertNull(label)
    }

    @Test
    fun recipeLanguages_englishApp_listsEveryOfferedLanguageByName() {
        val names = FakeLanguageNames(appLanguage = "en-US")

        val languages = names.recipeLanguages()

        assertEquals(
            listOf("English", "Español", "Filipino", "Français", "Português (Brasil)"),
            languages.map { it.name },
        )
        assertEquals(listOf("en", "es", "fil", "fr", "pt-BR"), languages.map { it.tag })
    }

    @Test
    fun newRecipeLanguage_appLanguageWithAnOfferedRegion_startsInThatRegion() {
        val names = FakeLanguageNames(appLanguage = "pt-BR")

        val language = names.newRecipeLanguage()

        assertEquals("pt-BR", language)
    }

    @Test
    fun newRecipeLanguage_appLanguageWithAnotherRegion_startsInTheLanguage() {
        val names = FakeLanguageNames(appLanguage = "es-MX")

        val language = names.newRecipeLanguage()

        assertEquals("es", language)
    }

    @Test
    fun newRecipeLanguage_appLanguageNotOffered_startsInEnglish() {
        val starts = listOf("de-DE", "pt-PT").map { FakeLanguageNames(appLanguage = it).newRecipeLanguage() }

        assertEquals(listOf("en", "en"), starts)
    }

    @Test
    fun recipeLanguageFor_phoneLanguages_findsTheOfferedOneOrNone() {
        val languages = listOf("es-MX", "fil-PH", "pt-br", "en", "pt-PT", "de").map(::recipeLanguageFor)

        assertEquals(listOf("es", "fil", "pt-BR", "en", null, null), languages)
    }

    @Test
    fun matches_eitherNameInAnyCase_isTrue() {
        val spanish = LanguageLabel("es", "Español", "Spanish")

        val results = listOf("españ", "SPAN", " spanish ").map(spanish::matches)

        assertEquals(listOf(true, true, true), results)
    }

    @Test
    fun matches_codeWithRegion_isFalse() {
        val spanish = LanguageLabel("es", "Español", "Spanish")

        val byCode = spanish.matches("es-MX")

        assertFalse(byCode)
    }

    @Test
    fun matches_emptySearch_isTrue() {
        val spanish = LanguageLabel("es", "Español", "Spanish")

        val shown = spanish.matches("  ")

        assertTrue(shown)
    }
}
