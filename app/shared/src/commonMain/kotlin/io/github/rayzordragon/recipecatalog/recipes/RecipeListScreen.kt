package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.recipe_list_empty
import recipecatalog.app.shared.generated.resources.recipe_list_error
import recipecatalog.app.shared.generated.resources.recipe_list_title
import recipecatalog.app.shared.generated.resources.retry

/** The recipe list, or a loading indicator, empty message or error with retry. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeListScreen(
    uiState: RecipeListUiState,
    onRetry: () -> Unit,
    onRecipeClick: (Recipe) -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(Res.string.recipe_list_title)) }) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (uiState) {
                RecipeListUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                RecipeListUiState.Error -> LoadError(onRetry, Modifier.align(Alignment.Center))
                is RecipeListUiState.Success ->
                    if (uiState.recipes.isEmpty()) {
                        Text(
                            stringResource(Res.string.recipe_list_empty),
                            Modifier.align(Alignment.Center).padding(MaterialTheme.spacing.large),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    } else {
                        RecipeList(uiState.recipes, onRecipeClick)
                    }
            }
        }
    }
}

@Composable
private fun RecipeList(recipes: List<Recipe>, onRecipeClick: (Recipe) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(recipes, key = { it.id }) { recipe ->
            ListItem(modifier = Modifier.clickable { onRecipeClick(recipe) }) {
                Text(recipe.title)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun LoadError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(MaterialTheme.spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
    ) {
        Text(
            stringResource(Res.string.recipe_list_error),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRetry) {
            Text(stringResource(Res.string.retry))
        }
    }
}
