package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import org.jetbrains.compose.resources.getString
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_cancel
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_confirm
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_text
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_text_used_by_others
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_text_used_by_own
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_title
import recipecatalog.app.feature.recipes.generated.resources.recipe_deleting
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_more
import recipecatalog.app.feature.recipes.generated.resources.recipe_keep
import recipecatalog.app.feature.recipes.generated.resources.recipe_keep_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_keeping
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_deleted_after
import recipecatalog.app.feature.recipes.generated.resources.recipe_removal_note
import recipecatalog.app.feature.recipes.generated.resources.retry
import kotlin.test.Test
import kotlin.test.assertEquals

/** Deleting one's own recipe, and keeping it after all (RC-54). */
@OptIn(ExperimentalTestApi::class)
class RecipeRemovalTest : ScreenTest() {

    private val crust = Recipe("crust", "Pie Crust", steps = listOf("Mix."), canEdit = true)
    private val going = crust.copy(removalDate = "2027-01-31")
    private val calls = mutableListOf<String>()
    private val callbacks = RemovalCallbacks(
        onAsk = { calls += "ask" },
        onCancel = { calls += "cancel" },
        onDelete = { calls += "delete" },
        onKeep = { calls += "keep" },
    )

    /** Every state the screen can be in about this. */
    private val states = listOf(
        RecipeDetailUiState.Success(crust, removal = RemovalState.Asking()),
        RecipeDetailUiState.Success(crust.copy(usedIn = listOf(RecipeReference("pie", "Pie"))), removal = RemovalState.Asking()),
        RecipeDetailUiState.Success(crust.copy(usedByOthers = true), removal = RemovalState.Asking()),
        RecipeDetailUiState.Success(crust, removal = RemovalState.Asking(inProgress = true)),
        RecipeDetailUiState.Success(crust, removal = RemovalState.Asking(error = DataError.Network)),
        RecipeDetailUiState.Success(going),
        RecipeDetailUiState.Success(going, removal = RemovalState.Keeping),
        RecipeDetailUiState.Success(going, removal = RemovalState.KeepFailed(DataError.Network)),
    )

    @Test
    fun menu_ownRecipe_offersDelete() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(crust), onBack = {}, removal = callbacks) }

        onNodeWithContentDescription(getString(Res.string.recipe_detail_more)).performClick()
        onNodeWithText(getString(Res.string.recipe_delete)).performClick()

        assertEquals(listOf("ask"), calls)
    }

    @Test
    fun menu_anothersOlderOrAlreadyGoing_isNotThere() = runComposeUiTest {
        var recipe by mutableStateOf(crust.copy(canEdit = false))
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe, removal = RemovalState.Asking()), onBack = {}) }

        listOf(crust.copy(canEdit = false), crust.copy(newerVersion = 2), going).forEach {
            recipe = it
            waitForIdle()
            onNodeWithContentDescription(getString(Res.string.recipe_detail_more)).assertDoesNotExist()
            onNodeWithText(getString(Res.string.recipe_delete_title)).assertDoesNotExist()
        }
    }

    @Test
    fun deleteDialog_whoeverUsesTheRecipe_saysWhatWillHappen() = runComposeUiTest {
        var state by mutableStateOf(states[0])
        setContent { RecipeDetailScreen(state, onBack = {}) }

        val texts = listOf(Res.string.recipe_delete_text, Res.string.recipe_delete_text_used_by_own, Res.string.recipe_delete_text_used_by_others)
        texts.forEachIndexed { index, text ->
            state = states[index]
            waitForIdle()
            onNodeWithText(getString(text, "Pie Crust")).assertExists()
        }
    }

    @Test
    fun deleteDialog_buttons_cancelOrDelete() = runComposeUiTest {
        setContent { RecipeDetailScreen(states[0], onBack = {}, removal = callbacks) }

        onNodeWithText(getString(Res.string.recipe_delete_cancel)).performClick()
        onNodeWithText(getString(Res.string.recipe_delete_confirm)).performClick()

        assertEquals(listOf("cancel", "delete"), calls)
    }

    @Test
    fun deleteDialog_deleting_saysSoAndCantBeCanceled() = runComposeUiTest {
        setContent { RecipeDetailScreen(states[3], onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_deleting)).assertExists()
        onNodeWithText(getString(Res.string.recipe_delete_cancel)).assertIsNotEnabled()
        onNodeWithText(getString(Res.string.recipe_delete_confirm)).assertIsNotEnabled()
    }

    @Test
    fun deleteDialog_failed_explainsAndRetries() = runComposeUiTest {
        setContent { RecipeDetailScreen(states[4], onBack = {}, removal = callbacks) }

        onNodeWithText(getString(Res.string.retry)).performClick()

        onNodeWithText(getString(Res.string.recipe_delete_error_network)).assertExists()
        assertEquals(listOf("delete"), calls)
    }

    @Test
    fun removalNote_ownRecipeGoingAway_saysUntilWhenAndKeepsIt() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(going), onBack = {}, removal = callbacks) }

        onNodeWithText(getString(Res.string.recipe_keep)).performScrollTo().performClick()

        onNodeWithText(getString(Res.string.recipe_removal_note, "2027-01-31")).assertExists()
        assertEquals(listOf("keep"), calls)
    }

    @Test
    fun removalNote_anothersRecipe_isNotThere() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(going.copy(canEdit = false)), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_keep)).assertDoesNotExist()
    }

    @Test
    fun removalNote_keepingThenFailed_saysSoAndRetries() = runComposeUiTest {
        var removal: RemovalState by mutableStateOf(RemovalState.Keeping)
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(going, removal = removal), onBack = {}, removal = callbacks) }
        onNodeWithText(getString(Res.string.recipe_keeping)).assertExists()

        removal = RemovalState.KeepFailed(DataError.Server)
        onNodeWithText(getString(Res.string.retry)).performScrollTo().performClick()

        onNodeWithText(getString(Res.string.recipe_keep_error_server)).assertExists()
        assertEquals(listOf("keep"), calls)
    }

    @Test
    fun list_ownRecipeGoingAway_marksItWithItsDate() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Success(listOf(going)), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.recipe_list_deleted_after, "2027-01-31"), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun content_everyStateAt200Percent_cutsNoTextOff() = runComposeUiTest {
        var state by mutableStateOf(states.first())
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeDetailScreen(state, onBack = {}) } }

        states.forEach {
            state = it
            assertNoTextCutOff()
        }
    }

    @Test
    fun content_everyStateInLongerText_textFits() = runComposeUiTest {
        var state by mutableStateOf(states.first())
        val screen = setContentInLongerText { RecipeDetailScreen(state, onBack = {}) }

        states.forEach {
            state = it
            screen.assertTextFits()
        }
    }

    @Test
    fun list_goingAwayInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeListScreen(RecipeListUiState.Success(listOf(going)), onRetry = {}, onRecipeClick = {}) }

        screen.assertTextFits()
    }
}
