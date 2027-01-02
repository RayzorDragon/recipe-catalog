package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getString
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.link_picker_empty
import recipecatalog.app.feature.recipes.generated.resources.link_picker_loop
import recipecatalog.app.feature.recipes.generated.resources.link_picker_no_results
import recipecatalog.app.feature.recipes.generated.resources.link_picker_title
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_link_loop
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_link_add_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_link_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_linked_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_linked_unknown_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_loading
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_linked_version
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_keep_version
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_keep_version_hint
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_keep_version_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_used_newer
import recipecatalog.app.feature.recipes.generated.resources.retry

/** Linking an ingredient to another recipe from the form (RC-121): the picker and the ingredient row. */
@OptIn(ExperimentalTestApi::class)
class LinkPickerTest : ScreenTest() {

    private val choices = listOf(
        LinkChoice("crust", "Pie Crust"),
        LinkChoice("soup", "Slow-roasted tomato and red pepper soup"),
        LinkChoice("pie", "Apple Pie", makesLoop = true),
    )

    private val form = RecipeFormUiState(
        title = "Pie",
        servings = "8",
        ingredients = listOf(IngredientDraft(key = 0, name = "apples"), IngredientDraft(key = 5, name = "crust", recipeId = "crust")),
        steps = listOf(StepDraft(key = 0, text = "Bake.")),
        recipes = listOf(Recipe("crust", "Pie Crust")),
    )

    private fun recipe(id: String, vararg links: String) =
        Recipe(id, title = id, ingredients = links.map { Ingredient(it, recipeId = it) })

    private fun ComposeUiTest.showPicker(
        choices: List<LinkChoice>? = this@LinkPickerTest.choices,
        error: DataError? = null,
        callbacks: LinkPickerCallbacks = LinkPickerCallbacks(),
    ) = setContent { LinkPickerContent(choices, error, callbacks) }

    @Test
    fun linkChoices_newRecipe_offersEveryRecipe() {
        val choices = linkChoices(listOf(recipe("crust"), recipe("pie", "crust")), editedId = null)

        assertEquals(listOf(LinkChoice("crust", "crust"), LinkChoice("pie", "pie")), choices)
    }

    @Test
    fun linkChoices_editedRecipeUsedByOthers_leavesItOutAndMarksThoseAsLoops() {
        val recipes = listOf(recipe("crust"), recipe("pie", "crust"), recipe("menu", "pie"), recipe("soup"))

        val choices = linkChoices(recipes, editedId = "crust")

        assertEquals(listOf("pie" to true, "menu" to true, "soup" to false), choices.map { it.id to it.makesLoop })
    }

    @Test
    fun linkChoices_editedRecipeUsesOthers_offersThose() {
        val choices = linkChoices(listOf(recipe("crust"), recipe("pie", "crust")), editedId = "pie")

        assertEquals(listOf(LinkChoice("crust", "crust")), choices)
    }

    @Test
    fun linkChoices_otherRecipesAlreadyInALoop_finishes() {
        val choices = linkChoices(listOf(recipe("a", "b", "edited"), recipe("b", "a"), recipe("edited")), editedId = "edited")

        assertEquals(listOf(LinkChoice("a", "a", true), LinkChoice("b", "b", true)), choices)
    }

    @Test
    fun picker_recipeTapped_reportsIt() = runComposeUiTest {
        val picked = mutableListOf<String>()
        showPicker(callbacks = LinkPickerCallbacks(onPick = { picked += it }))

        onNodeWithText("Pie Crust").assertIsEnabled().performClick()

        assertEquals(listOf("crust"), picked)
    }

    @Test
    fun picker_recipeThatMakesALoop_saysWhyAndCantBePicked() = runComposeUiTest {
        val picked = mutableListOf<String>()
        showPicker(callbacks = LinkPickerCallbacks(onPick = { picked += it }))

        onNodeWithText("Apple Pie").performClick()

        onNodeWithText("Apple Pie").assertIsNotEnabled()
        onNodeWithText(getString(Res.string.link_picker_loop)).assertIsDisplayed()
        assertEquals(emptyList(), picked)
    }

    @Test
    fun picker_searched_showsOnlyMatchingTitles() = runComposeUiTest {
        showPicker()

        onNode(hasSetTextAction()).performTextInput(" pie ")

        onNodeWithText("Pie Crust").assertIsDisplayed()
        onNodeWithText("Apple Pie").assertIsDisplayed()
        onNodeWithText(choices[1].title).assertDoesNotExist()
    }

    @Test
    fun picker_searchWithNoMatch_saysSo() = runComposeUiTest {
        showPicker()

        onNode(hasSetTextAction()).performTextInput("pizza")

        onNodeWithText(getString(Res.string.link_picker_no_results, "pizza")).assertIsDisplayed()
    }

    @Test
    fun picker_noOtherRecipes_saysSo() = runComposeUiTest {
        showPicker(choices = emptyList())

        onNodeWithText(getString(Res.string.link_picker_empty)).assertIsDisplayed()
    }

    @Test
    fun picker_recipesLoading_saysSo() = runComposeUiTest {
        showPicker(choices = null)

        onNodeWithText(getString(Res.string.recipe_list_loading)).assertIsDisplayed()
    }

    @Test
    fun picker_recipesFailedToLoad_explainsAndRetries() = runComposeUiTest {
        var retries = 0
        showPicker(choices = null, error = DataError.Network, callbacks = LinkPickerCallbacks(onRetry = { retries++ }))

        onNodeWithText(getString(Res.string.retry)).performClick()

        onNodeWithText(getString(Res.string.recipe_list_error_network)).assertIsDisplayed()
        assertEquals(1, retries)
    }

    @Test
    fun picker_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { LinkPickerContent(choices, null, LinkPickerCallbacks()) } }

        assertNoTextCutOff()
    }

    @Test
    fun picker_choicesInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { LinkPickerContent(choices, null, LinkPickerCallbacks()) }

        screen.assertTextFits()
    }

    @Test
    fun picker_noOtherRecipesInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { LinkPickerContent(emptyList(), null, LinkPickerCallbacks()) }

        screen.assertTextFits()
    }

    @Test
    fun picker_failedToLoadInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { LinkPickerContent(null, DataError.Network, LinkPickerCallbacks()) }

        screen.assertTextFits()
    }

    @Test
    fun picker_loadingInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { LinkPickerContent(null, null, LinkPickerCallbacks()) }

        screen.assertTextFits()
    }

    @Test
    fun form_plainRowsLinkTapped_reportsTheRow() = runComposeUiTest {
        val linked = mutableListOf<Long>()
        setContent { RecipeFormScreen(form, onBack = {}, ingredientCallbacks = IngredientEditorCallbacks(onLink = { linked += it })) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_link_add_spoken, "1")).performScrollTo().performClick()

        assertEquals(listOf(0L), linked)
    }

    @Test
    fun form_linkedRow_namesTheRecipeAndReportsTheRemoval() = runComposeUiTest {
        val unlinked = mutableListOf<Long>()
        setContent { RecipeFormScreen(form, onBack = {}, ingredientCallbacks = IngredientEditorCallbacks(onUnlink = { unlinked += it })) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_link_remove, "2")).performScrollTo().performClick()

        onNodeWithContentDescription(getString(Res.string.new_recipe_linked_spoken, "2", "Pie Crust")).assertIsDisplayed()
        onNodeWithContentDescription(getString(Res.string.new_recipe_link_add_spoken, "2")).assertDoesNotExist()
        assertEquals(listOf(5L), unlinked)
    }

    @Test
    fun form_linkedRecipesTitleUnknown_saysItsMadeFromAnother() = runComposeUiTest {
        setContent { RecipeFormScreen(form.copy(recipes = null), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.new_recipe_linked_unknown_spoken, "2")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun form_serverRejectedTheLink_saysSoOnTheRow() = runComposeUiTest {
        val error = FieldError("ingredients[1].recipeId", FieldErrorCode.LINK_LOOP, "Server text")
        setContent { RecipeFormScreen(form.copy(serverErrors = mapOf(FormField.Ingredient(5, IngredientPart.Link) to error)), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_error_link_loop)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun form_pickingARecipe_showsThePickerAndReportsThePick() = runComposeUiTest {
        val picked = mutableListOf<String>()
        setContent { RecipeFormScreen(form.copy(linkingKey = 0), onBack = {}, linkPickerCallbacks = LinkPickerCallbacks(onPick = { picked += it })) }

        onNodeWithText("Pie Crust").performClick()

        onNodeWithText(getString(Res.string.link_picker_title)).assertIsDisplayed()
        assertEquals(listOf("crust"), picked)
    }

    @Test
    fun form_linkedRowsInLongerText_textFits() = runComposeUiTest {
        val error = FieldError("ingredients[1].recipeId", FieldErrorCode.LINK_LOOP, "Server text")
        val state = form.copy(
            ingredients = form.ingredients + IngredientDraft(key = 6, name = "sauce", recipeId = "unknown"),
            serverErrors = mapOf(FormField.Ingredient(5, IngredientPart.Link) to error),
        )

        val screen = setContentInLongerText { RecipeFormScreen(state, onBack = {}) }

        screen.assertTextFits()
    }

    // Links that stay on a version (RC-120).

    private fun keptForm(version: Int?, newer: Int? = null) = form.copy(
        ingredients = listOf(IngredientDraft(key = 5, name = "crust", recipeId = "crust", keepVersion = true, recipeVersion = version, newerRecipeVersion = newer)),
    )

    @Test
    fun form_linkedRow_offersToKeepTheVersionOffAtFirst() = runComposeUiTest {
        val changes = mutableListOf<Pair<Long, Boolean>>()
        setContent { RecipeFormScreen(form, onBack = {}, ingredientCallbacks = IngredientEditorCallbacks(onKeepVersion = { key, keep -> changes += key to keep })) }

        val switch = onNodeWithContentDescription(getString(Res.string.new_recipe_keep_version_spoken, "2", getString(Res.string.new_recipe_keep_version_hint)))
        switch.performScrollTo().assertIsOff().performClick()

        onNodeWithText(getString(Res.string.new_recipe_keep_version)).assertIsDisplayed()
        assertEquals(listOf(5L to true), changes)
    }

    @Test
    fun form_rowKeepingAnOlderVersion_saysWhichAndTurnsOff() = runComposeUiTest {
        val changes = mutableListOf<Pair<Long, Boolean>>()
        setContent {
            RecipeFormScreen(keptForm(version = 2, newer = 3), onBack = {}, ingredientCallbacks = IngredientEditorCallbacks(onKeepVersion = { key, keep -> changes += key to keep }))
        }

        val note = getString(Res.string.recipe_version_used_newer, "2")
        onNodeWithContentDescription(getString(Res.string.new_recipe_keep_version_spoken, "1", note)).performScrollTo().assertIsOn().performClick()

        onNodeWithText(note).assertIsDisplayed()
        assertEquals(listOf(5L to false), changes)
    }

    @Test
    fun form_plainRow_hasNoVersionSwitch() = runComposeUiTest {
        setContent { RecipeFormScreen(form.copy(ingredients = form.ingredients.take(1)), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_keep_version)).assertDoesNotExist()
    }

    @Test
    fun form_serverHasNoSuchVersion_saysSoOnTheRow() = runComposeUiTest {
        val error = FieldError("ingredients[0].recipeVersion", FieldErrorCode.INVALID_LINKED_VERSION, "Server text")
        setContent { RecipeFormScreen(keptForm(version = 9).copy(serverErrors = mapOf(FormField.Ingredient(5, IngredientPart.Link) to error)), onBack = {}) }

        onNodeWithText(getString(Res.string.new_recipe_error_linked_version)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun form_keptVersionInLongerText_textFits() = runComposeUiTest {
        val error = FieldError("ingredients[0].recipeVersion", FieldErrorCode.INVALID_LINKED_VERSION, "Server text")
        val state = keptForm(version = 2, newer = 3).copy(serverErrors = mapOf(FormField.Ingredient(5, IngredientPart.Link) to error))

        val screen = setContentInLongerText { RecipeFormScreen(state, onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun form_keptVersionAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeFormScreen(keptForm(version = 2, newer = 3), onBack = {}) } }

        assertNoTextCutOff()
    }

    @Test
    fun linkChoices_ownRecipeBeingDeleted_leavesItOut() {
        val choices = linkChoices(listOf(recipe("crust").copy(removalDate = "2027-01-31"), recipe("soup")), editedId = null)

        assertEquals(listOf("soup"), choices.map { it.id })
    }
}
