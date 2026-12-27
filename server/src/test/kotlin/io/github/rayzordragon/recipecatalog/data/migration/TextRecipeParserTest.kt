package io.github.rayzordragon.recipecatalog.data.migration

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.data.sampleRecipeTexts
import io.github.rayzordragon.recipecatalog.data.sampleRecipes
import kotlin.test.*

class TextRecipeParserTest {

    @Test
    fun parseTextRecipe_mvpRecipes_matchTheSampleRecipes() {
        val parsed = sampleRecipes.associate { it.id to parseTextRecipe(sampleRecipeTexts.getValue(it.id)) }

        sampleRecipes.forEach { recipe ->
            val result = parsed.getValue(recipe.id)
            assertEquals(recipe.ingredients, result.ingredients, recipe.id)
            assertEquals(recipe.steps, result.steps, recipe.id)
            assertEquals(recipe.servings, result.servings, recipe.id)
            assertEquals(recipe.totalMinutes, result.totalMinutes, recipe.id)
            assertNull(result.notes, recipe.id)
        }
    }

    @Test
    fun parseIngredientLine_noAmount_keepsTheWholeLineAsTheName() {
        val ingredient = parseIngredientLine("Salt, pepper and fresh parsley")

        assertEquals(Ingredient("Salt, pepper and fresh parsley"), ingredient)
    }

    @Test
    fun parseIngredientLine_amountWithNothingAfter_keepsTheWholeLineAsTheName() {
        val ingredient = parseIngredientLine("2 cups")

        assertEquals(Ingredient("2 cups"), ingredient)
    }

    @Test
    fun parseIngredientLine_zeroAmount_keepsTheWholeLineAsTheName() {
        val ingredient = parseIngredientLine("0 eggs")

        assertEquals(Ingredient("0 eggs"), ingredient)
    }

    @Test
    fun parseIngredientLine_fractionsAndMixedNumbers_readsTheAmount() {
        val amounts = listOf("1/2 tsp salt", "1 1/2 cups flour", "½ cup sugar", "1½ cups milk", "2.5 ml vanilla")
            .map { parseIngredientLine(it).quantity }

        assertEquals(listOf(0.5, 1.5, 0.5, 1.5, 2.5), amounts)
    }

    @Test
    fun parseIngredientLine_unitWords_mapToUnitCodes() {
        val units = listOf("1 tablespoon oil", "2 Teaspoons salt", "1 litre water", "3 lbs potatoes", "1 pinch nutmeg", "4 oz. cheese")
            .map { parseIngredientLine(it).unit }

        assertEquals(listOf("tbsp", "tsp", "l", "lb", "pinch", "oz"), units)
    }

    @Test
    fun parseIngredientLine_countWithNote_splitsAtTheFirstComma() {
        val ingredient = parseIngredientLine("2 garlic cloves, minced, or 1 tsp garlic powder")

        assertEquals(Ingredient("garlic cloves", quantity = 2.0, note = "minced, or 1 tsp garlic powder"), ingredient)
    }

    @Test
    fun parseTextRecipe_otherIntroLines_becomeNotes() {
        val text = """
            Grandma's recipe. Serves 2. Takes about 1 hour 15 minutes.
            Best the next day.

            Ingredients:
            - 1 cup rice

            Steps:
            1. Cook the rice.
        """.trimIndent()

        val parsed = parseTextRecipe(text)

        assertEquals(2, parsed.servings)
        assertEquals(75, parsed.totalMinutes)
        assertEquals("Grandma's recipe.\nBest the next day.", parsed.notes)
    }

    @Test
    fun parseTextRecipe_noSections_makesEachLineAStep() {
        val text = "Serves 1.\nToast the bread.\n\nButter it while hot."

        val parsed = parseTextRecipe(text)

        assertEquals(listOf("Toast the bread.", "Butter it while hot."), parsed.steps)
        assertEquals(emptyList(), parsed.ingredients)
        assertEquals(1, parsed.servings)
        assertNull(parsed.notes)
    }

    @Test
    fun parseTextRecipe_otherHeadersAndMarkers_areRecognized() {
        val text = """
            INGREDIENTS
            * 1 egg
            • 1 tbsp butter

            Method:
            1) Melt the butter.
            2) Fry the egg.
        """.trimIndent()

        val parsed = parseTextRecipe(text)

        assertEquals(listOf("egg", "butter"), parsed.ingredients.map { it.name })
        assertEquals(listOf("Melt the butter.", "Fry the egg."), parsed.steps)
    }
}
