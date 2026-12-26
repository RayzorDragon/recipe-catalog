package io.github.rayzordragon.recipecatalog.translations

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ReviewSheetTest {

    private val title = english("title", "Title")
    private val by = english("by", "By %1\$s")
    private val done = english("done", "Done")
    private val strings = listOf(title, by, done)
    private val existing = translations(
        title.id to unreviewed("Title", "Titulo"),
        by.id to unreviewed("By %1\$s", "Por %1\$s"),
        done.id to reviewed("Done", "Hecho"),
    )

    @Test
    fun export_mixOfStatuses_listsOnlyWhatNeedsReviewWithItsNote() {
        val rows = Csv.read(ReviewSheet.export(strings, existing))

        assertEquals(listOf(title.id, by.id), rows.drop(1).map { it.last() })
        assertEquals(listOf("Where title appears", "Title", "Titulo", "", "", "", title.id), rows[1])
    }

    @Test
    fun export_englishChangedAfterReview_showsTheSuggestionBesideTheWording() {
        val flagged = Translation("Old", "Viejo", ReviewStatus.ENGLISH_CHANGED, Suggestion("Title", "Título"))

        val rows = Csv.read(ReviewSheet.export(listOf(title), translations(title.id to flagged)))

        assertEquals(listOf("Title", "Viejo", "Título"), rows[1].subList(1, 4))
    }

    @Test
    fun import_yesAndBetterWording_marksBothReviewed() {
        val csv = answered(title.id to ("" to "Título"), by.id to ("Yes" to ""))

        val result = ReviewSheet.import(csv, strings, existing, Language.SPANISH)

        assertEquals(reviewed("Title", "Título"), result.translations.strings[title.id])
        assertEquals(reviewed("By %1\$s", "Por %1\$s"), result.translations.strings[by.id])
        assertEquals(1 to 1, result.approved to result.corrected)
    }

    @Test
    fun import_rowsLeftEmpty_stillNeedReview() {
        val csv = ReviewSheet.export(strings, existing)

        val result = ReviewSheet.import(csv, strings, existing, Language.SPANISH)

        assertEquals(existing, result.translations)
        assertTrue(result.skipped.isEmpty())
    }

    @Test
    fun import_betterWordingWithoutThePlaceholder_isSkippedWithTheReason() {
        val csv = answered(by.id to ("" to "Por"))

        val result = ReviewSheet.import(csv, strings, existing, Language.SPANISH)

        assertEquals(existing, result.translations)
        assertEquals("it's missing %1\$s", result.skipped[by.id])
    }

    @Test
    fun import_answerThatIsNotYes_isSkipped() {
        val csv = answered(title.id to ("no" to ""))

        val result = ReviewSheet.import(csv, strings, existing, Language.SPANISH)

        assertEquals(setOf(title.id), result.skipped.keys)
    }

    @Test
    fun import_sameFileTwice_changesNothingTheSecondTime() {
        val csv = answered(title.id to ("" to "Título"), by.id to ("yes" to ""))
        val once = ReviewSheet.import(csv, strings, existing, Language.SPANISH).translations

        val twice = ReviewSheet.import(csv, strings, once, Language.SPANISH)

        assertEquals(ImportResult(once, approved = 0, corrected = 0, skipped = emptyMap()), twice)
    }

    @Test
    fun import_oldSheetAfterANewerCorrection_keepsTheNewerWording() {
        val oldSheet = answered(title.id to ("yes" to ""))
        val corrected = Translations(existing.strings + (title.id to reviewed("Title", "Título")))

        val result = ReviewSheet.import(oldSheet, strings, corrected, Language.SPANISH)

        assertEquals(corrected, result.translations)
        assertEquals(setOf(title.id), result.skipped.keys)
    }

    @Test
    fun import_englishChangedSinceTheExport_isSkipped() {
        val csv = answered(title.id to ("yes" to ""))
        val changed = listOf(title.copy(text = "New title"), by, done)

        val result = ReviewSheet.import(csv, changed, existing, Language.SPANISH)

        assertEquals(ReviewStatus.NEEDS_REVIEW, result.translations.strings[title.id]?.status)
        assertEquals(setOf(title.id), result.skipped.keys)
    }

    @Test
    fun import_anotherSpreadsheet_isRefused() {
        assertFailsWith<IllegalArgumentException> {
            ReviewSheet.import("name,amount\nflour,2", strings, existing, Language.SPANISH)
        }
    }

    /** The exported sheet with ("looks good" to "better wording") filled in for some ids. */
    private fun answered(vararg answers: Pair<String, Pair<String, String>>): String {
        val rows = Csv.read(ReviewSheet.export(strings, existing))
        return Csv.write(
            rows.map { row ->
                val answer = answers.toMap()[row.last()] ?: return@map row
                row.subList(0, 4) + answer.first + answer.second + row.last()
            },
        )
    }
}
