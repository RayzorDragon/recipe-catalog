package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import io.github.rayzordragon.recipecatalog.YieldParts
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.Allergen
import io.github.rayzordragon.recipecatalog.DietaryLabel
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.IngredientUnit
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.testing.FakeNumberFormat
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.platform.LocalNumberFormat
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.getString
import recipecatalog.app.designsystem.generated.resources.Res as SharedRes
import recipecatalog.app.designsystem.generated.resources.navigate_back
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_nut_free
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_vegan
import recipecatalog.app.feature.recipes.generated.resources.error_too_many_requests
import recipecatalog.app.feature.recipes.generated.resources.ingredient_linked_spoken
import recipecatalog.app.feature.recipes.generated.resources.open_recipe_action
import recipecatalog.app.feature.recipes.generated.resources.recipe_allergens_note
import recipecatalog.app.feature.recipes.generated.resources.recipe_contains
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_edit
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_loading
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_not_found
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_share
import recipecatalog.app.feature.recipes.generated.resources.recipe_equipment_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_ingredients_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_notes_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_owner_name
import recipecatalog.app.feature.recipes.generated.resources.recipe_related_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_double_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_half_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_one_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_triple_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_source_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_steps_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_used_in_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_sign_in
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_error_daily_limit
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_error_paused
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_sign_in
import recipecatalog.app.feature.recipes.generated.resources.recipe_translated
import recipecatalog.app.feature.recipes.generated.resources.recipe_translated_by_machine
import recipecatalog.app.feature.recipes.generated.resources.recipe_translated_show_original
import recipecatalog.app.feature.recipes.generated.resources.recipe_translated_show_translation
import recipecatalog.app.feature.recipes.generated.resources.recipe_translating
import recipecatalog.app.feature.recipes.generated.resources.retry

@OptIn(ExperimentalTestApi::class)
class RecipeDetailScreenTest : ScreenTest() {

    private val recipe = Recipe("a", "Pancakes", steps = listOf("Mix flour, milk and eggs."))

    @Test
    fun content_anyRecipe_showsTitleAndSteps() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}) }

        onNodeWithText("Pancakes").assertIsDisplayed()
        onNodeWithText("Mix flour, milk and eggs.").assertIsDisplayed()
    }

    @Test
    fun content_recipeWithOldBodyText_doesNotShowIt() = runComposeUiTest {
        val withBody = recipe.copy(body = "Old free-form text")

        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(withBody), onBack = {}) }

        onNodeWithText("Old free-form text").assertDoesNotExist()
    }

    @Test
    fun content_loading_showsNoTitleOrRecipe() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Loading, onBack = {}) }

        onNodeWithText("Pancakes").assertDoesNotExist()
        onNodeWithText(getString(Res.string.recipe_detail_loading)).assertIsDisplayed()
        onNodeWithContentDescription(getString(SharedRes.string.navigate_back)).assertIsDisplayed()
    }

    @Test
    fun content_networkError_explainsAndRetries() = runComposeUiTest {
        var retries = 0
        setContent { RecipeDetailScreen(RecipeDetailUiState.Error(DataError.Network), onBack = {}, onRetry = { retries++ }) }

        onNodeWithText(getString(Res.string.retry)).performClick()

        onNodeWithText(getString(Res.string.recipe_detail_error_network)).assertIsDisplayed()
        assertEquals(1, retries)
    }

    @Test
    fun content_serverError_saysItWentWrongOnOurSideAndOffersRetry() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Error(DataError.Server), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_detail_error_server)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertIsDisplayed()
    }

    @Test
    fun content_tooManyRequests_asksToSlowDownAndOffersRetry() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Error(DataError.TooManyRequests), onBack = {}) }

        onNodeWithText(getString(Res.string.error_too_many_requests)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertIsDisplayed()
    }

    @Test
    fun content_notFound_saysItIsGoneWithoutRetry() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Error(DataError.NotFound), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_detail_not_found)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertDoesNotExist()
    }

    // The expected lines are the acceptance criteria's wording (RC-19), so they
    // are written out rather than rebuilt from the string resources.
    private val squash = Recipe(
        id = "squash",
        title = "Roast Squash",
        ingredients = listOf(
            Ingredient("flour", quantity = 1.75, unit = "cup"),
            Ingredient("acorn squash", quantity = 2.0),
            Ingredient("salt", note = "to taste"),
            Ingredient("butter", quantity = 0.5, unit = "tbsp", note = "melted"),
        ),
    )

    @Test
    fun content_recipeWithIngredients_showsEachLineFormatted() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(squash), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_ingredients_heading)).assertIsDisplayed()
        onNodeWithText("1 ¾ cups flour").assertIsDisplayed()
        onNodeWithText("2 × acorn squash").assertIsDisplayed()
        onNodeWithText("½ tbsp butter, melted").assertIsDisplayed()
    }

    @Test
    fun content_ingredientWithoutQuantity_showsOnlyNameAndNote() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(squash), onBack = {}) }

        onNodeWithText("salt, to taste").assertIsDisplayed()
        onNodeWithText("0", substring = true).assertDoesNotExist()
    }

    @Test
    fun content_ingredientWithFraction_describesItInWordsForScreenReaders() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(squash), onBack = {}) }

        onNodeWithContentDescription("1 and three quarters cups flour").assertIsDisplayed()
        onNodeWithContentDescription("2 acorn squash").assertIsDisplayed()
        onNodeWithContentDescription("one half tablespoon butter, melted").assertIsDisplayed()
    }

    @Test
    fun content_phoneThatWritesAComma_showsDecimalsWithItAndFractionsAsUsual() = runComposeUiTest {
        val measured = squash.copy(ingredients = listOf(Ingredient("milk", 1.5, "l"), Ingredient("flour", 1.5, "cup")))

        setContent {
            CompositionLocalProvider(LocalNumberFormat provides FakeNumberFormat(',')) {
                RecipeDetailScreen(RecipeDetailUiState.Success(measured), onBack = {})
            }
        }

        onNodeWithText("1,5 l milk").assertIsDisplayed()
        onNodeWithContentDescription("1,5 liters milk").assertIsDisplayed()
        onNodeWithText("1 ½ cups flour").assertIsDisplayed()
    }

    @Test
    fun content_recipeWithoutIngredients_showsNoIngredientsHeading() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_ingredients_heading)).assertDoesNotExist()
    }

    @Test
    fun content_recipeWithEquipment_listsItUnderItsHeadingAboveTheIngredients() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(squash.copy(equipment = listOf("stand mixer", "8-inch springform pan"))), onBack = {}) }

        val heading = onNodeWithText(getString(Res.string.recipe_equipment_heading)).assertIsDisplayed().getBoundsInRoot().top
        val mixer = onNodeWithText("• stand mixer").assertIsDisplayed().getBoundsInRoot().top
        val pan = onNodeWithText("• 8-inch springform pan").assertIsDisplayed().getBoundsInRoot().top
        val ingredients = onNodeWithText(getString(Res.string.recipe_ingredients_heading)).getBoundsInRoot().top
        assertEquals(listOf(heading, mixer, pan, ingredients), listOf(heading, mixer, pan, ingredients).sorted())
    }

    @Test
    fun content_recipeWithoutEquipment_showsNoEquipmentHeading() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(squash), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_equipment_heading)).assertDoesNotExist()
    }

    // The expected lines are the acceptance criteria's wording (RC-27).
    @Test
    fun content_prep15Cook45WithoutTotal_showsTotalAsOneHr() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(prepMinutes = 15, cookMinutes = 45)), onBack = {}) }

        onNodeWithText("Prep 15 min").assertIsDisplayed()
        onNodeWithText("Cook 45 min").assertIsDisplayed()
        onNodeWithText("Total 1 hr").assertIsDisplayed()
    }

    @Test
    fun content_explicitTotal_showsItInsteadOfTheSum() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(prepMinutes = 20, cookMinutes = 10, totalMinutes = 750)), onBack = {}) }

        onNodeWithText("Total 12 hr 30 min").assertIsDisplayed()
        onNodeWithText("Total 30 min").assertDoesNotExist()
    }

    @Test
    fun content_ninetyMinutes_showsOneHrThirtyMin() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(cookMinutes = 90)), onBack = {}) }

        onNodeWithText("Cook 1 hr 30 min").assertIsDisplayed()
    }

    @Test
    fun content_noTimes_hidesTheTimesRow() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}) }

        onNodeWithText("Total", substring = true).assertDoesNotExist()
        onNodeWithText("Prep", substring = true).assertDoesNotExist()
    }

    @Test
    fun content_times_describesThemInWordsForScreenReaders() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(prepMinutes = 1, cookMinutes = 90)), onBack = {}) }

        onNodeWithContentDescription("Prep 1 minute").assertIsDisplayed()
        onNodeWithContentDescription("Cook 1 hour 30 minutes").assertIsDisplayed()
        onNodeWithContentDescription("Total 1 hour 31 minutes").assertIsDisplayed()
    }

    private val fiveSteps = listOf(
        "Whisk the dry ingredients.",
        "Whisk the wet ingredients.",
        "Combine them.",
        "Heat the pan.",
        "Cook until golden.",
    )

    @Test
    fun content_fiveSteps_showsThemNumberedOneToFiveInOrder() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(steps = fiveSteps)), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_steps_heading)).assertIsDisplayed()
        val stepTops = fiveSteps.map { onNodeWithText(it, useUnmergedTree = true).getBoundsInRoot().top }
        val numberTops = (1..5).map { onNodeWithText("$it.", useUnmergedTree = true).getBoundsInRoot().top }
        assertEquals(stepTops.sorted(), stepTops, "steps should be shown in order")
        assertEquals(stepTops, numberTops, "each number should sit beside its step")
    }

    @Test
    fun content_spanishRecipe_showsItsLanguageByNameAndReadsItWithoutTheSlash() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe, language = spanish), onBack = {}) }

        onNodeWithText("Language: Español / Spanish").assertIsDisplayed()
        onNodeWithContentDescription("Language: Español, Spanish").assertIsDisplayed()
    }

    private val english = LanguageLabel("en", "English")
    private val spanish = LanguageLabel("es", "Español", "Spanish")
    private val brazilian = LanguageLabel("pt-BR", "Português (Brasil)", "Portuguese (Brazil)")

    // The badge's text is the acceptance criterion's wording (RC-74).
    @Test
    fun content_twoLanguages_showsThemByNameAboveTheRest() = runComposeUiTest {
        val state = RecipeDetailUiState.Success(recipe.copy(servings = 4), availableLanguages = listOf(english, spanish))

        setContent { RecipeDetailScreen(state, onBack = {}) }

        val badge = onNodeWithText("English · Español").assertIsDisplayed().getBoundsInRoot()
        assertTrue(badge.bottom <= onNodeWithText("Serves 4").getBoundsInRoot().top)
        onNodeWithContentDescription("Available in English, Español").assertIsDisplayed()
    }

    @Test
    fun content_threeLanguages_showsThemAll() = runComposeUiTest {
        val state = RecipeDetailUiState.Success(recipe, availableLanguages = listOf(english, spanish, brazilian))

        setContent { RecipeDetailScreen(state, onBack = {}) }

        onNodeWithText("English · Español · Português (Brasil)").assertIsDisplayed()
    }

    @Test
    fun content_oneLanguage_showsNoLanguagesBadge() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe, availableLanguages = listOf(english)), onBack = {}) }

        onNodeWithText("English", substring = true).assertDoesNotExist()
    }

    @Test
    fun content_manyLanguagesAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val state = RecipeDetailUiState.Success(recipe, availableLanguages = listOf(english, spanish, brazilian))

        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeDetailScreen(state, onBack = {}) } }

        assertNoTextCutOff()
    }

    @Test
    fun content_languageThePhoneCantName_showsNoLanguageLine() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe, language = null), onBack = {}) }

        onNodeWithText("Language:", substring = true).assertDoesNotExist()
    }

    @Test
    fun content_ownerWithADisplayName_showsIt() = runComposeUiTest {
        val state = RecipeDetailUiState.Success(recipe.copy(ownerName = "Chef Ana"))

        setContent { RecipeDetailScreen(state, onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_owner_name, "Chef Ana")).assertIsDisplayed()
    }

    @Test
    fun content_ownerWithoutADisplayName_showsNoName() = runComposeUiTest {
        val label = getString(Res.string.recipe_owner_name, "")

        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}) }

        onNodeWithText(label.trim(), substring = true).assertDoesNotExist()
    }

    @Test
    fun content_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val longRecipe = recipe.copy(
            title = "Grandma's Slow-Roasted Tomato and Garlic Soup with Basil Oil",
            servings = 6,
            yieldLabel = "2 litres",
            prepMinutes = 20,
            cookMinutes = 95,
            equipment = listOf("8-inch springform pan"),
            language = "pt-BR",
            ownerName = "Wilhelmina of the Very Long Display Name, Baker 1st",
            ingredients = listOf(
                Ingredient("all-purpose flour", quantity = 1.75, unit = "cup"),
                Ingredient("baking soda", quantity = 0.5, unit = "tsp"),
                Ingredient("garlic cloves", quantity = 3.0, note = "peeled and smashed"),
            ),
        )

        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeDetailScreen(
                    RecipeDetailUiState.Success(longRecipe, language = LanguageLabel("pt-BR", "Português (Brasil)", "Portuguese (Brazil)")),
                    onBack = {},
                )
            }
        }

        assertNoTextCutOff()
    }

    @Test
    fun content_longStepAtLargestTextSize_wrapsFullyWithoutClipping() = runComposeUiTest {
        val longStep = "Fold the whipped egg whites into the batter in three additions, " +
            "turning the bowl a quarter turn each time and stopping as soon as no white streaks remain."
        setContent {
            // 3x covers iOS's largest accessibility size; Android tops out at 2x.
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 3f)) {
                RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(steps = listOf("Preheat.", longStep))), onBack = {})
            }
        }

        val step = onNodeWithText(longStep, useUnmergedTree = true).performScrollTo()

        val layouts = mutableListOf<TextLayoutResult>()
        step.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue(layout.lineCount > 3, "the step should wrap onto several lines, had ${layout.lineCount}")
        assertFalse(layout.hasVisualOverflow, "no part of the step should be cut off")
        step.assertIsDisplayed()
    }

    @Test
    fun content_recipeWithoutSteps_showsNoStepsHeading() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(steps = emptyList())), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_steps_heading)).assertDoesNotExist()
    }

    // "Serves 4" and "Serves 8 · 1 pie" are the acceptance criteria's wording (RC-25).
    @Test
    fun content_fourServings_showsServes4() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(servings = 4)), onBack = {}) }

        onNodeWithText("Serves 4").assertIsDisplayed()
    }

    @Test
    fun content_servingsAndYield_showsThemTogether() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(servings = 8, yieldLabel = "1 pie")), onBack = {}) }

        onNodeWithText("Serves 8 · 1 pie").assertIsDisplayed()
    }

    @Test
    fun content_noServingsOrYield_showsNoServesLine() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(servings = null, yieldLabel = null)), onBack = {}) }

        onNodeWithText("Serves", substring = true).assertDoesNotExist()
    }

    @Test
    fun content_recipeWithoutNotesOrSource_hidesBothSections() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(notes = null, source = null)), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_notes_heading)).assertDoesNotExist()
        onNodeWithText(getString(Res.string.recipe_source_heading)).assertDoesNotExist()
    }

    @Test
    fun content_blankNotesAndEmptySource_hidesBothSections() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(notes = "  ", source = RecipeSource())), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_notes_heading)).assertDoesNotExist()
        onNodeWithText(getString(Res.string.recipe_source_heading)).assertDoesNotExist()
    }

    @Test
    fun content_recipeWithNotesAndSource_showsThemUnderTheirHeadings() = runComposeUiTest {
        val withExtras = recipe.copy(
            notes = "Rest the batter for 10 minutes.",
            source = RecipeSource(name = "Salt, Fat, Acid, Heat", author = "Samin Nosrat"),
        )
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(withExtras), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_notes_heading)).performScrollTo().assertIsDisplayed()
        onNodeWithText("Rest the batter for 10 minutes.").performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_source_heading)).performScrollTo().assertIsDisplayed()
        onNodeWithText("Salt, Fat, Acid, Heat, by Samin Nosrat").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun content_sourceWithOnlyAnAuthor_creditsTheAuthor() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(source = RecipeSource(author = "Ana"))), onBack = {}) }

        onNodeWithText("By Ana").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sourceLink_tapped_opensTheUrl() = runComposeUiTest {
        val opened = mutableListOf<String>()
        val source = RecipeSource(name = "Example Kitchen", url = "https://example.com/pancakes")
        setContent {
            CompositionLocalProvider(LocalUriHandler provides RecordingUriHandler(opened)) {
                RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(source = source)), onBack = {})
            }
        }

        onNodeWithText("Example Kitchen").performScrollTo().performClick()

        assertEquals(listOf("https://example.com/pancakes"), opened)
    }

    @Test
    fun content_sourceWithOnlyAUrl_showsTheAddressAsTheLink() = runComposeUiTest {
        val source = RecipeSource(url = "https://example.com/pancakes")
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(source = source)), onBack = {}) }

        onNodeWithText("https://example.com/pancakes").performScrollTo().assertIsDisplayed()
    }

    private val applePie = Recipe(
        id = "apple-pie",
        title = "Apple Pie",
        ingredients = listOf(
            Ingredient("pie crust", quantity = 1.0, recipeId = "pie-crust"),
            Ingredient("apples", quantity = 6.0),
        ),
    )

    @Test
    fun linkedIngredient_tapped_opensThatRecipe() = runComposeUiTest {
        val opened = mutableListOf<String>()
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(applePie), onBack = {}, onOpenRecipe = { opened += it }) }

        onNodeWithText("1 × pie crust").performClick()

        assertEquals(listOf("pie-crust"), opened)
    }

    @Test
    fun plainIngredient_tapped_opensNothing() = runComposeUiTest {
        val opened = mutableListOf<String>()
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(applePie), onBack = {}, onOpenRecipe = { opened += it }) }

        onNodeWithText("6 × apples").assertHasNoClickAction().performClick()

        assertEquals(emptyList(), opened)
    }

    @Test
    fun content_linkedIngredient_announcesItAsALinkedRecipeThatOpens() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(applePie), onBack = {}) }

        val link = onNodeWithContentDescription(getString(Res.string.ingredient_linked_spoken, "1 pie crust"))

        link.assertHasClickAction()
        val label = link.fetchSemanticsNode().config[SemanticsActions.OnClick].label
        assertEquals(getString(Res.string.open_recipe_action), label)
    }

    @Test
    fun content_recipeUsedByOthers_listsThemUnderUsedIn() = runComposeUiTest {
        val crust = recipe.copy(id = "pie-crust", title = "Pie Crust", usedIn = listOf(RecipeReference("apple-pie", "Apple Pie"), RecipeReference("pecan-pie", "Pecan Pie")))
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(crust), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_used_in_heading)).performScrollTo().assertIsDisplayed()
        onNodeWithText("Apple Pie").performScrollTo().assertIsDisplayed()
        onNodeWithText("Pecan Pie").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun usedInRecipe_tapped_opensThatRecipe() = runComposeUiTest {
        val opened = mutableListOf<String>()
        val crust = recipe.copy(id = "pie-crust", title = "Pie Crust", usedIn = listOf(RecipeReference("apple-pie", "Apple Pie")))
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(crust), onBack = {}, onOpenRecipe = { opened += it }) }

        onNodeWithText("Apple Pie").performScrollTo().performClick()

        assertEquals(listOf("apple-pie"), opened)
    }

    @Test
    fun content_recipeNobodyUses_showsNoUsedInHeading() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(applePie), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_used_in_heading)).assertDoesNotExist()
    }

    // Related recipes (RC-117).
    private val roast = recipe.copy(
        title = "Roast Chicken",
        relatedRecipes = listOf(RecipeReference("gravy", "Pan Gravy"), RecipeReference("apple-pie", "Apple Pie")),
    )

    @Test
    fun content_relatedRecipes_listsThemInOrderUnderTheirHeading() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(roast), onBack = {}) }

        val heading = onNodeWithText(getString(Res.string.recipe_related_heading)).performScrollTo().assertIsDisplayed()
        val tops = listOf(heading, onNodeWithText("Pan Gravy"), onNodeWithText("Apple Pie")).map { it.fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
    }

    @Test
    fun relatedRecipe_tapped_opensThatRecipe() = runComposeUiTest {
        val opened = mutableListOf<String>()
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(roast), onBack = {}, onOpenRecipe = { opened += it }) }

        onNodeWithText("Pan Gravy").performScrollTo().performClick()

        assertEquals(listOf("gravy"), opened)
    }

    @Test
    fun content_noRelatedRecipes_showsNoRelatedHeading() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(applePie), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_related_heading)).assertDoesNotExist()
    }

    @Test
    fun content_relatedRecipeAlsoLinkedAndUsedIn_showsItInEachPlace() = runComposeUiTest {
        val crust = RecipeReference("pie-crust", "Pie Crust")
        val pie = applePie.copy(relatedRecipes = listOf(crust), usedIn = listOf(crust))

        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(pie), onBack = {}) }

        onNodeWithText("1 × pie crust").assertExists()
        onAllNodesWithText("Pie Crust").assertCountEquals(2)
    }

    @Test
    fun content_relatedRecipe_announcesItAsALinkWithItsTitle() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(roast), onBack = {}) }

        val link = onNodeWithContentDescription(getString(Res.string.ingredient_linked_spoken, "Pan Gravy"))

        link.assertHasClickAction()
        val label = link.fetchSemanticsNode().config[SemanticsActions.OnClick].label
        assertEquals(getString(Res.string.open_recipe_action), label)
    }

    @Test
    fun content_relatedRecipesAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeDetailScreen(RecipeDetailUiState.Success(roast), onBack = {}) }
        }

        assertNoTextCutOff()
    }

    // Scaling (RC-26).
    private val scalable = squash.copy(servings = 4, yieldLabel = "24 cookies")

    @Test
    fun scaleChip_tapped_reportsThatScale() = runComposeUiTest {
        val picked = mutableListOf<RecipeScale>()
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(scalable), onBack = {}, onScale = { picked += it }) }

        onNodeWithContentDescription(getString(Res.string.recipe_scale_double_spoken)).performClick()

        assertEquals(listOf(RecipeScale.DOUBLE), picked)
    }

    @Test
    fun content_doubled_showsDoubledServingsYieldAndAmounts() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(scalable, RecipeScale.DOUBLE), onBack = {}) }

        onNodeWithText("Serves 8 · 48 cookies").assertIsDisplayed()
        onNodeWithText("3 ½ cups flour").assertIsDisplayed()
        onNodeWithText("4 × acorn squash").assertIsDisplayed()
        onNodeWithText("1 tbsp butter, melted").assertIsDisplayed()
        onNodeWithText("salt, to taste").assertIsDisplayed()
    }

    @Test
    fun content_scale_marksOnlyThatChipSelected() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(scalable, RecipeScale.HALF), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.recipe_scale_half_spoken)).assertIsSelected().assertHasClickAction()
        onNodeWithContentDescription(getString(Res.string.recipe_scale_one_spoken)).assertIsNotSelected()
        onNodeWithContentDescription(getString(Res.string.recipe_scale_double_spoken)).assertIsNotSelected()
        onNodeWithContentDescription(getString(Res.string.recipe_scale_triple_spoken)).assertIsNotSelected()
    }

    @Test
    fun content_oddServingsHalved_showsAFractionAndSaysItInWords() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(scalable.copy(servings = 3, yieldLabel = null), RecipeScale.HALF), onBack = {}) }

        onNodeWithText("Serves 1 ½").assertIsDisplayed()
        onNodeWithContentDescription("Serves 1 and one half").assertIsDisplayed()
    }

    @Test
    fun content_onePieDoubled_showsAndSaysThePlural() = runComposeUiTest {
        val pie = scalable.copy(yieldLabel = "1 pie", yieldParts = YieldParts(1.0, "pie", "pies"))
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(pie, RecipeScale.DOUBLE), onBack = {}) }

        onNodeWithText("Serves 8 · 2 pies").assertIsDisplayed()
        onNodeWithContentDescription("Serves 8 · 2 pies").assertIsDisplayed()
    }

    @Test
    fun content_scaledYieldWithoutLeadingNumber_hidesTheYield() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(scalable.copy(yieldLabel = "one loaf"), RecipeScale.DOUBLE), onBack = {}) }

        onNodeWithText("Serves 8").assertIsDisplayed()
        onNodeWithText("loaf", substring = true).assertDoesNotExist()
    }

    @Test
    fun content_linkedIngredientDoubled_scalesItsCount() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(applePie, RecipeScale.DOUBLE), onBack = {}) }

        onNodeWithText("2 × pie crust").assertIsDisplayed()
        onNodeWithText("12 × apples").assertIsDisplayed()
    }

    @Test
    fun content_recipeWithoutAmounts_showsNoScaleChips() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(ingredients = listOf(Ingredient("salt", note = "to taste")))), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.recipe_scale_double_spoken)).assertDoesNotExist()
    }

    @Test
    fun backButton_tapped_callsOnBackOnce() = runComposeUiTest {
        var backs = 0
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = { backs++ }) }

        onNodeWithContentDescription(getString(SharedRes.string.navigate_back)).performClick()

        assertEquals(1, backs, "onBack should be called once")
    }

    private class RecordingUriHandler(private val opened: MutableList<String>) : UriHandler {
        override fun openUri(uri: String) {
            opened += uri
        }
    }

    @Test
    fun content_ownRecipe_offersEditAndReportsTheTap() = runComposeUiTest {
        var edits = 0
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(canEdit = true)), onBack = {}, onEdit = { edits++ }) }

        onNodeWithContentDescription(getString(Res.string.recipe_detail_edit)).performClick()

        assertEquals(1, edits)
    }

    @Test
    fun content_someoneElsesRecipe_offersNoEdit() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.recipe_detail_edit)).assertDoesNotExist()
    }

    // Sharing a link (RC-44).

    @Test
    fun shareButton_tapped_reportsTheTap() = runComposeUiTest {
        var shares = 0
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}, onShare = { shares++ }) }

        onNodeWithContentDescription(getString(Res.string.recipe_detail_share)).performClick()

        assertEquals(1, shares)
    }

    @Test
    fun content_olderVersion_offersNoShare() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(newerVersion = 2)), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.recipe_detail_share)).assertDoesNotExist()
    }

    @Test
    fun content_notFound_offersNoShare() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Error(DataError.NotFound), onBack = {}) }

        onNodeWithContentDescription(getString(Res.string.recipe_detail_share)).assertDoesNotExist()
    }

    // Allergens and dietary labels (RC-31).

    @Test
    fun content_ingredientsWithAllergens_sumsThemUpWithTheNote() = runComposeUiTest {
        val custard = recipe.copy(ingredients = listOf(Ingredient("eggs", allergens = listOf("eggs")), Ingredient("cream", allergens = listOf("milk"))))

        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(custard), onBack = {}) }

        onNodeWithText("Contains: milk, eggs").assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_allergens_note)).assertIsDisplayed()
    }

    @Test
    fun content_linkedRecipeWithAllergens_includesThemInTheSummary() = runComposeUiTest {
        val tart = recipe.copy(
            ingredients = listOf(
                Ingredient("pie crust", recipeId = "crust", linkedAllergens = listOf("milk", "wheat")),
                Ingredient("eggs", allergens = listOf("eggs")),
            ),
        )

        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(tart), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_contains, "milk, eggs, wheat")).assertIsDisplayed()
    }

    @Test
    fun content_dietaryLabels_namesEachWithTheNote() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe.copy(dietaryLabels = listOf("vegan", "nut-free"))), onBack = {}) }

        onNodeWithText(getString(Res.string.dietary_label_vegan)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.dietary_label_nut_free)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_allergens_note)).assertIsDisplayed()
    }

    @Test
    fun content_codesAddedLater_showsThemAsTheyAre() = runComposeUiTest {
        val newer = recipe.copy(ingredients = listOf(Ingredient("celery", allergens = listOf("celery"))), dietaryLabels = listOf("keto"))

        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(newer), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_contains, "celery")).assertIsDisplayed()
        onNodeWithText("keto").assertIsDisplayed()
    }

    @Test
    fun content_noAllergensOrLabels_showsNoNote() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_allergens_note)).assertDoesNotExist()
        onNodeWithText("Contains", substring = true).assertDoesNotExist()
    }

    @Test
    fun content_everyAllergenAndLabelAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val everything = recipe.copy(
            ingredients = listOf(Ingredient("everything", allergens = Allergen.entries.map { it.code })),
            dietaryLabels = DietaryLabel.entries.map { it.code },
        )

        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeDetailScreen(RecipeDetailUiState.Success(everything), onBack = {}) }
        }

        assertNoTextCutOff()
    }

    // Translating (RC-76, RC-79).

    private val panqueques = TranslatedRecipe(
        "es", recipeVersion = 1, machineTranslated = true, title = "Panqueques", steps = listOf("Mezcla harina, leche y huevos."),
    )

    @Test
    fun content_translationOffered_asksForItWhenTapped() = runComposeUiTest {
        var asked = 0
        val state = RecipeDetailUiState.Success(recipe, translation = TranslationState.Offered(spanish))
        setContent { RecipeDetailScreen(state, onBack = {}, translation = TranslationCallbacks(onTranslate = { asked++ })) }

        onNodeWithText(getString(Res.string.recipe_translate, "Español")).performClick()

        assertEquals(1, asked)
    }

    @Test
    fun content_noTranslationToOffer_showsNoButton() = runComposeUiTest {
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}) }

        onNodeWithText("Translate", substring = true).assertDoesNotExist()
    }

    @Test
    fun content_translating_saysSoAndKeepsTheOriginal() = runComposeUiTest {
        val state = RecipeDetailUiState.Success(recipe, translation = TranslationState.InProgress(spanish))

        setContent { RecipeDetailScreen(state, onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_translating, "Español")).assertExists()
        onNodeWithText("Mix flour, milk and eggs.").assertExists()
    }

    @Test
    fun content_translationFailed_explainsRetriesAndKeepsTheOriginal() = runComposeUiTest {
        var asked = 0
        var error: DataError by mutableStateOf(DataError.Server)
        setContent {
            val state = RecipeDetailUiState.Success(recipe, translation = TranslationState.Failed(spanish, error))
            RecipeDetailScreen(state, onBack = {}, translation = TranslationCallbacks(onTranslate = { asked++ }))
        }

        onNodeWithText(getString(Res.string.retry)).performClick()

        assertEquals(1, asked)
        onNodeWithText("Mix flour, milk and eggs.").assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_translate_error_server)).assertIsDisplayed()
        error = DataError.Network
        onNodeWithText(getString(Res.string.recipe_translate_error_network)).assertIsDisplayed()
    }

    @Test
    fun content_translationLimitReached_saysSoWithoutRetry() = runComposeUiTest {
        var error: DataError by mutableStateOf(DataError.DailyTranslationLimit)
        setContent {
            RecipeDetailScreen(RecipeDetailUiState.Success(recipe, translation = TranslationState.Failed(spanish, error)), onBack = {})
        }

        onNodeWithText(getString(Res.string.recipe_translate_error_daily_limit)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertDoesNotExist()
        error = DataError.TranslationsPaused
        onNodeWithText(getString(Res.string.recipe_translate_error_paused)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertDoesNotExist()
        onNodeWithText("Mix flour, milk and eggs.").assertIsDisplayed()
    }

    @Test
    fun content_translationNeedsSignIn_offersToSignIn() = runComposeUiTest {
        var signIns = 0
        val state = RecipeDetailUiState.Success(recipe, translation = TranslationState.NeedsSignIn(spanish))
        setContent { RecipeDetailScreen(state, onBack = {}, translation = TranslationCallbacks(onSignIn = { signIns++ })) }

        onNodeWithText(getString(Res.string.recipe_list_sign_in)).performClick()

        onNodeWithText(getString(Res.string.recipe_translate_sign_in)).assertIsDisplayed()
        assertEquals(1, signIns)
    }

    @Test
    fun content_machineTranslated_showsItLabeledWithAWayBack() = runComposeUiTest {
        var original: Boolean? = null
        val state = RecipeDetailUiState.Success(recipe, language = english, translation = TranslationState.Ready(spanish, panqueques))
        setContent { RecipeDetailScreen(state, onBack = {}, translation = TranslationCallbacks(onShowOriginal = { original = it })) }

        onNodeWithText(getString(Res.string.recipe_translated_show_original)).performClick()

        listOf("Panqueques", "Mezcla harina, leche y huevos.", getString(Res.string.recipe_translated_by_machine), "Language: Español / Spanish")
            .forEach { onNodeWithText(it).assertIsDisplayed() }
        assertEquals(true, original)
    }

    @Test
    fun content_personTranslated_isNotLabeledAsMachine() = runComposeUiTest {
        val state = RecipeDetailUiState.Success(recipe, translation = TranslationState.Ready(spanish, panqueques.copy(machineTranslated = false)))

        setContent { RecipeDetailScreen(state, onBack = {}) }

        onNodeWithText(getString(Res.string.recipe_translated)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_translated_by_machine)).assertDoesNotExist()
    }

    @Test
    fun content_showingOriginal_offersTheTranslationAgain() = runComposeUiTest {
        var original: Boolean? = null
        val state = RecipeDetailUiState.Success(recipe, translation = TranslationState.Ready(spanish, panqueques, showingOriginal = true))
        setContent { RecipeDetailScreen(state, onBack = {}, translation = TranslationCallbacks(onShowOriginal = { original = it })) }

        onNodeWithText(getString(Res.string.recipe_translated_show_translation, "Español")).performClick()

        onNodeWithText("Mix flour, milk and eggs.").assertIsDisplayed()
        assertEquals(false, original)
    }

    @Test
    fun content_everyTranslationStateInLongerText_textFits() = runComposeUiTest {
        val states = listOf(
            TranslationState.Offered(brazilian),
            TranslationState.NeedsSignIn(brazilian),
            TranslationState.Failed(brazilian, DataError.Network),
            TranslationState.Failed(brazilian, DataError.Server),
            TranslationState.Failed(brazilian, DataError.DailyTranslationLimit),
            TranslationState.Failed(brazilian, DataError.TranslationsPaused),
            TranslationState.Ready(brazilian, panqueques),
            TranslationState.Ready(brazilian, panqueques.copy(machineTranslated = false)),
            TranslationState.Ready(brazilian, panqueques, showingOriginal = true),
        )
        var translation: TranslationState by mutableStateOf(states.first())

        val screen = setContentInLongerText { RecipeDetailScreen(RecipeDetailUiState.Success(recipe, translation = translation), onBack = {}) }

        states.forEach {
            translation = it
            screen.assertTextFits()
        }
    }

    // Longer text, as in a translation (RC-70).

    @Test
    fun content_everySectionInLongerText_textFits() = runComposeUiTest {
        val full = recipe.copy(
            servings = 6,
            yieldLabel = "2 litres",
            prepMinutes = 80,
            cookMinutes = 95,
            equipment = listOf("8-inch springform pan"),
            ingredients = IngredientUnit.entries.map { Ingredient("flour", quantity = 1.75, unit = it.code) } +
                Ingredient("Tomato sauce", quantity = 2.0, recipeId = "sauce", note = "warm", linkedAllergens = Allergen.entries.map { it.code }),
            dietaryLabels = DietaryLabel.entries.map { it.code },
            steps = listOf("Preheat the oven.", "Bake until golden."),
            notes = "Better the next day.",
            source = RecipeSource("Soups", "Ana Cruz", "https://example.com"),
            relatedRecipes = listOf(RecipeReference("c", "Garlic Bread"), RecipeReference("b", "Lasagne")),
            usedIn = listOf(RecipeReference("b", "Lasagne")),
            canEdit = true,
            ownerName = "Chef Ana",
        )
        val state = RecipeDetailUiState.Success(full, language = brazilian, availableLanguages = listOf(brazilian, english, spanish))

        val screen = setContentInLongerText { RecipeDetailScreen(state, onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_loadErrorsInLongerText_textFits() = runComposeUiTest {
        var error: DataError by mutableStateOf(DataError.Network)

        val screen = setContentInLongerText { RecipeDetailScreen(RecipeDetailUiState.Error(error), onBack = {}) }

        listOf(DataError.Network, DataError.Server, DataError.NotFound).forEach {
            error = it
            screen.assertTextFits()
        }
    }
}
