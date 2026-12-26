package io.github.rayzordragon.recipecatalog.translations

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppResourcesTest {

    @Test
    fun render_stringsAndPlurals_readsBackAsTheTranslations() {
        val strings = listOf(english("a", "A & B"), english("cup", "cup", "one"), english("cup", "cups", "other"))
        val translations = translations(
            "recipes/a" to unreviewed("A & B", "A <y> B & C"),
            "recipes/cup#one" to unreviewed("cup", "taza"),
            "recipes/cup#other" to reviewed("cups", "tazas"),
        )

        val xml = AppResources.render(strings, translations, Language.SPANISH)!!

        val read = EnglishStrings.parse(xml.substringAfter("-->").trim(), "recipes")
        assertEquals(listOf("A <y> B & C", "taza", "tazas"), read.map { it.text })
        assertEquals(strings.map { it.id }, read.map { it.id })
    }

    @Test
    fun render_missingOrNoLongerFittingTranslation_isLeftOutSoEnglishShows() {
        val strings = listOf(english("new", "New"), english("by", "By %1\$s"), english("ok", "OK"))
        val translations = translations("recipes/by" to reviewed("By", "Por"), "recipes/ok" to reviewed("OK", "Vale"))

        val xml = AppResources.render(strings, translations, Language.SPANISH)!!

        assertEquals(listOf("ok"), EnglishStrings.parse(xml.substringAfter("-->").trim(), "recipes").map { it.name })
    }

    @Test
    fun render_noTranslations_writesNoFile() {
        val xml = AppResources.render(listOf(english("a", "A")), Translations(), Language.SPANISH)

        assertNull(xml)
    }
}
