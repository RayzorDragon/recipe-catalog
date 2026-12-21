package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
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
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.account_open
import recipecatalog.app.shared.generated.resources.ic_account
import recipecatalog.app.shared.generated.resources.ic_add
import recipecatalog.app.shared.generated.resources.ic_settings
import recipecatalog.app.shared.generated.resources.clear_filter
import recipecatalog.app.shared.generated.resources.ic_check
import recipecatalog.app.shared.generated.resources.recipe_list_filter_empty
import recipecatalog.app.shared.generated.resources.new_recipe_open
import recipecatalog.app.shared.generated.resources.recipe_list_empty
import recipecatalog.app.shared.generated.resources.recipe_list_error
import recipecatalog.app.shared.generated.resources.error_too_many_requests
import recipecatalog.app.shared.generated.resources.recipe_list_title
import recipecatalog.app.shared.generated.resources.settings_open

/**
 * The recipe list, or a loading indicator, empty message or error with retry.
 * When recipes have tags, a row of chips above the list filters by one tag;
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
        Column(Modifier.fillMaxSize().padding(padding)) {
            UnsavedDrafts(uiState.unsavedDrafts, onOpenDraft, onDiscardDraft)
            Box(Modifier.fillMaxSize()) {
                when (uiState) {
                    is RecipeListUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    is RecipeListUiState.Error -> LoadError(uiState.error, onRetry, Modifier.align(Alignment.Center))
                    is RecipeListUiState.Success -> Column(Modifier.fillMaxSize()) {
                        if (uiState.tags.isNotEmpty()) {
                            TagFilter(uiState.tags, uiState.selectedTag, onTagClick)
                        }
                        Box(Modifier.fillMaxSize()) {
                            when {
                                uiState.isFiltering -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                                uiState.recipes.isNotEmpty() -> RecipeList(uiState.recipes, onRecipeClick)
                                uiState.selectedTag != null ->
                                    NoMatches(uiState.selectedTag, onClearFilter, Modifier.align(Alignment.Center))
                                else -> Text(
                                    stringResource(Res.string.recipe_list_empty),
                                    Modifier.align(Alignment.Center).padding(MaterialTheme.spacing.large),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One chip per tag, scrolling sideways. The selected one has a check mark as
 * well as its colour, so it doesn't rely on colour alone. Tapping it again
 * turns the filter off.
 */
@Composable
private fun TagFilter(tags: List<String>, selectedTag: String?, onTagClick: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = MaterialTheme.spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
    ) {
        items(tags, key = { it }) { tag ->
            val selected = tag == selectedTag
            FilterChip(
                selected = selected,
                onClick = { onTagClick(tag) },
                label = { Text(tag) },
                leadingIcon = if (selected) {
                    {
                        // Decorative: screen readers already hear that the chip is selected.
                        Icon(
                            painterResource(Res.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun NoMatches(tag: String, onClearFilter: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(MaterialTheme.spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
    ) {
        Text(
            stringResource(Res.string.recipe_list_filter_empty, tag),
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
            ListItem(modifier = Modifier.clickable { onRecipeClick(recipe) }) {
                Text(recipe.title)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun LoadError(error: DataError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val message = when (error) {
        DataError.TooManyRequests -> Res.string.error_too_many_requests
        else -> Res.string.recipe_list_error
    }
    LoadError(message, onRetry, modifier)
}
