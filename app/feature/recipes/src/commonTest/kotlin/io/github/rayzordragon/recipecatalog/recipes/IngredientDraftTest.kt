package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Ingredient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IngredientDraftTest {

    @Test
    fun problem_nothingTyped_isNoneAndTheRowIsBlank() {
        val draft = IngredientDraft(key = 0)

        val problem = draft.problem(thousandsMark = ',')

        assertNull(problem)
        assertTrue(draft.isBlank)
    }

    @Test
    fun problem_amountWithoutName_isNameMissing() {
        val draft = IngredientDraft(key = 0, quantity = "2")

        val problem = draft.problem(thousandsMark = ',')

        assertEquals(IngredientProblem.NameMissing, problem)
    }

    @Test
    fun problem_linkedRecipeWithoutName_isNameMissing() {
        val draft = IngredientDraft(key = 0, recipeId = "crust")

        val problem = draft.problem(thousandsMark = ',')

        assertEquals(IngredientProblem.NameMissing, problem)
    }

    @Test
    fun problem_amountThatIsntOne_isBadQuantity() {
        val draft = IngredientDraft(key = 0, name = "flour", quantity = "lots")

        val problem = draft.problem(thousandsMark = ',')

        assertEquals(IngredientProblem.BadQuantity, problem)
    }

    @Test
    fun problem_unitWithoutAmount_isUnitWithoutQuantity() {
        val draft = IngredientDraft(key = 0, name = "flour", unit = "cup")

        val problem = draft.problem(thousandsMark = ',')

        assertEquals(IngredientProblem.UnitWithoutQuantity, problem)
    }

    @Test
    fun toIngredient_everythingFilledIn_trimsAndKeepsTheLink() {
        val draft = IngredientDraft(key = 3, name = " pie crust ", quantity = "1", note = " chilled ", recipeId = "crust")

        val ingredient = draft.toIngredient(thousandsMark = ',')

        assertEquals(Ingredient("pie crust", quantity = 1.0, note = "chilled", recipeId = "crust"), ingredient)
    }

    @Test
    fun toIngredient_blankNote_sendsNoNote() {
        val draft = IngredientDraft(key = 0, name = "salt", note = "  ")

        val ingredient = draft.toIngredient(thousandsMark = ',')

        assertNull(ingredient.note)
    }

    @Test
    fun toIngredient_loadedAmountUntouched_sendsTheStoredOne() {
        val draft = IngredientDraft(key = 0, name = "stock", quantity = "⅓", loaded = LoadedQuantity(0.333, "⅓"))

        val ingredient = draft.toIngredient(thousandsMark = ',')

        assertEquals(0.333, ingredient.quantity)
    }
}
