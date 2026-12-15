package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.ScreenTest
import org.jetbrains.compose.resources.getString
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.recipe_list_empty
import recipecatalog.app.shared.generated.resources.recipe_list_error
import recipecatalog.app.shared.generated.resources.recipe_list_title
import recipecatalog.app.shared.generated.resources.retry
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RecipeListScreenTest : ScreenTest() {

    private val pancakes = Recipe("a", "Pancakes", "Mix and fry.")
    private val soup = Recipe("b", "Soup", "Simmer.")

    @Test
    fun content_loading_showsProgressIndicator() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Loading, onRetry = {}, onRecipeClick = {}) }

        onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_list_title)).assertIsDisplayed()
    }

    @Test
    fun content_successWithNoRecipes_showsEmptyMessage() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Success(emptyList()), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.recipe_list_empty)).assertIsDisplayed()
    }

    @Test
    fun content_successWithRecipes_showsEveryTitle() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Success(listOf(pancakes, soup)), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText("Pancakes").assertIsDisplayed()
        onNodeWithText("Soup").assertIsDisplayed()
    }

    @Test
    fun content_error_showsErrorMessageAndRetry() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Error, onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.recipe_list_error)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertIsDisplayed()
    }

    @Test
    fun recipeRow_tapped_callsOnRecipeClickWithThatRecipe() = runComposeUiTest {
        val clicked = mutableListOf<Recipe>()
        setContent {
            RecipeListScreen(RecipeListUiState.Success(listOf(pancakes, soup)), onRetry = {}, onRecipeClick = { clicked += it })
        }

        onNodeWithText("Soup").performClick()

        assertEquals(listOf(soup), clicked, "onRecipeClick should be called once with the tapped recipe")
    }

    @Test
    fun retryButton_tapped_callsOnRetryOnce() = runComposeUiTest {
        var retries = 0
        setContent { RecipeListScreen(RecipeListUiState.Error, onRetry = { retries++ }, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.retry)).performClick()

        assertEquals(1, retries, "onRetry should be called once")
    }
}
