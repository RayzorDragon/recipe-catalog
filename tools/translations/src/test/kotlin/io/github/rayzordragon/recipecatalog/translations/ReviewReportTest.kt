package io.github.rayzordragon.recipecatalog.translations

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReviewReportTest {

    @Test
    fun of_reviewedChangedAndMissingStrings_countsOnlyCurrentReviews() {
        val strings = listOf(english("a", "A"), english("b", "B new"), english("c", "C"), english("d", "D"))
        val translations = translations(
            "recipes/a" to reviewed("A", "a"),
            "recipes/b" to reviewed("B", "b"),
            "recipes/c" to unreviewed("C", "c"),
        )

        val progress = ReviewProgress.of(strings, translations, Language.SPANISH, inApp = false)

        assertEquals(listOf(4, 1, 2, 1), listOf(progress.total, progress.reviewed, progress.needsReview, progress.missing))
    }

    @Test
    fun markdown_twoLanguages_hasARowForEach() {
        val progress = Language.entries.map { ReviewProgress(it, total = 10, reviewed = 3, needsReview = 7, inApp = false) }

        val markdown = ReviewReport.markdown(progress)

        assertTrue("| Spanish | 7 | 3 of 10 | 0 | not yet |" in markdown, markdown)
        assertTrue("| Filipino | 7 | 3 of 10 | 0 | not yet |" in markdown, markdown)
    }

    @Test
    fun annotations_everythingReviewed_saysNothing() {
        val progress = listOf(ReviewProgress(Language.SPANISH, total = 10, reviewed = 10, needsReview = 0, inApp = true))

        val annotations = ReviewReport.annotations(progress)

        assertEquals("", annotations)
    }
}
