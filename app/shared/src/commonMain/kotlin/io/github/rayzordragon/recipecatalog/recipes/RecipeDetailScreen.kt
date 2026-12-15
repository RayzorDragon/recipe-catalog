package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.rayzordragon.recipecatalog.Recipe
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.ic_arrow_back
import recipecatalog.app.shared.generated.resources.navigate_back
import recipecatalog.app.shared.generated.resources.recipe_ingredients_heading

/**
 * One recipe: its title in the top bar, then its ingredient list (when it has
 * one) and its text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(
    recipe: Recipe,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(recipe.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(Res.drawable.ic_arrow_back),
                            contentDescription = stringResource(Res.string.navigate_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (recipe.ingredients.isNotEmpty()) {
                Text(
                    stringResource(Res.string.recipe_ingredients_heading),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                recipe.ingredients.forEach { ingredient ->
                    IngredientRow(ingredient, Modifier.padding(vertical = 4.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
            Text(recipe.body, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
