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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.designsystem.LoadingState
import io.github.rayzordragon.recipecatalog.designsystem.MessageState
import io.github.rayzordragon.recipecatalog.designsystem.StateAction
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.platform.LocalDateFormat
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.account_open
import recipecatalog.app.feature.recipes.generated.resources.clear_filter
import recipecatalog.app.feature.recipes.generated.resources.error_too_many_requests
import recipecatalog.app.feature.recipes.generated.resources.ic_account
import recipecatalog.app.feature.recipes.generated.resources.ic_add
import recipecatalog.app.feature.recipes.generated.resources.ic_check
import recipecatalog.app.feature.recipes.generated.resources.ic_dietary_label
import recipecatalog.app.feature.recipes.generated.resources.ic_settings
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_open
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_add_first
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_deleted_after
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_empty
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_empty_signed_out
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_filter_empty
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_label_filter_empty
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_loading
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_refresh
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_refresh_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_refresh_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_refreshing
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_sign_in
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_title
import recipecatalog.app.feature.recipes.generated.resources.settings_open

/**
 * The recipe list, or the shared loading, empty or error state (RC-62): the
 * empty list offers to add the first recipe, or to sign in first; a failed
 * load says whether the server was reached and offers Retry.
 * When recipes have dietary labels (RC-31) or tags, a row of chips above the
 * list filters by one of them, also while it loads or after it failed to;
 * a filter that matches nothing says so and offers to clear it. The top bar's
 * account button opens the Account screen. Forms left unsaved when the app
 * closed are listed above it all, to open or discard (RC-53), after notes about
 * recipes that are going away and that one's own are made from (RC-40), which
 * open those through [onOpenOwnRecipe].
 *
 * Pulling the list down refreshes it, also when it's empty (RC-132). The
 * cook's own recipes that are being deleted say until when they're there (RC-54). Screen
 * readers, which can't pull, have a "Refresh recipes" action on the title and
 * on every recipe. A failed refresh is told in a snackbar.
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
    onRefresh: () -> Unit = {},
    onRefreshErrorShown: () -> Unit = {},
    onOpenOwnRecipe: (recipeId: String) -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    RefreshErrorEffect((uiState as? RecipeListUiState.Success)?.refreshError, snackbar, onRefreshErrorShown)
    val canRefresh = uiState is RecipeListUiState.Success && !uiState.isFiltering
    val refreshAction = if (canRefresh) Modifier.refreshAction(stringResource(Res.string.recipe_list_refresh), onRefresh) else Modifier
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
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
                title = { Text(stringResource(Res.string.recipe_list_title), refreshAction) },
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
                // Several notes, or long text, scroll in the top half, so the recipes always have room below.
                Column(Modifier.heightIn(max = halfHeight).verticalScroll(rememberScrollState())) {
                    RemovalNotices(uiState.removalNotices, onOpenOwnRecipe)
                    UnsavedDrafts(uiState.unsavedDrafts, onOpenDraft, onDiscardDraft)
                }
                // Above every state, so a filter that fails to load can be turned off or changed (RC-134).
                if (!uiState.filters.isEmpty) {
                    FilterChips(uiState.filters, onLabelClick, onTagClick)
                }
                Box(Modifier.fillMaxSize()) {
                    when (uiState) {
                        is RecipeListUiState.Loading -> LoadingState(stringResource(Res.string.recipe_list_loading))
                        is RecipeListUiState.Error -> LoadError(uiState.error, LoadSubject.Recipes, onRetry)
                        is RecipeListUiState.Success -> if (uiState.isFiltering) {
                            LoadingState(stringResource(Res.string.recipe_list_loading))
                        } else {
                            // Everything in here scrolls, even when it fits, or it couldn't be pulled.
                            PullToRefresh(uiState.isRefreshing, onRefresh) {
                                when {
                                    uiState.recipes.isNotEmpty() -> RecipeList(uiState.recipes, onRecipeClick, refreshAction)
                                    uiState.selectedLabel != null -> NoMatches(
                                        stringResource(Res.string.recipe_list_label_filter_empty, dietaryLabelText(uiState.selectedLabel)),
                                        onClearFilter,
                                    )
                                    uiState.selectedTag != null -> NoMatches(
                                        stringResource(Res.string.recipe_list_filter_empty, uiState.selectedTag),
                                        onClearFilter,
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

/** Says why a refresh failed, then reports it as shown. Another refresh takes the message away. */
@Composable
private fun RefreshErrorEffect(error: DataError?, snackbar: SnackbarHostState, onShown: () -> Unit) {
    val message = when (error) {
        null -> null
        is DataError.Rejected -> error.message
        DataError.TooManyRequests -> stringResource(Res.string.error_too_many_requests)
        DataError.Network -> stringResource(Res.string.recipe_list_refresh_error_network)
        else -> stringResource(Res.string.recipe_list_refresh_error_server)
    }
    val currentOnShown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message, duration = SnackbarDuration.Long)
            currentOnShown()
        }
    }
}

/** What screen readers offer instead of the pull gesture. */
private fun Modifier.refreshAction(label: String, onRefresh: () -> Unit) = semantics {
    customActions = listOf(CustomAccessibilityAction(label) { onRefresh(); true })
}

/** [content] that can be pulled down to refresh. Screen readers hear when a refresh runs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullToRefresh(isRefreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberPullToRefreshState()
    val refreshing = stringResource(Res.string.recipe_list_refreshing)
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
        state = state,
        indicator = {
            val spoken = if (isRefreshing) {
                Modifier.semantics(mergeDescendants = true) {
                    contentDescription = refreshing
                    liveRegion = LiveRegionMode.Polite
                }
            } else {
                Modifier
            }
            PullToRefreshDefaults.Indicator(state, isRefreshing, Modifier.align(Alignment.TopCenter).then(spoken))
        },
    ) {
        content()
    }
}

/**
 * One chip per dietary label, then one per tag, scrolling sideways. A leaf
 * tells the labels apart from tags. The selected chip has a check mark as well
 * as its colour, so it doesn't rely on colour alone. Tapping it again turns
 * the filter off.
 */
@Composable
private fun FilterChips(filters: RecipeFilters, onLabelClick: (code: String) -> Unit, onTagClick: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = MaterialTheme.spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
    ) {
        // Keys say which kind they are: a cook can add a tag that reads like a label's code.
        items(filters.dietaryLabels, key = { "label $it" }) { code -> // not translated: list key
            RecipeFilterChip(dietaryLabelText(code), code == filters.selectedLabel, Res.drawable.ic_dietary_label) { onLabelClick(code) }
        }
        items(filters.tags, key = { "tag $it" }) { tag -> // not translated: list key
            RecipeFilterChip(tag, tag == filters.selectedTag, icon = null) { onTagClick(tag) }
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
private fun NoMatches(message: String, onClearFilter: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MaterialTheme.spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium, Alignment.CenterVertically),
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
private fun RecipeList(recipes: List<Recipe>, onRecipeClick: (Recipe) -> Unit, rowModifier: Modifier) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = MaterialTheme.spacing.floatingButtonClearance)) {
        items(recipes, key = { it.id }) { recipe ->
            ListItem(
                modifier = rowModifier.clickable { onRecipeClick(recipe) },
                leadingContent = { RecipeThumbnail(recipe) },
                // Only the cook's own: the server leaves other people's out (RC-54).
                supportingContent = recipe.removalDate?.let { date ->
                    {
                        Text(
                            stringResource(Res.string.recipe_list_deleted_after, LocalDateFormat.current.format(date)),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
            ) {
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
