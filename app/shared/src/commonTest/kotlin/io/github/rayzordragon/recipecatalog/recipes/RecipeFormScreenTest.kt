package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Recipe
import recipecatalog.app.shared.generated.resources.new_recipe_title
import recipecatalog.app.shared.generated.resources.retry
import recipecatalog.app.shared.generated.resources.recipe_detail_error
import recipecatalog.app.shared.generated.resources.edit_recipe_conflict_load_saved
import recipecatalog.app.shared.generated.resources.edit_recipe_conflict_keep_mine
import recipecatalog.app.shared.generated.resources.edit_recipe_conflict_text
import recipecatalog.app.shared.generated.resources.edit_recipe_conflict_title
import recipecatalog.app.shared.generated.resources.edit_recipe_title
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.AtTextScale
import io.github.rayzordragon.recipecatalog.IngredientUnit
import io.github.rayzordragon.recipecatalog.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.ScreenTest
import io.github.rayzordragon.recipecatalog.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.platform.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.platform.label
import io.github.rayzordragon.recipecatalog.platform.recipeLanguages
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.new_recipe_add_ingredient
import recipecatalog.app.shared.generated.resources.new_recipe_amount_invalid
import recipecatalog.app.shared.generated.resources.new_recipe_ingredient_amount_spoken
import recipecatalog.app.shared.generated.resources.new_recipe_move_down
import recipecatalog.app.shared.generated.resources.new_recipe_move_up
import recipecatalog.app.shared.generated.resources.new_recipe_ingredient_note_spoken
import recipecatalog.app.shared.generated.resources.new_recipe_ingredient_remove
import recipecatalog.app.shared.generated.resources.new_recipe_ingredient_unit_spoken
import recipecatalog.app.shared.generated.resources.new_recipe_unit_none
import recipecatalog.app.shared.generated.resources.unit_cup_spoken
import recipecatalog.app.shared.generated.resources.unit_tbsp_spoken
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
import recipecatalog.app.shared.generated.resources.new_recipe_step_keep_as_one
import recipecatalog.app.shared.generated.resources.new_recipe_step_remove
import recipecatalog.app.shared.generated.resources.new_recipe_step_split
import recipecatalog.app.shared.generated.resources.new_recipe_step_split_offer
import recipecatalog.app.shared.generated.resources.new_recipe_step_required
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RecipeFormScreenTest : ScreenTest() {

    private val names = FakeLanguageNames(appLanguage = "en-US")
    private val empty = RecipeFormUiState(language = names.label("en"), languages = names.recipeLanguages())
    private val filled = empty.copy(
        title = "Tomato Soup",
        servings = "4",
        ingredients = listOf(
            IngredientDraft(key = 0, name = "tomatoes", quantity = "2", unit = "cup"),
            IngredientDraft(key = 1, name = "basil"),
        ),
        steps = listOf(StepDraft(key = 0, text = "Simmer."), StepDraft(key = 1, text = "Blend.")),
    )

    @Test
    fun content_emptyForm_labelsEveryFieldAndSaysWhatsMissing() = runComposeUiTest {
        setContent { RecipeFormScreen(empty, onBack = {}) }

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
        setContent { RecipeFormScreen(filled.copy(steps = listOf(StepDraft(key = 0, text = " "))), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsNotEnabled()
    }

    @Test
    fun content_servingsNotANumber_saysSo() = runComposeUiTest {
        setContent { RecipeFormScreen(filled.copy(servings = "two"), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_servings_not_a_number)).assertIsDisplayed()
    }

    @Test
    fun content_filledIn_saveIsOnAndReportsTheTap() = runComposeUiTest {
        var saves = 0
        setContent { RecipeFormScreen(filled, onBack = {}, onSave = { saves++ }) }

        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsEnabled().performClick()

        assertEquals(1, saves)
    }

    @Test
    fun content_saving_showsProgressInsteadOfSave() = runComposeUiTest {
        setContent { RecipeFormScreen(filled.copy(saving = true), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_saving)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertDoesNotExist()
    }

    @Test
    fun content_typing_reportsEachFieldWithItsRow() = runComposeUiTest {
        val typed = mutableListOf<String>()
        setContent {
            // Keeps what's typed, as the ViewModel does, so each field reports only its own text.
            var state by remember {
                mutableStateOf(filled.copy(title = "", ingredients = listOf(IngredientDraft(key = 0), IngredientDraft(key = 7)), steps = listOf(StepDraft(key = 0))))
            }
            fun change(key: Long, change: IngredientDraft.() -> IngredientDraft) {
                state = state.copy(ingredients = state.ingredients.map { if (it.key == key) it.change() else it })
            }
            RecipeFormScreen(
                state,
                onBack = {},
                onTitleChange = { typed += "title:$it"; state = state.copy(title = it) },
                ingredientCallbacks = IngredientEditorCallbacks(
                    onNameChange = { key, name -> typed += "name$key:$name"; change(key) { copy(name = name) } },
                    onQuantityChange = { key, amount -> typed += "amount$key:$amount"; change(key) { copy(quantity = amount) } },
                    onNoteChange = { key, note -> typed += "note$key:$note"; change(key) { copy(note = note) } },
                ),
                stepCallbacks = StepEditorCallbacks(
                    onTextChange = { key, text -> typed += "step$key:$text"; state = state.copy(steps = listOf(StepDraft(key, text))) },
                ),
            )
        }

        onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_field_title))).performTextInput("Soup")
        onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_ingredient_label, "2"))).performScrollTo().performTextInput("salt")
        onNodeWithContentDescription(getString(Res.string.new_recipe_ingredient_amount_spoken, "2")).performScrollTo().performTextInput("1 1/2")
        onNodeWithContentDescription(getString(Res.string.new_recipe_ingredient_note_spoken, "2")).performScrollTo().performTextInput("flaky")
        onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_step_label, "1"))).performScrollTo().performTextInput("Boil.")

        assertEquals(listOf("title:Soup", "name7:salt", "amount7:1 1/2", "note7:flaky", "step0:Boil."), typed)
    }

    @Test
    fun content_addButtons_reportTheTaps() = runComposeUiTest {
        val taps = mutableListOf<String>()
        setContent { RecipeFormScreen(filled, onBack = {}, onAddIngredient = { taps += "ingredient" }, onAddStep = { taps += "step" }) }

        onNodeWithText(getString(Res.string.new_recipe_add_ingredient)).performScrollTo().performClick()
        onNodeWithText(getString(Res.string.new_recipe_add_step)).performScrollTo().performClick()

        assertEquals(listOf("ingredient", "step"), taps)
    }

    @Test
    fun content_languagePicked_reportsItsCode() = runComposeUiTest {
        val picked = mutableListOf<String>()
        setContent { RecipeFormScreen(filled, onBack = {}, onLanguageChange = { picked += it }) }
        onNodeWithText("English").performClick()

        onNodeWithText("Français").performClick()

        assertEquals(listOf("fr"), picked)
    }

    @Test
    fun content_serverRejectedFields_showsEachNextToItsField() = runComposeUiTest {
        val state = filled.copy(
            serverErrors = mapOf(
                FormField.Servings to "Servings must be at most 100.",
                FormField.Ingredient(1, IngredientPart.Name) to "Name is too long.",
                FormField.Ingredient(0, IngredientPart.Unit) to "Unknown unit.",
            ),
            otherErrors = listOf("Yield can't be empty."),
        )

        setContent { RecipeFormScreen(state, onBack = {}) }

        onNodeWithText("Yield can't be empty.").assertIsDisplayed()
        onNodeWithText("Servings must be at most 100.").assertIsDisplayed()
        onNodeWithText("4").assertIsDisplayed()
        onNodeWithText("Name is too long.").performScrollTo().assertIsDisplayed()
        onNodeWithText("Unknown unit.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun content_unitPickerOpened_offersNoUnitAndEveryUnit() = runComposeUiTest {
        setContent { RecipeFormScreen(filled, onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_ingredient_unit_spoken, "2")).performScrollTo().performClick()

        val menu = hasAnyAncestor(isPopup())
        onNode(hasText(getString(Res.string.new_recipe_unit_none)) and menu).assertIsDisplayed()
        IngredientUnit.entries.forEach { unit ->
            onNode(hasText(getPluralString(unit.spokenName(), 2)) and menu).assertExists()
        }
    }

    @Test
    fun content_unitPicked_reportsItsCode() = runComposeUiTest {
        val picked = mutableListOf<Pair<Long, String?>>()
        setContent { RecipeFormScreen(filled, onBack = {}, ingredientCallbacks = IngredientEditorCallbacks(onUnitChange = { key, unit -> picked += key to unit })) }
        onNodeWithContentDescription(getString(Res.string.new_recipe_ingredient_unit_spoken, "2")).performScrollTo().performClick()

        onNode(hasText(getPluralString(Res.plurals.unit_tbsp_spoken, 2)) and hasAnyAncestor(isPopup())).performClick()

        assertEquals(listOf<Pair<Long, String?>>(1L to "tbsp"), picked)
    }

    @Test
    fun content_ingredientWithAUnit_showsItsFullName() = runComposeUiTest {
        setContent { RecipeFormScreen(filled, onBack = {}) }

        onNodeWithText(getPluralString(Res.plurals.unit_cup_spoken, 2)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_unit_none)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun content_amountThatIsntOne_saysHowToWriteIt() = runComposeUiTest {
        val state = filled.copy(ingredients = listOf(IngredientDraft(key = 0, name = "flour", quantity = "lots")))

        setContent { RecipeFormScreen(state, onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_amount_invalid)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsNotEnabled()
    }

    @Test
    fun content_removeTapped_reportsTheRow() = runComposeUiTest {
        val removed = mutableListOf<Long>()
        setContent { RecipeFormScreen(filled, onBack = {}, ingredientCallbacks = IngredientEditorCallbacks(onRemove = { removed += it })) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_ingredient_remove, "2")).performScrollTo().performClick()

        assertEquals(listOf(1L), removed)
    }

    @Test
    fun content_screenReaderMoveActions_reportTheMove() = runComposeUiTest {
        val moves = mutableListOf<Pair<Int, Int>>()
        setContent { RecipeFormScreen(filled, onBack = {}, ingredientCallbacks = IngredientEditorCallbacks(onMove = { from, to -> moves += from to to })) }
        val moveUp = getString(Res.string.new_recipe_move_up)
        val moveDown = getString(Res.string.new_recipe_move_down)
        val first = onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_ingredient_label, "1")))
        val second = onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_ingredient_label, "2")))

        first.performCustomAccessibilityActionWithLabel(moveDown)
        second.performCustomAccessibilityActionWithLabel(moveUp)

        assertEquals(listOf(0 to 1, 1 to 0), moves)
        assertEquals(listOf(moveDown), first.fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label })
        assertEquals(listOf(moveUp), second.fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label })
    }

    @Test
    fun content_stepRemoveTapped_reportsTheStep() = runComposeUiTest {
        val removed = mutableListOf<Long>()
        setContent { RecipeFormScreen(filled, onBack = {}, stepCallbacks = StepEditorCallbacks(onRemove = { removed += it })) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_step_remove, "2")).performScrollTo().performClick()

        assertEquals(listOf(1L), removed)
    }

    @Test
    fun content_stepScreenReaderMoveActions_reportTheMove() = runComposeUiTest {
        val moves = mutableListOf<Pair<Int, Int>>()
        setContent { RecipeFormScreen(filled, onBack = {}, stepCallbacks = StepEditorCallbacks(onMove = { from, to -> moves += from to to })) }
        val moveUp = getString(Res.string.new_recipe_move_up)
        val moveDown = getString(Res.string.new_recipe_move_down)
        val first = onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_step_label, "1")))
        val second = onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_step_label, "2")))

        first.performCustomAccessibilityActionWithLabel(moveDown)
        second.performCustomAccessibilityActionWithLabel(moveUp)

        assertEquals(listOf(0 to 1, 1 to 0), moves)
        assertEquals(listOf(moveDown), first.fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label })
        assertEquals(listOf(moveUp), second.fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label })
    }

    @Test
    fun content_stepsInNewOrder_numbersThemFromOne() = runComposeUiTest {
        val moved = filled.copy(steps = filled.steps.reversed())
        setContent { RecipeFormScreen(moved, onBack = {}) }

        val first = onNode(hasSetTextAction() and hasText(getString(Res.string.new_recipe_step_label, "1")))

        first.performScrollTo().assert(hasText("Blend."))
    }

    @Test
    fun content_splitOffered_saysHowManyStepsAndReportsTheAnswer() = runComposeUiTest {
        val answers = mutableListOf<String>()
        val pasted = filled.copy(
            steps = listOf(StepDraft(key = 0, text = "Simmer."), StepDraft(key = 4, text = "1. Blend.\n2. Season.\n3. Serve.")),
            splitOffer = 4,
        )
        setContent {
            RecipeFormScreen(
                pasted,
                onBack = {},
                stepCallbacks = StepEditorCallbacks(onSplit = { answers += "split$it" }, onKeepAsOne = { answers += "keep$it" }),
            )
        }

        onNodeWithText(getPluralString(Res.plurals.new_recipe_step_split_offer, 3, "3")).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_step_split)).performScrollTo().performClick()
        onNodeWithText(getString(Res.string.new_recipe_step_keep_as_one)).performScrollTo().performClick()

        assertEquals(listOf("split4", "keep4"), answers)
    }

    @Test
    fun content_noSplitOffered_showsNoOffer() = runComposeUiTest {
        setContent { RecipeFormScreen(filled, onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_step_split)).assertDoesNotExist()
    }

    @Test
    fun content_offline_saysSo() = runComposeUiTest {
        setContent { RecipeFormScreen(filled.copy(error = DataError.Network), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_error_network)).assertIsDisplayed()
    }

    @Test
    fun content_signedOut_asksToSignIn() = runComposeUiTest {
        setContent { RecipeFormScreen(filled.copy(error = DataError.Unauthorized), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_error_signed_out)).assertIsDisplayed()
    }

    @Test
    fun content_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeFormScreen(
                    filled.copy(
                        title = "Slow-roasted tomato and red pepper soup",
                        servings = "",
                        language = names.label("pt-BR"),
                        ingredients = listOf(
                            IngredientDraft(key = 0, name = "Ripe plum tomatoes", quantity = "1 3/4", unit = "tbsp", note = "peeled and roughly chopped"),
                            IngredientDraft(key = 1, name = "Basil", quantity = "lots"),
                        ),
                        steps = listOf(StepDraft(key = 0, text = "Preheat the oven to 200°C.\nRoast the tomatoes and peppers.")),
                        splitOffer = 0,
                        serverErrors = mapOf(
                            FormField.Title to "Title must be at most 120 characters.",
                            FormField.Step(0) to "A step must be at most 2000 characters.",
                        ),
                    ),
                    onBack = {},
                )
            }
        }

        assertNoTextCutOff()
    }

    @Test
    fun content_editing_saysEditRecipe() = runComposeUiTest {
        setContent { RecipeFormScreen(filled.copy(editing = true), onBack = {}) }

        onNodeWithText(getString(Res.string.edit_recipe_title)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_title)).assertDoesNotExist()
    }

    @Test
    fun content_editLoadFailed_explainsAndRetries() = runComposeUiTest {
        var retries = 0
        setContent { RecipeFormScreen(empty.copy(editing = true, loadError = DataError.Network), onBack = {}, onRetryLoad = { retries++ }) }

        onNodeWithText(getString(Res.string.recipe_detail_error)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).performClick()

        assertEquals(1, retries)
    }

    @Test
    fun content_conflictKeepMine_reportsIt() = runComposeUiTest {
        var kept = 0
        setContent { RecipeFormScreen(filled.copy(editing = true, conflict = Recipe("soup", "Soup")), onBack = {}, onKeepMyChanges = { kept++ }) }

        onNodeWithText(getString(Res.string.edit_recipe_conflict_title)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.edit_recipe_conflict_keep_mine)).performClick()

        assertEquals(1, kept)
    }

    @Test
    fun content_conflictLoadSaved_reportsIt() = runComposeUiTest {
        var loads = 0
        setContent { RecipeFormScreen(filled.copy(editing = true, conflict = Recipe("soup", "Soup")), onBack = {}, onLoadSavedVersion = { loads++ }) }

        onNodeWithText(getString(Res.string.edit_recipe_conflict_load_saved)).performClick()

        assertEquals(1, loads)
    }

    @Test
    fun content_conflictAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeFormScreen(filled.copy(editing = true, conflict = Recipe("soup", "Soup")), onBack = {})
            }
        }

        onNodeWithText(getString(Res.string.edit_recipe_conflict_text)).assertIsDisplayed()
        assertNoTextCutOff()
    }

    @Test
    fun content_firstRowNamedAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeFormScreen(filled, onBack = {}) } }

        onNodeWithText(getString(Res.string.new_recipe_ingredient_label, "1")).assertIsDisplayed()
        assertNoTextCutOff()
    }
}
