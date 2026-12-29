package io.github.rayzordragon.recipecatalog

import kotlin.test.Test
import kotlin.test.assertEquals

class TranslatedRecipeTest {

    private val beans = Recipe(
        id = "beans",
        title = "Beans",
        ingredients = listOf(Ingredient("beans", 2.0, "cup", note = "soaked"), Ingredient("sauce", 1.0, "cup", recipeId = "sofrito")),
        steps = listOf("Boil.", "Serve."),
        equipment = listOf("pot"),
        notes = "Good with rice.",
        servings = 4,
        version = 3,
    )
    private val spanish = TranslatedRecipe(
        language = "es",
        recipeVersion = 3,
        machineTranslated = true,
        title = "Habichuelas",
        ingredients = listOf(TranslatedIngredient("habichuelas", "remojadas"), TranslatedIngredient("salsa")),
        steps = listOf("Hierve.", "Sirve."),
        equipment = listOf("olla"),
        notes = "Buenas con arroz.",
    )

    @Test
    fun showIn_sameVersion_changesOnlyTheText() {
        val shown = spanish.showIn(beans)

        val expected = beans.copy(
            title = "Habichuelas",
            ingredients = listOf(Ingredient("habichuelas", 2.0, "cup", note = "remojadas"), Ingredient("salsa", 1.0, "cup", recipeId = "sofrito")),
            steps = listOf("Hierve.", "Sirve."),
            equipment = listOf("olla"),
            notes = "Buenas con arroz.",
        )
        assertEquals(expected, shown)
    }

    @Test
    fun showIn_anotherVersionOrOtherParts_doesNotFit() {
        val misfits = listOf(
            spanish.copy(recipeVersion = 2),
            spanish.copy(ingredients = spanish.ingredients.take(1)),
            spanish.copy(steps = listOf("Hierve y sirve.")),
            spanish.copy(equipment = emptyList()),
        )

        val shown = misfits.map { it.showIn(beans) }

        assertEquals(List<Recipe?>(4) { null }, shown)
    }
}
