package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.AdaptedFrom
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import org.jetbrains.compose.resources.getString
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.error_too_many_requests
import recipecatalog.app.feature.recipes.generated.resources.recipe_adapted_from
import recipecatalog.app.feature.recipes.generated.resources.recipe_adapted_from_by
import recipecatalog.app.feature.recipes.generated.resources.recipe_adapted_from_former_member
import recipecatalog.app.feature.recipes.generated.resources.recipe_copy
import recipecatalog.app.feature.recipes.generated.resources.recipe_copy_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_copy_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_copy_sign_in
import recipecatalog.app.feature.recipes.generated.resources.recipe_copying
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_sign_in
import recipecatalog.app.feature.recipes.generated.resources.retry
import kotlin.test.Test
import kotlin.test.assertEquals

/** Copying someone else's recipe, and the credit a copy shows (RC-43). */
@OptIn(ExperimentalTestApi::class)
class RecipeCopyTest : ScreenTest() {

    private val recipe = Recipe("a", "Pancakes", steps = listOf("Mix and fry."))
    private val credit = AdaptedFrom("Apple Pie", recipeId = "pie", author = "Chef Ana")
    private val copyStates = listOf(
        CopyState.Idle,
        CopyState.NeedsSignIn,
        CopyState.Failed(DataError.Network),
        CopyState.Failed(DataError.Server),
        CopyState.Failed(DataError.TooManyRequests),
    )
    private val credits = listOf(credit, credit.copy(author = null), AdaptedFrom("Apple Pie", formerMember = true))

    @Test
    fun copyButton_tapped_asksForACopy() = runComposeUiTest {
        var copies = 0
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}, copy = CopyCallbacks(onCopy = { copies++ })) }

        onNodeWithText(getString(Res.string.recipe_copy)).performClick()

        assertEquals(1, copies)
    }

    @Test
    fun content_ownRecipeOrOlderVersion_offersNoCopy() = runComposeUiTest {
        var shown by mutableStateOf(recipe.copy(canEdit = true))
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(shown), onBack = {}) }
        onNodeWithText(getString(Res.string.recipe_copy)).assertDoesNotExist()

        shown = recipe.copy(newerVersion = 2)

        onNodeWithText(getString(Res.string.recipe_copy)).assertDoesNotExist()
    }

    @Test
    fun content_copying_saysSoAndHidesTheButton() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe, copy = CopyState.InProgress), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_copying)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_copy)).assertDoesNotExist()
    }

    @Test
    fun content_copyNeedsSignIn_offersToSignIn() = runComposeUiTest {
        var signIns = 0
        setContent {
            RecipeDetailScreen(
                RecipeDetailUiState.Success(recipe, copy = CopyState.NeedsSignIn),
                onBack = {},
                copy = CopyCallbacks(onSignIn = { signIns++ }),
            )
        }

        onNodeWithText(getString(Res.string.recipe_list_sign_in)).performClick()

        onNodeWithText(getString(Res.string.recipe_copy_sign_in)).assertIsDisplayed()
        assertEquals(1, signIns)
    }

    @Test
    fun content_copyFailed_explainsAndRetries() = runComposeUiTest {
        val messages = mapOf(
            DataError.Network to getString(Res.string.recipe_copy_error_network),
            DataError.TooManyRequests to getString(Res.string.error_too_many_requests),
            DataError.Server to getString(Res.string.recipe_copy_error_server),
            DataError.Rejected("Not today.") to "Not today.",
        )
        var error: DataError by mutableStateOf(DataError.Network)
        var retries = 0
        setContent {
            RecipeDetailScreen(
                RecipeDetailUiState.Success(recipe, copy = CopyState.Failed(error)),
                onBack = {},
                copy = CopyCallbacks(onCopy = { retries++ }),
            )
        }

        messages.forEach { (failure, message) ->
            error = failure
            onNodeWithText(message).assertIsDisplayed()
            onNodeWithText(getString(Res.string.retry)).performClick()
        }

        assertEquals(messages.size, retries)
    }

    @Test
    fun adaptedFrom_tapped_opensTheOriginal() = runComposeUiTest {
        var opened: String? = null
        setContent {
            RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(canEdit = true, adaptedFrom = credit)), onBack = {}, onOpenRecipe = { opened = it })
        }

        onNodeWithText(getString(Res.string.recipe_adapted_from_by, "Apple Pie", "Chef Ana")).assertHasClickAction().performClick()

        assertEquals("pie", opened)
    }

    @Test
    fun content_originalDeleted_showsTheCreditAsPlainText() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(adaptedFrom = credit.copy(recipeId = null))), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_adapted_from_by, "Apple Pie", "Chef Ana")).assertIsDisplayed().assertHasNoClickAction()
    }

    @Test
    fun content_authorLeft_saysAFormerMember() = runComposeUiTest {
        val left = credit.copy(author = null, formerMember = true)

        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(adaptedFrom = left)), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_adapted_from_former_member, "Apple Pie")).assertHasClickAction()
    }

    @Test
    fun content_authorShowsNoName_creditsTheTitleOnly() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(adaptedFrom = credit.copy(author = null))), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_adapted_from, "Apple Pie")).assertIsDisplayed()
    }

    @Test
    fun content_everyCopyStateAt200Percent_cutsNoTextOff() = runComposeUiTest {
        var copy: CopyState by mutableStateOf(CopyState.Idle)
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(adaptedFrom = credit), copy = copy), onBack = {})
            }
        }

        copyStates.forEach {
            copy = it
            assertNoTextCutOff()
        }
    }

    @Test
    fun content_everyCopyStateAndCreditInLongerText_textFits() = runComposeUiTest {
        var copy: CopyState by mutableStateOf(CopyState.Idle)
        var adaptedFrom by mutableStateOf(credit)
        val screen = setContentInLongerText {
            RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(adaptedFrom = adaptedFrom), copy = copy), onBack = {})
        }

        copyStates.forEach {
            copy = it
            screen.assertTextFits()
        }
        credits.forEach {
            adaptedFrom = it
            screen.assertTextFits()
        }
    }
}
