package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.IngredientUnit
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.Allergen
import io.github.rayzordragon.recipecatalog.DietaryLabel
import io.github.rayzordragon.recipecatalog.LabelConflict
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.testing.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.testing.FakeNumberFormat
import io.github.rayzordragon.recipecatalog.platform.LocalNumberFormat
import io.github.rayzordragon.recipecatalog.platform.label
import io.github.rayzordragon.recipecatalog.platform.recipeLanguages
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_gluten_free
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_vegan
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_vegetarian
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_conflict_keep_mine
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_conflict_load_saved
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_conflict_text
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_conflict_title
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_title
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_add_equipment
import recipecatalog.app.feature.recipes.generated.resources.label_conflict_line
import recipecatalog.app.feature.recipes.generated.resources.label_conflict_save
import recipecatalog.app.feature.recipes.generated.resources.label_conflict_title
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_add_ingredient
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_add_step
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergen_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergen_suggestion_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergens_add_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergens_flagged_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_amount_invalid
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_heading
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_problem
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_summary
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_equipment_label
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_equipment_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_network
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_signed_out
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_source_empty
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_unit
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_field_servings
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_field_title
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_field_yield
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_amount_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_label
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_note_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_unit_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_down
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_up
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_save
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_saving
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_servings_not_a_number
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_source_author
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_source_name
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_source_url
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_source_url_invalid
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_keep_as_one
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_label
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_split
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_split_offer
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_tag_add_suggestion
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_tag_input
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_tag_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_cook
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_hours_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_minutes_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_prep
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_total
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_total_too_short
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_title
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_unit_none
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_yield_plural
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_yield_singular
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_discard
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_keep_editing
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_save
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_text
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_text_incomplete
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_title
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_restored
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_restored_ok
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_start_over
import recipecatalog.app.feature.recipes.generated.resources.recipe_notes_heading
import recipecatalog.app.feature.recipes.generated.resources.retry
import recipecatalog.app.feature.recipes.generated.resources.unit_cup_spoken
import recipecatalog.app.feature.recipes.generated.resources.unit_tbsp_spoken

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
                FormField.Servings to FieldError("field", "Servings must be at most 100."),
                FormField.Ingredient(1, IngredientPart.Name) to FieldError("field", "Name is too long."),
                FormField.Ingredient(0, IngredientPart.Unit) to FieldError("field", "Unknown unit."),
            ),
            otherErrors = listOf(FieldError("field", "Yield can't be empty.")),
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

        onNodeWithText(getString(Res.string.new_recipe_amount_invalid, "1.5")).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsNotEnabled()
    }

    @Test
    fun content_amountGroupedWrongly_saysHowToWriteIt() = runComposeUiTest {
        val row = IngredientDraft(key = 0, name = "flour", quantity = "1,00,0")

        setContent { RecipeFormScreen(filled.copy(ingredients = listOf(row), thousandsMark = ','), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_amount_invalid, "1.5")).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsNotEnabled()
    }

    @Test
    fun content_thousandsAsThePhoneWritesThem_showsNoError() = runComposeUiTest {
        val row = IngredientDraft(key = 0, name = "flour", quantity = "1,000,000")

        setContent { RecipeFormScreen(filled.copy(ingredients = listOf(row), thousandsMark = ','), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_amount_invalid, "1.5")).assertDoesNotExist()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsEnabled()
    }

    @Test
    fun content_phoneThatWritesAComma_showsTheExampleWithIt() = runComposeUiTest {
        val state = filled.copy(ingredients = listOf(IngredientDraft(key = 0, name = "flour", quantity = "lots")))

        setContent {
            CompositionLocalProvider(LocalNumberFormat provides FakeNumberFormat(',')) { RecipeFormScreen(state, onBack = {}) }
        }

        onNodeWithText(getString(Res.string.new_recipe_amount_invalid, "1,5")).performScrollTo().assertIsDisplayed()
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
                            FormField.Title to FieldError("field", "Title must be at most 120 characters."),
                            FormField.Step(0) to FieldError("field", "A step must be at most 2000 characters."),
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

        onNodeWithText(getString(Res.string.recipe_detail_error_network)).assertIsDisplayed()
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

    private val withDetails = filled.copy(
        detailsExpanded = true,
        details = RecipeDetailsDraft(
            notes = "Better the next day.",
            yieldLabel = "6 bowls",
            equipment = listOf(EquipmentDraft(0, "blender"), EquipmentDraft(1, "large pot")),
            prep = DurationDraft(minutes = "15"),
            cook = DurationDraft(hours = "1"),
            sourceName = "Soups",
            tags = listOf("soup", "vegan"),
            tagInput = "we",
        ),
        knownTags = listOf("weeknight", "dessert"),
    )

    @Test
    fun content_detailsClosed_saysWhatsInsideAndReportsTheTap() = runComposeUiTest {
        var toggles = 0
        setContent { RecipeFormScreen(filled, onBack = {}, detailsCallbacks = RecipeDetailsCallbacks(onToggle = { toggles++ })) }

        onNodeWithText(getString(Res.string.new_recipe_details_summary), substring = true).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_notes_heading)).assertDoesNotExist()
        onNodeWithText(getString(Res.string.new_recipe_details_heading), substring = true).performClick()

        assertEquals(1, toggles)
    }

    @Test
    fun content_detailsClosedWithAProblem_saysSo() = runComposeUiTest {
        val state = filled.copy(details = RecipeDetailsDraft(sourceUrl = "example.com"))
        setContent { RecipeFormScreen(state, onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_details_problem)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsNotEnabled()
    }

    @Test
    fun content_detailsOpen_showsEveryOptionalField() = runComposeUiTest {
        setContent { RecipeFormScreen(withDetails, onBack = {}) }

        onNodeWithText("Better the next day.").performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_field_yield)).performScrollTo().assertIsDisplayed()
        val prep = getString(Res.string.new_recipe_time_prep)
        onNodeWithContentDescription(getString(Res.string.new_recipe_time_minutes_spoken, prep), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_time_cook)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_time_total)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_equipment_label, "2")).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_source_name)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_source_author)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_source_url)).performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription(getString(Res.string.new_recipe_tag_remove, "vegan")).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_tag_input)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun content_sourceUrlNotAWebAddress_saysHowToWriteIt() = runComposeUiTest {
        val state = withDetails.copy(details = withDetails.details.copy(sourceUrl = "example.com/soup"))
        setContent { RecipeFormScreen(state, onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_source_url_invalid)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsNotEnabled()
    }

    @Test
    fun content_totalLessThanPrepAndCook_saysSo() = runComposeUiTest {
        val state = withDetails.copy(details = withDetails.details.copy(total = DurationDraft(minutes = "30")))
        setContent { RecipeFormScreen(state, onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_time_total_too_short)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun content_timeTyped_reportsTheTimeWithItsHoursAndMinutes() = runComposeUiTest {
        val times = mutableListOf<Pair<TimeKind, DurationDraft>>()
        setContent { RecipeFormScreen(withDetails, onBack = {}, detailsCallbacks = RecipeDetailsCallbacks(onTimeChange = { kind, time -> times += kind to time })) }
        val cook = getString(Res.string.new_recipe_time_cook)

        onNode(hasSetTextAction() and hasAnyDescendant(hasContentDescription(getString(Res.string.new_recipe_time_minutes_spoken, cook))), useUnmergedTree = true)
            .performScrollTo().performTextInput("5")

        assertEquals(listOf(TimeKind.Cook to DurationDraft(hours = "1", minutes = "5")), times)
    }

    @Test
    fun content_equipmentRemoveTapped_reportsTheRow() = runComposeUiTest {
        val removed = mutableListOf<Long>()
        setContent { RecipeFormScreen(withDetails, onBack = {}, detailsCallbacks = RecipeDetailsCallbacks(onRemoveEquipment = { removed += it })) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_equipment_remove, "2")).performScrollTo().performClick()

        assertEquals(listOf(1L), removed)
    }

    @Test
    fun content_addEquipmentTapped_reportsIt() = runComposeUiTest {
        var adds = 0
        setContent { RecipeFormScreen(withDetails, onBack = {}, detailsCallbacks = RecipeDetailsCallbacks(onAddEquipment = { adds++ })) }

        onNodeWithText(getString(Res.string.new_recipe_add_equipment)).performScrollTo().performClick()

        assertEquals(1, adds)
    }

    @Test
    fun content_tagSuggestionTapped_reportsThatTag() = runComposeUiTest {
        val added = mutableListOf<String?>()
        setContent { RecipeFormScreen(withDetails, onBack = {}, detailsCallbacks = RecipeDetailsCallbacks(onAddTag = { added += it })) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_tag_add_suggestion, "weeknight")).performScrollTo().performClick()

        assertEquals(listOf<String?>("weeknight"), added)
    }

    @Test
    fun content_tagChipTapped_reportsTheRemoval() = runComposeUiTest {
        val removed = mutableListOf<String>()
        setContent { RecipeFormScreen(withDetails, onBack = {}, detailsCallbacks = RecipeDetailsCallbacks(onRemoveTag = { removed += it })) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_tag_remove, "soup")).performScrollTo().performClick()

        assertEquals(listOf("soup"), removed)
    }

    @Test
    fun content_detailsAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val state = withDetails.copy(
            details = withDetails.details.copy(
                sourceUrl = "example.com",
                total = DurationDraft(minutes = "20"),
                cook = DurationDraft(hours = "1.5"),
            ),
            serverErrors = mapOf(FormField.Equipment(0) to FieldError("field", "Equipment must be at most 200 characters.")),
        )
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeFormScreen(state, onBack = {}) } }

        onNodeWithText(getString(Res.string.new_recipe_tag_input)).performScrollTo()
        assertNoTextCutOff()
    }

    @Test
    fun content_detailsClosedAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val state = filled.copy(details = RecipeDetailsDraft(sourceUrl = "example.com"))
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeFormScreen(state, onBack = {}) } }

        onNodeWithText(getString(Res.string.new_recipe_details_problem)).performScrollTo()
        assertNoTextCutOff()
    }

    // Unsaved changes (RC-53).

    private fun inDialog(text: String) = hasText(text) and hasAnyAncestor(isDialog())

    @Test
    fun content_leavingWithChanges_asksAndReportsSave() = runComposeUiTest {
        var saves = 0
        setContent {
            RecipeFormScreen(filled.copy(leaving = true), onBack = {}, unsavedChangesCallbacks = UnsavedChangesCallbacks(onSaveAndLeave = { saves++ }))
        }

        onNodeWithText(getString(Res.string.recipe_form_leave_title)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_form_leave_text)).assertIsDisplayed()
        onNode(inDialog(getString(Res.string.recipe_form_leave_save))).performClick()

        assertEquals(1, saves)
    }

    @Test
    fun content_leavingDiscardTapped_reportsIt() = runComposeUiTest {
        var discards = 0
        setContent {
            RecipeFormScreen(filled.copy(leaving = true), onBack = {}, unsavedChangesCallbacks = UnsavedChangesCallbacks(onDiscard = { discards++ }))
        }

        onNode(inDialog(getString(Res.string.recipe_form_leave_discard))).performClick()

        assertEquals(1, discards)
    }

    @Test
    fun content_leavingKeepEditingTapped_reportsIt() = runComposeUiTest {
        var keeps = 0
        setContent {
            RecipeFormScreen(filled.copy(leaving = true), onBack = {}, unsavedChangesCallbacks = UnsavedChangesCallbacks(onKeepEditing = { keeps++ }))
        }

        onNode(inDialog(getString(Res.string.recipe_form_leave_keep_editing))).performClick()

        assertEquals(1, keeps)
    }

    @Test
    fun content_leavingWithSomethingMissing_offersNoSave() = runComposeUiTest {
        setContent { RecipeFormScreen(empty.copy(title = "Soup", leaving = true), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_form_leave_text_incomplete)).assertIsDisplayed()
        onNode(inDialog(getString(Res.string.recipe_form_leave_save))).assertDoesNotExist()
        onNode(inDialog(getString(Res.string.recipe_form_leave_discard))).assertIsDisplayed()
    }

    @Test
    fun content_leavingAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeFormScreen(filled.copy(leaving = true), onBack = {})
            }
        }

        onNodeWithText(getString(Res.string.recipe_form_leave_text)).assertIsDisplayed()
        assertNoTextCutOff()
    }

    @Test
    fun content_restored_saysSoAndReportsStartOver() = runComposeUiTest {
        var startOvers = 0
        setContent {
            RecipeFormScreen(filled.copy(restored = true), onBack = {}, unsavedChangesCallbacks = UnsavedChangesCallbacks(onStartOver = { startOvers++ }))
        }

        onNodeWithText(getString(Res.string.recipe_form_restored)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_form_start_over)).performClick()

        assertEquals(1, startOvers)
    }

    @Test
    fun content_restoredOkTapped_reportsIt() = runComposeUiTest {
        var dismissals = 0
        setContent {
            RecipeFormScreen(filled.copy(restored = true), onBack = {}, unsavedChangesCallbacks = UnsavedChangesCallbacks(onDismissRestored = { dismissals++ }))
        }

        onNodeWithText(getString(Res.string.recipe_form_restored_ok)).performClick()

        assertEquals(1, dismissals)
    }

    @Test
    fun content_notRestored_saysNothingAboutLastTime() = runComposeUiTest {
        setContent { RecipeFormScreen(filled, onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_form_restored)).assertDoesNotExist()
    }

    @Test
    fun content_restoredAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeFormScreen(filled.copy(restored = true), onBack = {})
            }
        }

        onNodeWithText(getString(Res.string.recipe_form_restored)).assertIsDisplayed()
        assertNoTextCutOff()
    }

    @Test
    fun content_serverRejectedFieldsWithKnownCodes_showsTheAppsOwnText() = runComposeUiTest {
        val state = filled.copy(
            serverErrors = mapOf(
                FormField.Servings to FieldError("servings", FieldErrorCode.INVALID_SERVINGS, "Server text 1"),
                FormField.Ingredient(0, IngredientPart.Unit) to FieldError("ingredients[0].unit", FieldErrorCode.INVALID_UNIT, "Server text 2"),
            ),
            otherErrors = listOf(FieldError("source", FieldErrorCode.SOURCE_EMPTY, "Server text 3")),
        )

        setContent { RecipeFormScreen(state, onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_error_source_empty)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_servings_not_a_number)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_error_unit)).performScrollTo().assertIsDisplayed()
        onAllNodesWithText("Server text", substring = true).assertCountEquals(0)
    }

    @Test
    fun content_serverRejectedAFieldWithAnUnknownCode_showsTheServersText() = runComposeUiTest {
        val error = FieldError("title", "Title must be at most 120 characters.", code = "TITLE_TOO_LONG")

        setContent { RecipeFormScreen(filled.copy(serverErrors = mapOf(FormField.Title to error)), onBack = {}) }

        onNodeWithText("Title must be at most 120 characters.").assertIsDisplayed()
    }

    @Test
    fun content_rejectedForAReasonTheAppDoesNotKnow_showsTheServersText() = runComposeUiTest {
        val state = filled.copy(error = DataError.Rejected("You've reached today's limit."))

        setContent { RecipeFormScreen(state, onBack = {}) }

        onNodeWithText("You've reached today's limit.").assertIsDisplayed()
    }

    /** The codes a recipe's fields can have; the Account screen shows the display name's (RC-129). */
    private val recipeCodes = FieldErrorCode.entries.filterNot { "DISPLAY_NAME" in it.name }

    @Test
    fun content_everyKnownCodeAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val errors = recipeCodes.map { FieldError("field", it, "Server text") }

        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                Column(Modifier.verticalScroll(rememberScrollState())) { errors.forEach { ErrorText(it.text()) } }
            }
        }

        onAllNodesWithText("Server text").assertCountEquals(0)
        assertNoTextCutOff()
    }

    // Longer text, as in a translation (RC-70).

    @Test
    fun content_emptyFormInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeFormScreen(empty, onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_everythingToFixInLongerText_textFits() = runComposeUiTest {
        val state = withDetails.copy(
            editing = true,
            restored = true,
            servings = "a few",
            ingredients = listOf(
                IngredientDraft(key = 0, name = "tomatoes", quantity = "lots"),
                IngredientDraft(key = 1, name = "salt", unit = "tbsp"),
                IngredientDraft(key = 2, quantity = "2"),
            ),
            steps = listOf(StepDraft(key = 0, text = "Preheat the oven.\nRoast the tomatoes.")),
            splitOffer = 0,
            details = withDetails.details.copy(
                sourceUrl = "example.com",
                total = DurationDraft(minutes = "20"),
                cook = DurationDraft(hours = "1.5"),
            ),
            error = DataError.Network,
        )

        val screen = setContentInLongerText { RecipeFormScreen(state, onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_detailsClosedWithAProblemInLongerText_textFits() = runComposeUiTest {
        val state = filled.copy(details = RecipeDetailsDraft(sourceUrl = "example.com"))

        val screen = setContentInLongerText { RecipeFormScreen(state, onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_everyUnitInLongerText_nameFitsItsField() = runComposeUiTest {
        val rows = IngredientUnit.entries.mapIndexed { index, unit -> IngredientDraft(key = index.toLong(), name = "x", quantity = "1", unit = unit.code) }

        val screen = setContentInLongerText { RecipeFormScreen(filled.copy(ingredients = rows), onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_unitMenuInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeFormScreen(filled.copy(ingredients = filled.ingredients.take(1)), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_ingredient_unit_spoken, "1")).performScrollTo().performClick()

        screen.assertTextFits()
    }

    @Test
    fun content_conflictInLongerText_textFits() = runComposeUiTest {
        val state = filled.copy(editing = true, conflict = Recipe("soup", "Soup"))

        val screen = setContentInLongerText { RecipeFormScreen(state, onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_leavingInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeFormScreen(filled.copy(leaving = true), onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_leavingIncompleteInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeFormScreen(empty.copy(title = "Soup", leaving = true), onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_everyServerErrorInLongerText_textFits() = runComposeUiTest {
        val state = filled.copy(otherErrors = recipeCodes.map { FieldError("field", it, "Server text") })

        val screen = setContentInLongerText { RecipeFormScreen(state, onBack = {}) }

        screen.assertTextFits()
    }

    // The warning about dietary labels (RC-31).

    private val contradicted = filled.copy(
        labelConflicts = listOf(
            LabelConflict(DietaryLabel.VEGAN, listOf(Allergen.MILK, Allergen.EGGS)),
            LabelConflict(DietaryLabel.NUT_FREE, listOf(Allergen.TREE_NUTS)),
        ),
    )

    @Test
    fun content_labelsContradicted_saysWhichAndSavesAnyway() = runComposeUiTest {
        var saves = 0
        setContent { RecipeFormScreen(contradicted, onBack = {}, onSaveDespiteLabels = { saves++ }) }

        onNodeWithText(getString(Res.string.label_conflict_title)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.label_conflict_line, getString(Res.string.dietary_label_vegan), "milk, eggs")).assertIsDisplayed()
        onNodeWithText(getString(Res.string.label_conflict_save)).performClick()

        assertEquals(1, saves)
    }

    @Test
    fun content_labelsContradictedKeepEditing_reportsIt() = runComposeUiTest {
        var dismissals = 0
        setContent { RecipeFormScreen(contradicted, onBack = {}, onDismissLabelConflicts = { dismissals++ }) }

        onNodeWithText(getString(Res.string.recipe_form_leave_keep_editing)).performClick()

        assertEquals(1, dismissals)
    }

    @Test
    fun content_labelsContradictedAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeFormScreen(contradicted, onBack = {}) } }

        onNodeWithText(getString(Res.string.label_conflict_title)).assertIsDisplayed()
        assertNoTextCutOff()
    }

    @Test
    fun content_labelsContradictedInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeFormScreen(contradicted, onBack = {}) }

        screen.assertTextFits()
    }

    // Flagging allergens and picking dietary labels (RC-52).

    /** A chip: its label's content description may be on the chip itself or on the text in it. */
    private fun isOrContains(description: String) =
        hasContentDescription(description) or hasAnyDescendant(hasContentDescription(description))

    private val veganWithButter = filled.copy(
        ingredients = listOf(
            IngredientDraft(key = 0, name = "egg noodles", allergens = listOf("eggs")),
            IngredientDraft(key = 1, name = "butter"),
        ),
        dietaryLabels = listOf("vegan"),
    )

    @Test
    fun content_allergensOpened_offersEveryOneAndReportsTheTap() = runComposeUiTest {
        val taps = mutableListOf<Pair<Long, String>>()
        val callbacks = IngredientEditorCallbacks(onAllergenClick = { key, code -> taps += key to code })
        setContent { RecipeFormScreen(veganWithButter, onBack = {}, ingredientCallbacks = callbacks) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_allergens_add_spoken, "2")).performScrollTo().performClick()
        val names = listOf("milk", "eggs", "fish", "shellfish", "tree nuts", "peanuts", "wheat", "soy", "sesame")
        names.forEach { onNodeWithContentDescription(getString(Res.string.new_recipe_allergen_spoken, "2", it)).performScrollTo().assertIsDisplayed() }
        onNodeWithContentDescription(getString(Res.string.new_recipe_allergen_spoken, "2", "tree nuts")).performClick()

        assertEquals(listOf(1L to "tree-nuts"), taps)
    }

    @Test
    fun content_ingredientWithAllergens_namesThemAndMarksThemInTheList() = runComposeUiTest {
        setContent { RecipeFormScreen(veganWithButter, onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_allergens_flagged_spoken, "1", "eggs")).performScrollTo().performClick()

        onNode(isSelectable() and isOrContains(getString(Res.string.new_recipe_allergen_spoken, "1", "eggs"))).assertIsSelected()
        onNode(isSelectable() and isOrContains(getString(Res.string.new_recipe_allergen_spoken, "1", "milk"))).assertIsNotSelected()
    }

    @Test
    fun content_butter_suggestsMilkAndReportsTheTap() = runComposeUiTest {
        val taps = mutableListOf<Pair<Long, String>>()
        val callbacks = IngredientEditorCallbacks(onAllergenClick = { key, code -> taps += key to code })
        setContent { RecipeFormScreen(veganWithButter, onBack = {}, ingredientCallbacks = callbacks) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_allergen_suggestion_spoken, "2", "milk")).performScrollTo().performClick()

        assertEquals(listOf(1L to "milk"), taps)
    }

    @Test
    fun content_butterInAnotherLanguage_suggestsNothing() = runComposeUiTest {
        setContent { RecipeFormScreen(veganWithButter.copy(languageTag = "de"), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_allergen_suggestion_spoken, "2", "milk")).assertDoesNotExist()
    }

    @Test
    fun content_dietaryLabelTapped_reportsItsCode() = runComposeUiTest {
        val taps = mutableListOf<String>()
        setContent { RecipeFormScreen(veganWithButter, onBack = {}, onDietaryLabelClick = { taps += it }) }

        onNodeWithText(getString(Res.string.dietary_label_vegan)).performScrollTo().assertIsSelected()
        onNodeWithText(getString(Res.string.dietary_label_gluten_free)).performScrollTo().assertIsNotSelected().performClick()

        assertEquals(listOf("gluten-free"), taps)
    }

    @Test
    fun content_veganWithEggs_warnsInTheFormAndCanStillSave() = runComposeUiTest {
        setContent { RecipeFormScreen(veganWithButter, onBack = {}) }

        val warning = getString(Res.string.label_conflict_line, getString(Res.string.dietary_label_vegan), "eggs")
        onNodeWithText(warning).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsEnabled()
    }

    @Test
    fun content_labelTheIngredientsFit_showsNoWarning() = runComposeUiTest {
        setContent { RecipeFormScreen(veganWithButter.copy(dietaryLabels = listOf("vegetarian")), onBack = {}) }

        val warning = getString(Res.string.label_conflict_line, getString(Res.string.dietary_label_vegetarian), "eggs")
        onNodeWithText(warning).assertDoesNotExist()
    }

    @Test
    fun content_allergensOpenAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeFormScreen(veganWithButter, onBack = {}) } }

        onNodeWithContentDescription(getString(Res.string.new_recipe_allergens_flagged_spoken, "1", "eggs")).performScrollTo().performClick()

        assertNoTextCutOff()
    }

    @Test
    fun content_allergensAndLabelsInLongerText_textFits() = runComposeUiTest {
        val every = Allergen.entries.map { it.code }
        val state = veganWithButter.copy(
            ingredients = listOf(IngredientDraft(key = 0, name = "trail mix", allergens = every), IngredientDraft(key = 1, name = "egg noodles in butter")),
            dietaryLabels = DietaryLabel.entries.map { it.code },
        )

        val screen = setContentInLongerText { RecipeFormScreen(state, onBack = {}) }

        screen.assertTextFits()
    }

    // A failed save on a form that's scrolled down (RC-127).

    /** Long enough to scroll on any screen the tests run on. */
    private val long = filled.copy(steps = List(30) { StepDraft(key = it.toLong(), text = "Stir ${it + 1} times.") })

    private val networkError = DataError.Network

    @Test
    fun content_saveFailsAfterTypingTheLastStep_showsWhyAndKeepsTheStepInView() = runComposeUiTest {
        var state by mutableStateOf(long.copy(saving = true))
        setContent { RecipeFormScreen(state, onBack = {}) }
        onNodeWithText("Stir 30 times.").performScrollTo().performClick()

        state = long.copy(error = networkError)

        onNodeWithText(getString(Res.string.new_recipe_error_network)).assertIsDisplayed()
        onNodeWithText("Stir 30 times.").assertIsDisplayed()
        onNodeWithText("Tomato Soup").assertIsNotDisplayed()
    }

    @Test
    fun content_formScrolledAfterAFailedSave_keepsTheMessageInView() = runComposeUiTest {
        setContent { RecipeFormScreen(long.copy(error = networkError), onBack = {}) }

        onNodeWithText("Stir 30 times.").performScrollTo()

        onNodeWithText(getString(Res.string.new_recipe_error_network)).assertIsDisplayed()
    }

    @Test
    fun content_saveFailsTwiceForTheSameReason_showsItAgain() = runComposeUiTest {
        var state by mutableStateOf(long.copy(error = networkError))
        setContent { RecipeFormScreen(state, onBack = {}) }
        onNodeWithText("Stir 30 times.").performScrollTo()
        state = long.copy(saving = true)
        onNodeWithText(getString(Res.string.new_recipe_error_network)).assertDoesNotExist()

        state = long.copy(error = networkError)

        onNodeWithText(getString(Res.string.new_recipe_error_network)).assertIsDisplayed()
    }

    @Test
    fun content_saveFails_announcesTheReasonOnce() = runComposeUiTest {
        setContent { RecipeFormScreen(long.copy(error = networkError), onBack = {}) }

        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion), useUnmergedTree = true)
            .assertCountEquals(1)
            .assertAll(hasText(getString(Res.string.new_recipe_error_network)))
    }

    @Test
    fun content_saveFailsAt200Percent_showsAllOfItAndSave() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeFormScreen(long.copy(error = networkError), onBack = {}) }
        }

        onNodeWithText(getString(Res.string.new_recipe_error_network)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_save)).assertIsDisplayed().assertIsEnabled()
        assertNoTextCutOff()
    }

    @Test
    fun content_fieldsRejectedWhileScrolledDown_scrollsToTheFirstOnTheForm() = runComposeUiTest {
        var state by mutableStateOf(long.copy(saving = true))
        var scrolled = 0
        setContent {
            RecipeFormScreen(state, onBack = {}, onScrolledToRejected = { scrolled++; state = state.copy(scrollToRejected = false) })
        }
        onNodeWithText("Stir 30 times.").performScrollTo()

        state = long.copy(
            // Not in the form's order: the first on the form counts, not the first in the answer.
            serverErrors = mapOf(
                FormField.Step(28) to FieldError("field", "Step is too long."),
                FormField.Servings to FieldError("field", "Too many servings."),
            ),
            scrollToRejected = true,
        )

        onNodeWithText("Too many servings.").assertIsDisplayed()
        onNodeWithText("4").assertIsDisplayed()
        onNodeWithText("Step is too long.").assertIsNotDisplayed()
        assertEquals(1, scrolled)
    }

    @Test
    fun content_detailRejectedInAClosedSection_scrollsDownToIt() = runComposeUiTest {
        var state by mutableStateOf(long.copy(saving = true))
        setContent { RecipeFormScreen(state, onBack = {}, onScrolledToRejected = { state = state.copy(scrollToRejected = false) }) }

        state = long.copy(
            serverErrors = mapOf(FormField.Tags to FieldError("field", "Too many tags.")),
            detailsExpanded = true,
            scrollToRejected = true,
        )

        onNodeWithText("Too many tags.").assertIsDisplayed()
    }

    @Test
    fun content_rejectedStepTallerThanTheScreen_showsItsError() = runComposeUiTest {
        val tall = long.copy(steps = listOf(StepDraft(key = 0, text = List(200) { "Stir." }.joinToString("\n"))))
        var state by mutableStateOf(tall.copy(saving = true))
        setContent { RecipeFormScreen(state, onBack = {}, onScrolledToRejected = { state = state.copy(scrollToRejected = false) }) }

        state = tall.copy(
            serverErrors = mapOf(FormField.Step(0) to FieldError("field", "Step is too long.")),
            scrollToRejected = true,
        )

        onNodeWithText("Step is too long.", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun content_rejectedFieldAlreadyScrolledTo_leavesTheFormWhereItIs() = runComposeUiTest {
        val rejected = long.copy(serverErrors = mapOf(FormField.Title to FieldError("field", "Title is too long.")))
        setContent { RecipeFormScreen(rejected, onBack = {}) }

        onNodeWithText("Stir 30 times.").performScrollTo()

        onNodeWithText("Stir 30 times.").assertIsDisplayed()
        onNodeWithText("Title is too long.").assertIsNotDisplayed()
    }

    // The yield's other form (RC-118).

    @Test
    fun content_yieldOfOneInEnglish_showsTheSuggestedPluralAndReportsChanges() = runComposeUiTest {
        val typed = mutableListOf<String>()
        val state = withDetails.copy(languageTag = "en", details = withDetails.details.copy(yieldLabel = "1 pie"))
        setContent { RecipeFormScreen(state, onBack = {}, detailsCallbacks = RecipeDetailsCallbacks(onOtherYieldFormChange = { typed += it })) }

        onNodeWithText(getString(Res.string.new_recipe_yield_plural)).performScrollTo().assertIsDisplayed()
        onNode(hasSetTextAction() and hasText("pies")).performTextReplacement("tarts")

        assertEquals(listOf("tarts"), typed)
    }

    @Test
    fun content_yieldOfSeveral_asksForTheSingular() = runComposeUiTest {
        setContent { RecipeFormScreen(withDetails, onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_yield_singular)).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_yield_plural)).assertDoesNotExist()
    }

    @Test
    fun content_yieldOnlyText_asksForNoOtherForm() = runComposeUiTest {
        val state = withDetails.copy(details = withDetails.details.copy(yieldLabel = "2-3 dozen"))
        setContent { RecipeFormScreen(state, onBack = {}) }

        onNodeWithText("2-3 dozen").performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_yield_singular)).assertDoesNotExist()
        onNodeWithText(getString(Res.string.new_recipe_yield_plural)).assertDoesNotExist()
    }

    @Test
    fun content_yieldOfOneInLongerText_textFits() = runComposeUiTest {
        val state = withDetails.copy(languageTag = "es", details = withDetails.details.copy(yieldLabel = "1 torta"))

        val screen = setContentInLongerText { RecipeFormScreen(state, onBack = {}) }

        screen.assertTextFits()
    }
}
