package io.github.rayzordragon.recipecatalog.recipes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StepDraftTest {

    @Test
    fun splitIntoSteps_numberedAndBulletedLines_dropsTheNumberingAndBlankLines() {
        val pasted = "1. Preheat the oven.\n\n2) Butter the tin.\n3: Mix.\n• Bake.\n- Cool.\nStep 6: Slice.\nSTEP 7 - Serve."

        val steps = splitIntoSteps(pasted)

        assertEquals(listOf("Preheat the oven.", "Butter the tin.", "Mix.", "Bake.", "Cool.", "Slice.", "Serve."), steps)
    }

    @Test
    fun splitIntoSteps_stepHeadingsOnTheirOwnLines_dropsTheHeadings() {
        val pasted = "Step 1\r\nPreheat the oven.\r\nStep 2\r\nBake."

        val steps = splitIntoSteps(pasted)

        assertEquals(listOf("Preheat the oven.", "Bake."), steps)
    }

    @Test
    fun splitIntoSteps_numbersThatAreNotNumbering_keepsThem() {
        val pasted = "2.5 cups of flour go in.\n350°F for 20 minutes.\nStepping back, let it rest."

        val steps = splitIntoSteps(pasted)

        assertEquals(listOf("2.5 cups of flour go in.", "350°F for 20 minutes.", "Stepping back, let it rest."), steps)
    }

    @Test
    fun isMultiLinePaste_severalLinesPastedIntoTheMiddle_isTrue() {
        val old = "Preheat."

        val pasted = isMultiLinePaste(old, "Preheat.\nButter.\nBake.")

        assertTrue(pasted)
    }

    @Test
    fun isMultiLinePaste_typedReturn_isFalse() {
        val old = "Preheat.\nBake"

        val pasted = isMultiLinePaste(old, "Preheat.\nBake\n")

        assertFalse(pasted)
    }

    @Test
    fun isMultiLinePaste_pastedOneLine_isFalse() {
        val old = ""

        val pasted = isMultiLinePaste(old, "Preheat the oven.")

        assertFalse(pasted)
    }

    @Test
    fun isMultiLinePaste_pastedLinesThatAreOnlyNumbering_isFalse() {
        val old = "Bake."

        val pasted = isMultiLinePaste(old, "Bake.\n\nStep 2\n")

        assertFalse(pasted)
    }
}
