package io.github.rayzordragon.recipecatalog.recipes

import kotlin.test.Test
import kotlin.test.assertEquals

class RecipeDetailsDraftTest {

    @Test
    fun from_storedMinutes_splitsIntoHoursAndMinutes() {
        val minutes = listOf(null, 0, 45, 60, 90, 720)

        val drafts = minutes.map(DurationDraft::from)

        assertEquals(
            listOf(
                DurationDraft(),
                DurationDraft(minutes = "0"),
                DurationDraft(minutes = "45"),
                DurationDraft(hours = "1"),
                DurationDraft(hours = "1", minutes = "30"),
                DurationDraft(hours = "12"),
            ),
            drafts,
        )
    }

    @Test
    fun totalMinutes_hoursAndMinutesTyped_addsThemUp() {
        val drafts = listOf(
            DurationDraft(hours = "1", minutes = "30"),
            DurationDraft(hours = " 2 "),
            DurationDraft(minutes = "90"),
            DurationDraft(minutes = "0"),
        )

        val minutes = drafts.map(DurationDraft::totalMinutes)

        assertEquals(listOf(90, 120, 90, 0), minutes)
    }

    @Test
    fun totalMinutes_notWholeNumbers_isNullAndInvalid() {
        val drafts = listOf(
            DurationDraft(hours = "1.5"),
            DurationDraft(minutes = "-5"),
            DurationDraft(hours = "an hour"),
            DurationDraft(hours = "100000"),
        )

        val valid = drafts.map { it.totalMinutes to it.isValid }

        assertEquals(List(4) { null to false }, valid)
    }

    @Test
    fun suggestTags_typedText_matchesAnywhereWithThoseStartingWithItFirst() {
        val known = listOf("bread", "dessert", "quick dessert", "weeknight")

        val suggestions = suggestTags(" DES", known, added = emptyList())

        assertEquals(listOf("dessert", "quick dessert"), suggestions)
    }

    @Test
    fun suggestTags_nothingTyped_suggestsNothing() {
        val known = listOf("bread", "dessert")

        val suggestions = suggestTags("  ", known, added = emptyList())

        assertEquals(emptyList(), suggestions)
    }
}
