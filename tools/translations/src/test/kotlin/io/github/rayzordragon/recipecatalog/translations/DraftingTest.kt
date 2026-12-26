package io.github.rayzordragon.recipecatalog.translations

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DraftingTest {

    private val title = english("title", "Title")

    @Test
    fun draft_newString_isTranslatedAndNeedsReview() {
        val translator = FakeTranslator()

        val result = Drafting(translator).draft(listOf(title), Translations(), Language.SPANISH)

        assertEquals(unreviewed("Title", "T:Title"), result.translations.strings[title.id])
        assertEquals(listOf(title), translator.requests.single())
    }

    @Test
    fun draft_reviewedString_isNeverSentOrReplaced() {
        val translator = FakeTranslator()
        val existing = translations(title.id to reviewed("Title", "Título"))

        val result = Drafting(translator).draft(listOf(title), existing, Language.SPANISH)

        assertEquals(existing, result.translations)
        assertEquals(emptyList(), translator.requests)
    }

    @Test
    fun draft_reviewedStringWhoseEnglishChanged_keepsTheWordingAndAddsASuggestion() {
        val existing = translations(title.id to reviewed("Old", "Viejo"))

        val result = Drafting(FakeTranslator()).draft(listOf(title), existing, Language.SPANISH)

        val expected = Translation("Old", "Viejo", ReviewStatus.ENGLISH_CHANGED, Suggestion("Title", "T:Title"))
        assertEquals(expected, result.translations.strings[title.id])
    }

    @Test
    fun draft_englishChangesTwiceAfterReview_stillKeepsTheWording() {
        val existing = translations(
            title.id to Translation("Old", "Viejo", ReviewStatus.ENGLISH_CHANGED, Suggestion("Older", "Más viejo")),
        )

        val result = Drafting(FakeTranslator()).draft(listOf(title), existing, Language.SPANISH)

        val expected = Translation("Old", "Viejo", ReviewStatus.ENGLISH_CHANGED, Suggestion("Title", "T:Title"))
        assertEquals(expected, result.translations.strings[title.id])
    }

    @Test
    fun draft_unreviewedStringWhoseEnglishChanged_isReplaced() {
        val existing = translations(title.id to unreviewed("Old", "Viejo"))

        val result = Drafting(FakeTranslator()).draft(listOf(title), existing, Language.SPANISH)

        assertEquals(unreviewed("Title", "T:Title"), result.translations.strings[title.id])
    }

    @Test
    fun draft_brokenAnswer_isAskedAgain() {
        val by = english("by", "By %1\$s")
        val translator = FakeTranslator { attempt, _ -> if (attempt == 1) "Por" else "Por %1\$s" }

        val result = Drafting(translator).draft(listOf(title.copy(text = "T %1\$s"), by), Translations(), Language.SPANISH)

        assertEquals("Por %1\$s", result.translations.strings[by.id]?.text)
        assertEquals(emptyMap(), result.failed)
    }

    @Test
    fun draft_answerStaysBrokenOrMissing_reportsItAndKeepsTheRest() {
        val by = english("by", "By %1\$s")
        val gone = english("gone", "Gone")
        val translator = FakeTranslator { _, source ->
            when (source) {
                by -> "Por"
                gone -> null
                else -> "Título"
            }
        }

        val result = Drafting(translator).draft(listOf(title, by, gone), Translations(), Language.SPANISH)

        assertEquals(setOf(title.id), result.translations.strings.keys)
        assertEquals(setOf(by.id, gone.id), result.failed.keys)
        assertEquals(1, result.drafted)
    }

    @Test
    fun draft_moreThanABatch_keepsPluralFormsTogetherAndPassesEarlierWording() {
        val cups = listOf(english("cup", "cup", "one"), english("cup", "cups", "other"))
        val translator = FakeTranslator()

        Drafting(translator, batchSize = 2).draft(listOf(title) + cups, Translations(), Language.SPANISH)

        assertEquals(listOf(listOf(title), cups), translator.requests)
        assertEquals(mapOf("Title" to "T:Title"), translator.examples.last())
    }

    @Test
    fun draft_stopsHalfway_hasReportedTheBatchesBefore() {
        val saved = mutableListOf<Translations>()
        val translator = FakeTranslator { attempt, _ -> if (attempt == 1) "Uno" else throw TranslatorException("offline") }

        assertFailsWith<TranslatorException> {
            Drafting(translator, batchSize = 1).draft(listOf(title, english("b", "B")), Translations(), Language.SPANISH, saved::add)
        }

        assertEquals(setOf(title.id), saved.last().strings.keys)
    }
}
