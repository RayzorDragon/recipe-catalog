package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.ScreenTest
import org.jetbrains.compose.resources.getString
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.navigate_back
import recipecatalog.app.shared.generated.resources.recipe_ingredients_heading
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RecipeDetailScreenTest : ScreenTest() {

    private val recipe = Recipe("a", "Pancakes", "Mix flour, milk and eggs.\nCook on a hot pan.")

    @Test
    fun content_anyRecipe_showsTitleAndBody() = runComposeUiTest {
        setContent { RecipeDetailScreen(recipe, onBack = {}) }

        onNodeWithText("Pancakes").assertIsDisplayed()
        onNodeWithText("Mix flour, milk and eggs.\nCook on a hot pan.").assertIsDisplayed()
    }

    // The expected lines are the acceptance criteria's wording (RC-19), so they
    // are written out rather than rebuilt from the string resources.
    private val squash = Recipe(
        id = "squash",
        title = "Roast Squash",
        body = "Roast until tender.",
        ingredients = listOf(
            Ingredient("flour", quantity = 1.75, unit = "cup"),
            Ingredient("acorn squash", quantity = 2.0),
            Ingredient("salt", note = "to taste"),
            Ingredient("butter", quantity = 0.5, unit = "tbsp", note = "melted"),
        ),
    )

    @Test
    fun content_recipeWithIngredients_showsEachLineFormatted() = runComposeUiTest {
        setContent { RecipeDetailScreen(squash, onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_ingredients_heading)).assertIsDisplayed()
        onNodeWithText("1 ¾ cups flour").assertIsDisplayed()
        onNodeWithText("2 × acorn squash").assertIsDisplayed()
        onNodeWithText("½ tbsp butter, melted").assertIsDisplayed()
        onNodeWithText("Roast until tender.").assertIsDisplayed()
    }

    @Test
    fun content_ingredientWithoutQuantity_showsOnlyNameAndNote() = runComposeUiTest {
        setContent { RecipeDetailScreen(squash, onBack = {}) }

        onNodeWithText("salt, to taste").assertIsDisplayed()
        onNodeWithText("0", substring = true).assertDoesNotExist()
    }

    @Test
    fun content_ingredientWithFraction_describesItInWordsForScreenReaders() = runComposeUiTest {
        setContent { RecipeDetailScreen(squash, onBack = {}) }

        onNodeWithContentDescription("1 and three quarters cups flour").assertIsDisplayed()
        onNodeWithContentDescription("2 acorn squash").assertIsDisplayed()
        onNodeWithContentDescription("one half tablespoon butter, melted").assertIsDisplayed()
    }

    @Test
    fun content_recipeWithoutIngredients_showsNoIngredientsHeading() = runComposeUiTest {
        setContent { RecipeDetailScreen(recipe, onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_ingredients_heading)).assertDoesNotExist()
    }

    @Test
    fun backButton_tapped_callsOnBackOnce() = runComposeUiTest {
        var backs = 0
        setContent { RecipeDetailScreen(recipe, onBack = { backs++ }) }

        onNodeWithContentDescription(getString(Res.string.navigate_back)).performClick()

        assertEquals(1, backs, "onBack should be called once")
    }
}
