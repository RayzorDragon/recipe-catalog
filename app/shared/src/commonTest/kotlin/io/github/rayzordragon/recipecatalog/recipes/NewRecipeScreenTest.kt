package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.AtTextScale
import io.github.rayzordragon.recipecatalog.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.ScreenTest
import io.github.rayzordragon.recipecatalog.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.platform.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.platform.label
import io.github.rayzordragon.recipecatalog.platform.recipeLanguages
import org.jetbrains.compose.resources.getString
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.new_recipe_add_ingredient
import recipecatalog.app.shared.generated.resources.new_recipe_add_step
import recipecatalog.app.shared.generated.resources.new_recipe_error_network
import recipecatalog.app.shared.generated.resources.new_recipe_error_signed_out
import recipecatalog.app.shared.generated.resources.new_recipe_field_servings
import recipecatalog.app.shared.generated.resources.new_recipe_field_title
import recipecatalog.app.shared.generated.resources.new_recipe_ingredient_label
import recipecatalog.app.shared.generated.resources.new_recipe_ingredient_required
import recipecatalog.app.shared.generated.resources.new_recipe_required
import recipecatalog.app.shared.generated.resources.new_recipe_save
import recipecatalog.app.shared.generated.resources.new_recipe_saving
import recipecatalog.app.shared.generated.resources.new_recipe_servings_not_a_number
import recipecatalog.app.shared.generated.resources.new_recipe_step_label
import recipecatalog.app.shared.generated.resources.new_recipe_step_required
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class NewRecipeScreenTest : ScreenTest() {

    private val names = FakeLanguageNames(appLanguage = "en-US")
    private val empty = NewRecipeUiState(language = names.label("en"), languages = names.recipeLanguages())
    private val filled = empty.copy(
        title = "Tomato Soup",
        servings = "4",
        ingredients = listOf("tomatoes", "basil"),
        steps = listOf("Simmer.", "Blend."),
    )

    @Test
    fun content_emptyForm_labelsEveryFieldAndSaysWhatsMissing() = runComposeUiTest {
        setContent { NewRecipeScreen(empty, onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_field_title)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_field_servings)).assertIsDisplayed()
        onNodeWithText("English").assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_ingredient_label, "1")).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_step_label, "1")).performScrollTo().assertIsDisplayed()
        assertEquals(2, onAllNodes(hasText(getString(Res.string.new_recipe_required))).fetchSemanticsNodes().size)
        onNodeWithText(getString(Res.string.new_recipe_ingredient_required)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_step_required)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun content_somethingMissing_saveIsOff() = runComposeUiTest {
        setContent { NewRecipeScreen(filled.copy(steps = listOf(" ")), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsNotEnabled()
    }

    @Test
    fun content_servingsNotANumber_saysSo() = runComposeUiTest {
        setContent { NewRecipeScreen(filled.copy(servings = "two"), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_servings_not_a_number)).assertIsDisplayed()
    }

    @Test
    fun content_filledIn_saveIsOnAndReportsTheTap() = runComposeUiTest {
        var saves = 0
        setContent { NewRecipeScreen(filled, onBack = {}, onSave = { saves++ }) }

        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsEnabled().performClick()

        assertEquals(1, saves)
    }

    @Test
    fun content_saving_showsProgressInsteadOfSave() = runComposeUiTest {
        setContent { NewRecipeScreen(filled.copy(saving = true), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_saving)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertDoesNotExist()
    }

    @Test
    fun content_typing_reportsEachFieldWithItsRow() = runComposeUiTest {
        val typed = mutableListOf<String>()
        setContent {
            // Keeps what's typed, as the ViewModel does, so each field reports only its own text.
            var state by remember { mutableStateOf(filled.copy(title = "", ingredients = listOf("", ""), steps = listOf(""))) }
            NewRecipeScreen(
                state,
                onBack = {},
                onTitleChange = { typed += "title:$it"; state = state.copy(title = it) },
                onIngredientChange = { row, name ->
                    typed += "ingredient$row:$name"
                    state = state.copy(ingredients = state.ingredients.mapIndexed { i, old -> if (i == row) name else old })
                },
                onStepChange = { row, text -> typed += "step$row:$text"; state = state.copy(steps = listOf(text)) },
            )
        }

        onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_field_title))).performTextInput("Soup")
        onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_ingredient_label, "2"))).performScrollTo().performTextInput("salt")
        onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_step_label, "1"))).performScrollTo().performTextInput("Boil.")

        assertEquals(listOf("title:Soup", "ingredient1:salt", "step0:Boil."), typed)
    }

    @Test
    fun content_addButtons_reportTheTaps() = runComposeUiTest {
        val taps = mutableListOf<String>()
        setContent { NewRecipeScreen(filled, onBack = {}, onAddIngredient = { taps += "ingredient" }, onAddStep = { taps += "step" }) }

        onNodeWithText(getString(Res.string.new_recipe_add_ingredient)).performScrollTo().performClick()
        onNodeWithText(getString(Res.string.new_recipe_add_step)).performScrollTo().performClick()

        assertEquals(listOf("ingredient", "step"), taps)
    }

    @Test
    fun content_languagePicked_reportsItsCode() = runComposeUiTest {
        val picked = mutableListOf<String>()
        setContent { NewRecipeScreen(filled, onBack = {}, onLanguageChange = { picked += it }) }
        onNodeWithText("English").performClick()

        onNodeWithText("Français").performClick()

        assertEquals(listOf("fr"), picked)
    }

    @Test
    fun content_serverRejectedFields_showsEachNextToItsField() = runComposeUiTest {
        val state = filled.copy(
            serverErrors = mapOf(
                FormField.Servings to "Servings must be at most 100.",
                FormField.IngredientRow(1) to "Name is too long.",
            ),
            otherErrors = listOf("Yield can't be empty."),
        )

        setContent { NewRecipeScreen(state, onBack = {}) }

        onNodeWithText("Yield can't be empty.").assertIsDisplayed()
        onNodeWithText("Servings must be at most 100.").assertIsDisplayed()
        onNodeWithText("4").assertIsDisplayed()
        onNodeWithText("Name is too long.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun content_offline_saysSo() = runComposeUiTest {
        setContent { NewRecipeScreen(filled.copy(error = DataError.Network), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_error_network)).assertIsDisplayed()
    }

    @Test
    fun content_signedOut_asksToSignIn() = runComposeUiTest {
        setContent { NewRecipeScreen(filled.copy(error = DataError.Unauthorized), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_error_signed_out)).assertIsDisplayed()
    }

    @Test
    fun content_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                NewRecipeScreen(
                    filled.copy(
                        title = "Slow-roasted tomato and red pepper soup",
                        servings = "",
                        serverErrors = mapOf(FormField.Title to "Title must be at most 120 characters."),
                        language = names.label("pt-BR"),
                    ),
                    onBack = {},
                )
            }
        }

        assertNoTextCutOff()
    }
}
