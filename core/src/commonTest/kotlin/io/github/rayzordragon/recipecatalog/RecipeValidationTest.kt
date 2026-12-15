package io.github.rayzordragon.recipecatalog

import kotlin.test.Test
import kotlin.test.assertEquals

class RecipeValidationTest {

    private fun recipeWith(vararg ingredients: Ingredient) = Recipe("a", "A", "", ingredients.toList(), steps = listOf("Mix."))

    @Test
    fun validate_validIngredients_returnsNoErrors() {
        val recipe = recipeWith(
            Ingredient("flour", quantity = 1.75, unit = "cup"),
            Ingredient("acorn squash", quantity = 2.0),
            Ingredient("salt", note = "to taste"),
        )

        val errors = recipe.validate()

        assertEquals(emptyList(), errors)
    }

    @Test
    fun validate_noSteps_namesTheStepsField() {
        val recipe = Recipe("a", "A", "", steps = emptyList())

        val errors = recipe.validate()

        assertEquals(listOf(FieldError("steps", "At least one step is required.")), errors)
    }

    @Test
    fun validate_emptyOrWhitespaceStep_namesThatStep() {
        val recipe = Recipe("a", "A", "", steps = listOf("Mix.", "", "Bake.", " \t\n "))

        val errors = recipe.validate()

        assertEquals(listOf("steps[1]", "steps[3]"), errors.map { it.field })
        assertEquals("A step can't be empty.", errors.first().message)
    }

    @Test
    fun validate_unitNotOnTheList_namesTheUnitField() {
        val recipe = recipeWith(Ingredient("flour", 1.0, "cup"), Ingredient("milk", 2.0, "cups"))

        val errors = recipe.validate()

        assertEquals(listOf("ingredients[1].unit"), errors.map { it.field })
        assertEquals(
            "Unknown unit \"cups\". Use one of: g, kg, ml, l, tsp, tbsp, cup, oz, lb, pinch.",
            errors.single().message,
        )
    }

    @Test
    fun validate_blankName_namesTheNameField() {
        val recipe = recipeWith(Ingredient("  ", 1.0, "cup"))

        val errors = recipe.validate()

        assertEquals(listOf("ingredients[0].name"), errors.map { it.field })
    }

    @Test
    fun validate_quantityZeroNegativeOrNotFinite_namesTheQuantityField() {
        val recipe = recipeWith(
            Ingredient("a", 0.0),
            Ingredient("b", -1.0),
            Ingredient("c", Double.NaN),
            Ingredient("d", Double.POSITIVE_INFINITY),
        )

        val errors = recipe.validate()

        assertEquals((0..3).map { "ingredients[$it].quantity" }, errors.map { it.field })
    }

    @Test
    fun validate_unitWithoutQuantity_namesTheUnitField() {
        val recipe = recipeWith(Ingredient("salt", unit = "pinch"))

        val errors = recipe.validate()

        assertEquals(listOf(FieldError("ingredients[0].unit", "A unit needs a quantity.")), errors)
    }
}
