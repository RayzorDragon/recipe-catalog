package io.github.rayzordragon.recipecatalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.rayzordragon.recipecatalog.data.KtorRecipeRepository
import io.github.rayzordragon.recipecatalog.data.createHttpClient
import io.github.rayzordragon.recipecatalog.designsystem.RecipeCatalogTheme
import io.github.rayzordragon.recipecatalog.recipes.RecipeDetailScreen
import io.github.rayzordragon.recipecatalog.recipes.RecipeListScreen
import io.github.rayzordragon.recipecatalog.recipes.RecipeListUiState
import io.github.rayzordragon.recipecatalog.recipes.RecipeListViewModel

/**
 * Root of the shared UI, used by both the Android and iOS apps.
 *
 * @param apiBaseUrl address of the recipe server, chosen by each app per build type.
 */
@Composable
fun App(apiBaseUrl: String) {
    RecipeCatalogTheme {
        val viewModel = viewModel {
            val client = createHttpClient()
            RecipeListViewModel(KtorRecipeRepository(client, apiBaseUrl)).also { it.addCloseable(client) }
        }
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        // The open recipe's id; saved so it survives rotation and process death.
        var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
        val selected = (uiState as? RecipeListUiState.Success)?.recipes?.find { it.id == selectedId }

        if (selected != null) {
            // System back (Android button or gesture, iOS edge swipe) returns to the list.
            NavigationBackHandler(
                state = rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = { selectedId = null },
            )
            RecipeDetailScreen(recipe = selected, onBack = { selectedId = null })
        } else {
            RecipeListScreen(
                uiState = uiState,
                onRetry = viewModel::load,
                onTagClick = viewModel::selectTag,
                onClearFilter = viewModel::clearFilter,
                onRecipeClick = { selectedId = it.id },
            )
        }
    }
}
