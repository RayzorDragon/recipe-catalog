package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.ScreenTest
import org.jetbrains.compose.resources.getString
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.navigate_back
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

    @Test
    fun backButton_tapped_callsOnBackOnce() = runComposeUiTest {
        var backs = 0
        setContent { RecipeDetailScreen(recipe, onBack = { backs++ }) }

        onNodeWithContentDescription(getString(Res.string.navigate_back)).performClick()

        assertEquals(1, backs, "onBack should be called once")
    }
}
