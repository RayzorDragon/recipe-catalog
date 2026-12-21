package io.github.rayzordragon.recipecatalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecipeLanguagesTest {

    @Test
    fun recipeLanguages_everyTag_passesValidation() {
        val recipe = Recipe("a", "A", ingredients = listOf(Ingredient("flour")), steps = listOf("Mix."), servings = 4)

        val errors = RECIPE_LANGUAGES.flatMap { recipe.copy(language = it).validate() }

        assertEquals(emptyList(), errors)
    }

    @Test
    fun recipeLanguages_list_offersTheDefaultLanguageOnce() {
        val counts = RECIPE_LANGUAGES.groupingBy { it }.eachCount()

        assertEquals(1, counts[Recipe.DEFAULT_LANGUAGE])
        assertTrue(counts.values.all { it == 1 }, "each language should be offered once: $counts")
    }
}
