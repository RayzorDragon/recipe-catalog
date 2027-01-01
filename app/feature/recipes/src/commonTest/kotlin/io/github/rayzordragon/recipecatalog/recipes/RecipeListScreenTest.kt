package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.getString
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.account_open
import recipecatalog.app.feature.recipes.generated.resources.clear_filter
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_gluten_free
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_vegan
import recipecatalog.app.feature.recipes.generated.resources.error_too_many_requests
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_open
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_add_first
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_discard
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_discard_cancel
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_discard_title
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_edit_untitled
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_new
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_open
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_empty
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_empty_signed_out
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_filter_empty
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_label_filter_empty
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_loading
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_refresh
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_refresh_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_refresh_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_refreshing
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_sign_in
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_title
import recipecatalog.app.feature.recipes.generated.resources.retry
import recipecatalog.app.feature.recipes.generated.resources.settings_open

@OptIn(ExperimentalTestApi::class)
class RecipeListScreenTest : ScreenTest() {

    private val pancakes = Recipe("a", "Pancakes", "Mix and fry.")
    private val soup = Recipe("b", "Soup", "Simmer.")

    @Test
    fun content_loading_showsProgressIndicator() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Loading(), onRetry = {}, onRecipeClick = {}) }

        onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_list_loading)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_list_title)).assertIsDisplayed()
    }

    @Test
    fun content_signedIn_showsNewRecipeAndReportsTheTap() = runComposeUiTest {
        var taps = 0
        setContent {
            RecipeListScreen(
                RecipeListUiState.Success(listOf(pancakes), canCreateRecipe = true),
                onRetry = {},
                onRecipeClick = {},
                onNewRecipeClick = { taps++ },
            )
        }

        onNode(hasText(getString(Res.string.new_recipe_open)) and hasClickAction()).performClick()

        assertEquals(1, taps)
    }

    @Test
    fun content_signedOut_hidesNewRecipe() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Success(listOf(pancakes)), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.new_recipe_open), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun content_noRecipesSignedIn_offersToAddTheFirst() = runComposeUiTest {
        var taps = 0
        val state = RecipeListUiState.Success(emptyList(), canCreateRecipe = true)
        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}, onNewRecipeClick = { taps++ }) }

        onNodeWithText(getString(Res.string.recipe_list_add_first)).performClick()

        onNodeWithText(getString(Res.string.recipe_list_empty)).assertIsDisplayed()
        assertEquals(1, taps)
    }

    @Test
    fun content_noRecipesSignedOut_offersToSignIn() = runComposeUiTest {
        var taps = 0
        setContent {
            RecipeListScreen(RecipeListUiState.Success(emptyList()), onRetry = {}, onRecipeClick = {}, onAccountClick = { taps++ })
        }

        onNodeWithText(getString(Res.string.recipe_list_sign_in)).performClick()

        onNodeWithText(getString(Res.string.recipe_list_empty_signed_out)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_list_add_first)).assertDoesNotExist()
        assertEquals(1, taps)
    }

    @Test
    fun content_noRecipesAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeListScreen(RecipeListUiState.Success(emptyList()), onRetry = {}, onRecipeClick = {}) }
        }

        onNodeWithText(getString(Res.string.recipe_list_sign_in)).assertIsDisplayed()
        assertNoTextCutOff()
    }

    @Test
    fun content_successWithRecipes_showsEveryTitle() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Success(listOf(pancakes, soup)), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText("Pancakes").assertIsDisplayed()
        onNodeWithText("Soup").assertIsDisplayed()
    }

    @Test
    fun content_networkError_saysTheServerWasNotReachedAndOffersRetry() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Error(DataError.Network), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.recipe_list_error_network)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertIsDisplayed()
    }

    @Test
    fun content_serverError_saysItWentWrongOnOurSideAndOffersRetry() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Error(DataError.Server), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.recipe_list_error_server)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertIsDisplayed()
    }

    @Test
    fun content_tooManyRequests_asksToSlowDownAndOffersRetry() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Error(DataError.TooManyRequests), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.error_too_many_requests)).assertIsDisplayed()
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
    fun accountButton_tapped_callsOnAccountClick() = runComposeUiTest {
        var clicks = 0
        setContent {
            RecipeListScreen(RecipeListUiState.Loading(), onRetry = {}, onRecipeClick = {}, onAccountClick = { clicks++ })
        }

        onNodeWithContentDescription(getString(Res.string.account_open)).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun settingsButton_tapped_callsOnSettingsClick() = runComposeUiTest {
        var clicks = 0
        setContent {
            RecipeListScreen(RecipeListUiState.Loading(), onRetry = {}, onRecipeClick = {}, onSettingsClick = { clicks++ })
        }

        onNodeWithContentDescription(getString(Res.string.settings_open)).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun retryButton_tapped_callsOnRetryOnce() = runComposeUiTest {
        var retries = 0
        setContent { RecipeListScreen(RecipeListUiState.Error(DataError.Network), onRetry = { retries++ }, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.retry)).performClick()

        assertEquals(1, retries, "onRetry should be called once")
    }

    @Test
    fun content_recipesWithTags_showsAChipPerTagWithTheSelectedOneChecked() = runComposeUiTest {
        val state = RecipeListUiState.Success(listOf(pancakes), tags = listOf("breakfast", "quick"), selectedTag = "quick")

        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        onNodeWithText("breakfast").assertIsNotSelected()
        onNodeWithText("quick").assertIsSelected()
        onNodeWithText("Pancakes").assertIsDisplayed()
    }

    @Test
    fun tagChip_click_raisesThatTag() = runComposeUiTest {
        val clicked = mutableListOf<String>()
        val state = RecipeListUiState.Success(listOf(pancakes, soup), tags = listOf("breakfast", "dinner"))
        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}, onTagClick = { clicked += it }) }

        onNodeWithText("dinner").performClick()

        assertEquals(listOf("dinner"), clicked)
    }

    @Test
    fun content_filterMatchesNothing_saysSoAndOffersToClearIt() = runComposeUiTest {
        val state = RecipeListUiState.Success(emptyList(), tags = listOf("dessert"), selectedTag = "dessert")

        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.recipe_list_filter_empty, "dessert")).assertIsDisplayed()
        onNodeWithText(getString(Res.string.clear_filter)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_list_empty)).assertDoesNotExist()
    }

    @Test
    fun clearFilterButton_click_raisesClearFilter() = runComposeUiTest {
        var clears = 0
        val state = RecipeListUiState.Success(emptyList(), tags = listOf("dessert"), selectedTag = "dessert")
        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}, onClearFilter = { clears++ }) }

        onNodeWithText(getString(Res.string.clear_filter)).performClick()

        assertEquals(1, clears)
    }

    @Test
    fun content_filtering_keepsTheChipsAndShowsProgress() = runComposeUiTest {
        val state = RecipeListUiState.Success(listOf(pancakes), listOf("breakfast"), "breakfast", isFiltering = true)

        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        onNodeWithText("breakfast").assertIsDisplayed()
        onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        onNodeWithText("Pancakes").assertDoesNotExist()
    }

    @Test
    fun content_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val recipes = listOf(
            Recipe("a", "Grandma's Slow-Roasted Tomato and Garlic Soup with Basil Oil"),
            Recipe("b", "Buttermilk Pancakes"),
        )

        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeListScreen(RecipeListUiState.Success(recipes, tags = listOf("breakfast", "soup")), onRetry = {}, onRecipeClick = {})
            }
        }

        assertNoTextCutOff()
    }

    // Dietary labels (RC-31).

    private val labeled = RecipeListUiState.Success(listOf(pancakes), tags = listOf("breakfast"), dietaryLabels = listOf("vegan", "gluten-free"))

    @Test
    fun content_recipesWithLabels_showsTheirChipsBeforeTheTags() = runComposeUiTest {
        setContent { RecipeListScreen(labeled.copy(selectedLabel = "vegan"), onRetry = {}, onRecipeClick = {}) }

        val vegan = onNodeWithText(getString(Res.string.dietary_label_vegan)).assertIsSelected()
        val glutenFree = onNodeWithText(getString(Res.string.dietary_label_gluten_free)).assertIsNotSelected()
        val tag = onNodeWithText("breakfast").assertIsNotSelected()
        val lefts = listOf(vegan, glutenFree, tag).map { it.getBoundsInRoot().left }
        assertEquals(lefts.sorted(), lefts)
    }

    @Test
    fun labelChip_click_raisesItsCode() = runComposeUiTest {
        val clicked = mutableListOf<String>()
        setContent { RecipeListScreen(labeled, onRetry = {}, onRecipeClick = {}, onLabelClick = { clicked += it }) }

        onNodeWithText(getString(Res.string.dietary_label_gluten_free)).performClick()

        assertEquals(listOf("gluten-free"), clicked)
    }

    @Test
    fun content_tagSpelledLikeALabelCode_showsBothChips() = runComposeUiTest {
        val state = RecipeListUiState.Success(listOf(pancakes), tags = listOf("vegan"), dietaryLabels = listOf("vegan"))

        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        onNodeWithText("vegan").assertIsDisplayed()
        onNodeWithText(getString(Res.string.dietary_label_vegan)).assertIsDisplayed()
    }

    @Test
    fun content_labelFilterMatchesNothing_namesTheLabel() = runComposeUiTest {
        val state = labeled.copy(recipes = emptyList(), selectedLabel = "vegan")

        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        val vegan = getString(Res.string.dietary_label_vegan)
        onNodeWithText(getString(Res.string.recipe_list_label_filter_empty, vegan)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.clear_filter)).assertIsDisplayed()
    }

    @Test
    fun content_labelsAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val state = labeled.copy(recipes = emptyList(), selectedLabel = "vegan")

        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) } }

        assertNoTextCutOff()
    }

    @Test
    fun content_labelFilterMatchesNothingInLongerText_textFits() = runComposeUiTest {
        val state = labeled.copy(recipes = emptyList(), selectedLabel = "vegan")

        val screen = setContentInLongerText { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        screen.assertTextFits()
    }

    // A filter that fails to load (RC-134).

    private val veganFailed = RecipeListUiState.Error(DataError.Network, filters = labeled.copy(selectedLabel = "vegan").filters)

    @Test
    fun content_filterFailedToLoad_showsTheChipsAboveTheError() = runComposeUiTest {
        setContent { RecipeListScreen(veganFailed, onRetry = {}, onRecipeClick = {}) }

        val chip = onNodeWithText(getString(Res.string.dietary_label_vegan)).assertIsDisplayed().assertIsSelected()
        onNodeWithText("breakfast").assertIsNotSelected()
        val message = onNodeWithText(getString(Res.string.recipe_list_error_network)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertIsDisplayed()
        assertTrue(chip.getBoundsInRoot().bottom <= message.getBoundsInRoot().top, "The chips should be above the error")
    }

    @Test
    fun filterChips_tappedAfterAFailedLoad_raiseTheirFilter() = runComposeUiTest {
        val clicked = mutableListOf<String>()
        setContent {
            RecipeListScreen(
                veganFailed,
                onRetry = {},
                onRecipeClick = {},
                onTagClick = { clicked += "tag $it" },
                onLabelClick = { clicked += "label $it" },
            )
        }

        onNodeWithText(getString(Res.string.dietary_label_vegan)).performClick()
        onNodeWithText("breakfast").performClick()

        assertEquals(listOf("label vegan", "tag breakfast"), clicked)
    }

    @Test
    fun retryButton_tappedAfterAFilterFailed_callsOnRetry() = runComposeUiTest {
        var retries = 0
        setContent { RecipeListScreen(veganFailed, onRetry = { retries++ }, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.retry)).performClick()

        assertEquals(1, retries)
    }

    @Test
    fun content_allRecipesFailedAfterAFilter_showsTheChipsWithNoneSelected() = runComposeUiTest {
        val state = RecipeListUiState.Error(DataError.Network, filters = labeled.filters)

        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.dietary_label_vegan)).assertIsNotSelected()
        onNodeWithText("breakfast").assertIsNotSelected()
        onNodeWithText(getString(Res.string.retry)).assertIsDisplayed()
    }

    @Test
    fun content_firstLoadFailed_showsNoChips() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Error(DataError.Network), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.retry)).assertIsDisplayed()
        onNode(isSelectable()).assertDoesNotExist()
    }

    @Test
    fun content_loadingAgainAfterAFilterFailed_keepsTheChips() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Loading(filters = veganFailed.filters), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.dietary_label_vegan)).assertIsSelected()
        onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
    }

    @Test
    fun content_filterFailedToLoadAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeListScreen(veganFailed, onRetry = {}, onRecipeClick = {}) } }

        assertNoTextCutOff()
    }

    @Test
    fun content_filterFailedToLoadInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeListScreen(veganFailed, onRetry = {}, onRecipeClick = {}) }

        screen.assertTextFits()
    }

    // Unsaved drafts (RC-53).

    private val drafts = listOf(UnsavedDraft(null, "Bread"), UnsavedDraft("b", ""))

    @Test
    fun content_unsavedDrafts_namesEachAndReportsWhichToOpen() = runComposeUiTest {
        var opened: UnsavedDraft? = null
        setContent {
            RecipeListScreen(
                RecipeListUiState.Error(DataError.Network, unsavedDrafts = drafts),
                onRetry = {},
                onRecipeClick = {},
                onOpenDraft = { opened = it },
            )
        }

        onNodeWithText(getString(Res.string.recipe_list_draft_new, "Bread")).assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_list_draft_edit_untitled)).assertIsDisplayed()
        onAllNodesWithText(getString(Res.string.recipe_list_draft_open))[1].performClick()

        assertEquals(UnsavedDraft("b", ""), opened)
    }

    @Test
    fun content_discardDraftTapped_asksFirstThenReportsIt() = runComposeUiTest {
        var discarded: UnsavedDraft? = null
        setContent {
            RecipeListScreen(
                RecipeListUiState.Success(listOf(soup), unsavedDrafts = drafts),
                onRetry = {},
                onRecipeClick = {},
                onDiscardDraft = { discarded = it },
            )
        }

        onAllNodesWithText(getString(Res.string.recipe_list_draft_discard))[0].performClick()
        onNodeWithText(getString(Res.string.recipe_list_draft_discard_title)).assertIsDisplayed()
        assertEquals(null, discarded)
        onAllNodesWithText(getString(Res.string.recipe_list_draft_discard)).onLast().performClick()

        assertEquals(UnsavedDraft(null, "Bread"), discarded)
        onNodeWithText(getString(Res.string.recipe_list_draft_discard_title)).assertDoesNotExist()
    }

    @Test
    fun content_discardDraftCancelled_keepsIt() = runComposeUiTest {
        var discarded: UnsavedDraft? = null
        setContent {
            RecipeListScreen(
                RecipeListUiState.Success(listOf(soup), unsavedDrafts = drafts),
                onRetry = {},
                onRecipeClick = {},
                onDiscardDraft = { discarded = it },
            )
        }

        onAllNodesWithText(getString(Res.string.recipe_list_draft_discard))[0].performClick()
        onNodeWithText(getString(Res.string.recipe_list_draft_discard_cancel)).performClick()

        assertEquals(null, discarded)
        onNodeWithText(getString(Res.string.recipe_list_draft_discard_title)).assertDoesNotExist()
    }

    @Test
    fun content_unsavedDraftsAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val long = listOf(UnsavedDraft("a", "Grandma's Slow-Roasted Tomato and Garlic Soup"))

        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeListScreen(RecipeListUiState.Success(listOf(soup), unsavedDrafts = long), onRetry = {}, onRecipeClick = {})
            }
        }

        assertNoTextCutOff()
    }

    @Test
    fun content_rejectedForAReasonTheAppDoesNotKnow_showsTheServersTextAndOffersRetry() = runComposeUiTest {
        val error = DataError.Rejected("Closed for maintenance until noon.")

        setContent { RecipeListScreen(RecipeListUiState.Error(error), onRetry = {}, onRecipeClick = {}) }

        onNodeWithText("Closed for maintenance until noon.").assertIsDisplayed()
        onNodeWithText(getString(Res.string.retry)).assertIsDisplayed()
    }

    // Longer text, as in a translation (RC-70).

    @Test
    fun content_recipesTagsAndDraftsInLongerText_textFits() = runComposeUiTest {
        val state = RecipeListUiState.Success(
            listOf(pancakes),
            tags = listOf("breakfast", "soup"),
            canCreateRecipe = true,
            unsavedDrafts = listOf(UnsavedDraft(null, ""), UnsavedDraft("b", "Soup")),
        )

        val screen = setContentInLongerText { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_noRecipesInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeListScreen(RecipeListUiState.Success(emptyList()), onRetry = {}, onRecipeClick = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_noRecipesSignedInInLongerText_textFits() = runComposeUiTest {
        val state = RecipeListUiState.Success(emptyList(), canCreateRecipe = true)

        val screen = setContentInLongerText { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_filterMatchesNothingInLongerText_textFits() = runComposeUiTest {
        val state = RecipeListUiState.Success(emptyList(), tags = listOf("soup"), selectedTag = "soup")

        val screen = setContentInLongerText { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_loadingInLongerText_textFits() = runComposeUiTest {
        mainClock.autoAdvance = false // The spinner never stops turning.

        val screen = setContentInLongerText { RecipeListScreen(RecipeListUiState.Loading(), onRetry = {}, onRecipeClick = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_loadErrorsInLongerText_textFits() = runComposeUiTest {
        var error: DataError by mutableStateOf(DataError.Network)

        val screen = setContentInLongerText { RecipeListScreen(RecipeListUiState.Error(error), onRetry = {}, onRecipeClick = {}) }

        listOf(DataError.Network, DataError.Server, DataError.TooManyRequests).forEach {
            error = it
            screen.assertTextFits()
        }
    }

    @Test
    fun content_discardDraftInLongerText_textFits() = runComposeUiTest {
        val state = RecipeListUiState.Success(listOf(soup), unsavedDrafts = listOf(UnsavedDraft(null, "Bread")))
        val screen = setContentInLongerText { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }

        onNodeWithText(getString(Res.string.recipe_list_draft_discard)).performClick()

        screen.assertTextFits()
    }

    // Refreshing (RC-132).

    /** The screen-reader actions called [label]: one for each item that offers it. */
    private fun ComposeUiTest.accessibilityActions(label: String): List<() -> Boolean> =
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).fetchSemanticsNodes()
            .flatMap { it.config[SemanticsActions.CustomActions] }
            .filter { it.label == label }
            .map { it.action }

    @Test
    fun recipeList_pulledDown_callsOnRefreshOnce() = runComposeUiTest {
        var refreshes = 0
        setContent {
            RecipeListScreen(RecipeListUiState.Success(listOf(pancakes)), onRetry = {}, onRecipeClick = {}, onRefresh = { refreshes++ })
        }

        onNode(hasScrollToIndexAction() and !isSelectable()).performTouchInput { swipeDown() }
        waitForIdle()

        assertEquals(1, refreshes)
    }

    @Test
    fun emptyList_pulledDown_callsOnRefreshOnce() = runComposeUiTest {
        var refreshes = 0
        var state by mutableStateOf(RecipeListUiState.Success(emptyList()))
        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}, onRefresh = { refreshes++ }) }

        listOf(
            state to getString(Res.string.recipe_list_empty_signed_out),
            state.copy(tags = listOf("soup"), selectedTag = "soup") to getString(Res.string.recipe_list_filter_empty, "soup"),
            state.copy(dietaryLabels = listOf("vegan"), selectedLabel = "vegan") to
                getString(Res.string.recipe_list_label_filter_empty, getString(Res.string.dietary_label_vegan)),
        ).forEachIndexed { index, (empty, message) ->
            state = empty
            onNodeWithText(message).performTouchInput { swipeDown(startY = centerY, endY = centerY + 1000f) }
            waitForIdle()
            assertEquals(index + 1, refreshes, message)
        }
    }

    @Test
    fun content_refreshing_keepsTheRecipesAndTellsScreenReaders() = runComposeUiTest {
        mainClock.autoAdvance = false // The spinner never stops turning.

        setContent { RecipeListScreen(RecipeListUiState.Success(listOf(pancakes), isRefreshing = true), onRetry = {}, onRecipeClick = {}) }
        mainClock.advanceTimeBy(1_000)

        onNodeWithText("Pancakes").assertIsDisplayed()
        onNodeWithContentDescription(getString(Res.string.recipe_list_refreshing))
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
    }

    @Test
    fun content_notRefreshing_saysNothingAboutRefreshing() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Success(listOf(pancakes)), onRetry = {}, onRecipeClick = {}) }

        onNodeWithContentDescription(getString(Res.string.recipe_list_refreshing)).assertDoesNotExist()
    }

    @Test
    fun refreshAction_usedByAScreenReader_callsOnRefresh() = runComposeUiTest {
        var refreshes = 0
        setContent {
            RecipeListScreen(RecipeListUiState.Success(listOf(pancakes, soup)), onRetry = {}, onRecipeClick = {}, onRefresh = { refreshes++ })
        }

        val actions = accessibilityActions(getString(Res.string.recipe_list_refresh))
        runOnIdle { actions.forEach { it() } }

        // On the title and on both recipes.
        assertEquals(3, refreshes)
    }

    @Test
    fun refreshAction_emptyList_isOnTheTitle() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Success(emptyList()), onRetry = {}, onRecipeClick = {}) }

        val actions = accessibilityActions(getString(Res.string.recipe_list_refresh))

        assertEquals(1, actions.size)
    }

    @Test
    fun refreshAction_listNotLoaded_isNotOffered() = runComposeUiTest {
        setContent { RecipeListScreen(RecipeListUiState.Error(DataError.Network), onRetry = {}, onRecipeClick = {}) }

        val actions = accessibilityActions(getString(Res.string.recipe_list_refresh))

        assertEquals(0, actions.size)
    }

    @Test
    fun content_refreshFailed_saysWhyAndKeepsTheRecipes() = runComposeUiTest {
        mainClock.autoAdvance = false // The message goes away by itself.
        var error: DataError by mutableStateOf(DataError.Network)
        setContent { RecipeListScreen(RecipeListUiState.Success(listOf(pancakes), refreshError = error), onRetry = {}, onRecipeClick = {}) }

        listOf(
            DataError.Network to getString(Res.string.recipe_list_refresh_error_network),
            DataError.Server to getString(Res.string.recipe_list_refresh_error_server),
            DataError.TooManyRequests to getString(Res.string.error_too_many_requests),
            DataError.Rejected("Closed until noon.") to "Closed until noon.",
        ).forEach { (failure, message) ->
            error = failure
            waitForIdle() // Applies the change; the clock alone doesn't.
            mainClock.advanceTimeBy(1_000)
            onNodeWithText(message).assertIsDisplayed()
            onNodeWithText("Pancakes").assertIsDisplayed()
        }
    }

    @Test
    fun refreshError_shownLongEnough_isReportedAsShown() = runComposeUiTest {
        var shown = 0
        setContent {
            RecipeListScreen(
                RecipeListUiState.Success(listOf(pancakes), refreshError = DataError.Network),
                onRetry = {},
                onRecipeClick = {},
                onRefreshErrorShown = { shown++ },
            )
        }

        mainClock.advanceTimeBy(15_000)
        waitForIdle()

        assertEquals(1, shown)
    }

    @Test
    fun recipeList_reloadedWhileScrolledDown_keepsItsPosition() = runComposeUiTest {
        val many = (1..60).map { Recipe("r$it", "Recipe $it", "") }
        var state by mutableStateOf(RecipeListUiState.Success(many))
        setContent { RecipeListScreen(state, onRetry = {}, onRecipeClick = {}) }
        onNode(hasScrollToIndexAction() and !isSelectable()).performScrollToIndex(30)
        val before = onNodeWithText("Recipe 31").getBoundsInRoot()

        state = RecipeListUiState.Success(many + Recipe("new", "New one", ""))
        waitForIdle()

        assertEquals(before, onNodeWithText("Recipe 31").getBoundsInRoot())
    }

    @Test
    fun content_refreshFailedAt200Percent_cutsNoTextOff() = runComposeUiTest {
        mainClock.autoAdvance = false // The message goes away by itself.
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeListScreen(RecipeListUiState.Success(listOf(pancakes), refreshError = DataError.Server), onRetry = {}, onRecipeClick = {})
            }
        }

        mainClock.advanceTimeBy(1_000)

        onNodeWithText(getString(Res.string.recipe_list_refresh_error_server)).assertIsDisplayed()
        assertNoTextCutOff()
    }

    @Test
    fun content_refreshFailedInLongerText_textFits() = runComposeUiTest {
        mainClock.autoAdvance = false // The message goes away by itself.
        var error: DataError by mutableStateOf(DataError.Network)

        val screen = setContentInLongerText {
            RecipeListScreen(RecipeListUiState.Success(emptyList(), refreshError = error), onRetry = {}, onRecipeClick = {})
        }

        listOf(
            DataError.Network to Res.string.recipe_list_refresh_error_network,
            DataError.Server to Res.string.recipe_list_refresh_error_server,
            DataError.TooManyRequests to Res.string.error_too_many_requests,
        ).forEach { (failure, message) ->
            error = failure
            waitForIdle() // Applies the change; the clock alone doesn't.
            mainClock.advanceTimeBy(1_000)
            onNodeWithText(getString(message)).assertIsDisplayed()
            screen.assertTextFits()
        }
    }
}
