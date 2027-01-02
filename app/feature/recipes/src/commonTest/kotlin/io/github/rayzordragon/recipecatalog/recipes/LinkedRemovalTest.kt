package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.platform.DateFormat
import io.github.rayzordragon.recipecatalog.platform.LocalDateFormat
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getString
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.recipe_copy_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_linked_save_copy
import recipecatalog.app.feature.recipes.generated.resources.recipe_linked_save_copy_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_linked_saving_copy
import recipecatalog.app.feature.recipes.generated.resources.recipe_linked_unavailable_after
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_removal_notice
import recipecatalog.app.feature.recipes.generated.resources.retry

/** What the recipe list and the recipe say about linked recipes that are going away (RC-40). */
@OptIn(ExperimentalTestApi::class)
class LinkedRemovalTest : ScreenTest() {

    private val cream = Ingredient("pastry cream", recipeId = "cream", linkedRemovalDate = "2027-01-31")
    private val tart = Recipe("tart", "Fruit Tart", ingredients = listOf(cream), steps = listOf("Fill."), canEdit = true)
    private val notice = RemovalNotice(
        RecipeReference("cream", "Pastry Cream"),
        "2027-01-31",
        listOf(RecipeReference("tart", "Fruit Tart"), RecipeReference("eclair", "Éclair")),
    )
    private val list = RecipeListUiState.Success(listOf(tart), removalNotices = listOf(notice))
    private val copyStates = listOf(null, LinkedCopyState("cream", DataError.Network), LinkedCopyState("cream", DataError.Server), LinkedCopyState("other"))

    @Test
    fun ingredient_recipeGoingAway_saysUntilWhenInThePhonesFormat() = runComposeUiTest {
        val american = object : DateFormat {
            override fun format(date: String) = if (date == "2027-01-31") "1/31/2027" else date
        }
        setContent {
            CompositionLocalProvider(LocalDateFormat provides american) { RecipeDetailScreen(RecipeDetailUiState.Success(tart), onBack = {}) }
        }

        onNodeWithText(getString(Res.string.recipe_linked_unavailable_after, "1/31/2027")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun saveCopyButton_tapped_asksForACopyOfTheLinkedRecipe() = runComposeUiTest {
        val asked = mutableListOf<String>()
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(tart), onBack = {}, onSaveLinkedCopy = { asked += it }) }

        onNodeWithContentDescription(getString(Res.string.recipe_linked_save_copy_spoken, "pastry cream"), useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertEquals(listOf("cream"), asked)
    }

    @Test
    fun content_anothersRecipe_saysUntilWhenWithoutOfferingACopy() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(tart.copy(canEdit = false)), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_linked_unavailable_after, "2027-01-31")).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_linked_save_copy)).assertDoesNotExist()
    }

    @Test
    fun content_linkedRecipeStays_saysNothing() = runComposeUiTest {
        val staying = tart.copy(ingredients = listOf(cream.copy(linkedRemovalDate = null)))

        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(staying), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_linked_save_copy)).assertDoesNotExist()
    }

    @Test
    fun content_savingTheCopy_saysSoAndHidesTheButton() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(tart, linkedCopy = LinkedCopyState("cream")), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_linked_saving_copy)).assertExists()
        onNodeWithText(getString(Res.string.recipe_linked_save_copy)).assertDoesNotExist()
    }

    @Test
    fun content_copyFailed_explainsAndRetries() = runComposeUiTest {
        val asked = mutableListOf<String>()
        val failed = RecipeDetailUiState.Success(tart, linkedCopy = LinkedCopyState("cream", DataError.Network))
        setContent { RecipeDetailScreen(failed, onBack = {}, onSaveLinkedCopy = { asked += it }) }

        onNodeWithText(getString(Res.string.retry)).performScrollTo().performClick()

        onNodeWithText(getString(Res.string.recipe_copy_error_network)).assertExists()
        assertEquals(listOf("cream"), asked)
    }

    @Test
    fun removalNotice_ownRecipeTapped_opensIt() = runComposeUiTest {
        val opened = mutableListOf<String>()
        setContent { RecipeListScreen(list.copy(recipes = emptyList()), onRetry = {}, onRecipeClick = {}, onOpenOwnRecipe = { opened += it }) }

        onNodeWithText("Éclair").performScrollTo().performClick()

        onNodeWithText(getString(Res.string.recipe_list_removal_notice, "Pastry Cream", "2027-01-31")).assertExists()
        assertEquals(listOf("eclair"), opened)
    }

    @Test
    fun content_noticeAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeListScreen(list, onRetry = {}, onRecipeClick = {}) } }

        assertNoTextCutOff()
    }

    @Test
    fun content_noticeInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeListScreen(list, onRetry = {}, onRecipeClick = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_everyCopyStateAt200Percent_cutsNoTextOff() = runComposeUiTest {
        var copy: LinkedCopyState? by mutableStateOf(null)
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeDetailScreen(RecipeDetailUiState.Success(tart, linkedCopy = copy), onBack = {}) }
        }

        copyStates.forEach {
            copy = it
            assertNoTextCutOff()
        }
    }

    @Test
    fun content_everyCopyStateInLongerText_textFits() = runComposeUiTest {
        var copy: LinkedCopyState? by mutableStateOf(null)
        val screen = setContentInLongerText { RecipeDetailScreen(RecipeDetailUiState.Success(tart, linkedCopy = copy), onBack = {}) }

        copyStates.forEach {
            copy = it
            screen.assertTextFits()
        }
    }
}
