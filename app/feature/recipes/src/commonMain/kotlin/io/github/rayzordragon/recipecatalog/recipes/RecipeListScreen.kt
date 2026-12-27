package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.designsystem.LoadingState
import io.github.rayzordragon.recipecatalog.designsystem.MessageState
import io.github.rayzordragon.recipecatalog.designsystem.StateAction
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.account_open
import recipecatalog.app.feature.recipes.generated.resources.clear_filter
import recipecatalog.app.feature.recipes.generated.resources.ic_account
import recipecatalog.app.feature.recipes.generated.resources.ic_add
import recipecatalog.app.feature.recipes.generated.resources.ic_check
import recipecatalog.app.feature.recipes.generated.resources.ic_dietary_label
import recipecatalog.app.feature.recipes.generated.resources.ic_settings
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_open
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_add_first
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_empty
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_empty_signed_out
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_filter_empty
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_label_filter_empty
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_loading
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_sign_in
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_title
import recipecatalog.app.feature.recipes.generated.resources.settings_open

/**
 * The recipe list, or the shared loading, empty or error state (RC-62): the
 * empty list offers to add the first recipe, or to sign in first; a failed
 * load says whether the server was reached and offers Retry.
 * When recipes have dietary labels (RC-31) or tags, a row of chips above the
 * list filters by one of them;
 * a filter that matches nothing says so and offers to clear it. The top bar's
 * account button opens the Account screen. Forms left unsaved when the app
 * closed are listed above it all, to open or discard (RC-53).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeListScreen(
    uiState: RecipeListUiState,
    onRetry: () -> Unit,
    onRecipeClick: (Recipe) -> Unit,
    onTagClick: (String) -> Unit = {},
    onLabelClick: (code: String) -> Unit = {},
    onClearFilter: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onNewRecipeClick: () -> Unit = {},
    onOpenDraft: (UnsavedDraft) -> Unit = {},
    onDiscardDraft: (UnsavedDraft) -> Unit = {},
) {
    Scaffold(
        floatingActionButton = {
            // Only signed-in users can add recipes (RC-45).
            if (uiState.canCreateRecipe) {
                // The content-slot form merges the text into the button, so screen readers
                // say "New recipe"; the icon and text slots form leaves the button unnamed on iOS.
                ExtendedFloatingActionButton(onClick = onNewRecipeClick) {
                    Icon(painterResource(Res.drawable.ic_add), contentDescription = null)
                    Text(stringResource(Res.string.new_recipe_open), Modifier.padding(start = MaterialTheme.spacing.small))
                }
            }
        },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.recipe_list_title)) },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            painterResource(Res.drawable.ic_settings),
                            contentDescription = stringResource(Res.string.settings_open),
                        )
                    }
                    IconButton(onClick = onAccountClick) {
                        Icon(
                            painterResource(Res.drawable.ic_account),
                            contentDescription = stringResource(Res.string.account_open),
                        )
                    }
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val halfHeight = maxHeight / 2
            Column(Modifier.fillMaxSize()) {
                // Several drafts, or long text, scroll in the top half, so the recipes always have room below.
                UnsavedDrafts(
                    uiState.unsavedDrafts,
                    onOpenDraft,
                    onDiscardDraft,
                    Modifier.heightIn(max = halfHeight).verticalScroll(rememberScrollState()),
                )
                Box(Modifier.fillMaxSize()) {
                    when (uiState) {
                        is RecipeListUiState.Loading -> LoadingState(stringResource(Res.string.recipe_list_loading))
                        is RecipeListUiState.Error -> LoadError(uiState.error, LoadSubject.Recipes, onRetry)
                        is RecipeListUiState.Success -> Column(Modifier.fillMaxSize()) {
                            if (uiState.dietaryLabels.isNotEmpty() || uiState.tags.isNotEmpty()) {
                                RecipeFilters(uiState, onLabelClick, onTagClick)
                            }
                            Box(Modifier.fillMaxSize()) {
                                when {
                                    uiState.isFiltering -> LoadingState(stringResource(Res.string.recipe_list_loading))
                                    uiState.recipes.isNotEmpty() -> RecipeList(uiState.recipes, onRecipeClick)
                                    uiState.selectedLabel != null -> NoMatches(
                                        stringResource(Res.string.recipe_list_label_filter_empty, dietaryLabelText(uiState.selectedLabel)),
                                        onClearFilter,
                                        Modifier.align(Alignment.Center),
                                    )
                                    uiState.selectedTag != null -> NoMatches(
                                        stringResource(Res.string.recipe_list_filter_empty, uiState.selectedTag),
                                        onClearFilter,
                                        Modifier.align(Alignment.Center),
                                    )
                                    else -> NoRecipes(uiState.canCreateRecipe, onNewRecipeClick, onAccountClick)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One chip per dietary label, then one per tag, scrolling sideways. A leaf
 * tells the labels apart from tags. The selected chip has a check mark as well
 * as its colour, so it doesn't rely on colour alone. Tapping it again turns
 * the filter off.
 */
@Composable
private fun RecipeFilters(uiState: RecipeListUiState.Success, onLabelClick: (code: String) -> Unit, onTagClick: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = MaterialTheme.spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
    ) {
        // Keys say which kind they are: a cook can add a tag that reads like a label's code.
        items(uiState.dietaryLabels, key = { "label $it" }) { code -> // not translated: list key
            RecipeFilterChip(dietaryLabelText(code), code == uiState.selectedLabel, Res.drawable.ic_dietary_label) { onLabelClick(code) }
        }
        items(uiState.tags, key = { "tag $it" }) { tag -> // not translated: list key
            RecipeFilterChip(tag, tag == uiState.selectedTag, icon = null) { onTagClick(tag) }
        }
    }
}

/** A filter chip with a check mark when [selected], otherwise with its [icon], if any. */
@Composable
private fun RecipeFilterChip(text: String, selected: Boolean, icon: DrawableResource?, onClick: () -> Unit) {
    val shownIcon = if (selected) Res.drawable.ic_check else icon
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        leadingIcon = shownIcon?.let {
            {
                // Decorative: screen readers already hear the text and whether the chip is selected.
                Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
            }
        },
    )
}

@Composable
private fun NoMatches(message: String, onClearFilter: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(MaterialTheme.spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
    ) {
        Text(
            message,
            Modifier.fillMaxWidth(), // As in LoadingState: iOS clips centred one-line text at its own width.
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onClearFilter) {
            Text(stringResource(Res.string.clear_filter))
        }
    }
}

@Composable
private fun RecipeList(recipes: List<Recipe>, onRecipeClick: (Recipe) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = MaterialTheme.spacing.floatingButtonClearance)) {
        items(recipes, key = { it.id }) { recipe ->
            ListItem(modifier = Modifier.clickable { onRecipeClick(recipe) }, leadingContent = { RecipeThumbnail(recipe) }) {
                Text(recipe.title)
            }
            HorizontalDivider()
        }
    }
}

/**
 * No recipes at all: says what to do next (RC-62). Signed in, the button opens
 * the form; signed out, it opens Account to sign in first.
 */
@Composable
private fun NoRecipes(signedIn: Boolean, onNewRecipeClick: () -> Unit, onAccountClick: () -> Unit) {
    if (signedIn) {
        MessageState(
            stringResource(Res.string.recipe_list_empty),
            action = StateAction(stringResource(Res.string.recipe_list_add_first), onNewRecipeClick),
        )
    } else {
        MessageState(
            stringResource(Res.string.recipe_list_empty_signed_out),
            action = StateAction(stringResource(Res.string.recipe_list_sign_in), onAccountClick),
        )
    }
}
