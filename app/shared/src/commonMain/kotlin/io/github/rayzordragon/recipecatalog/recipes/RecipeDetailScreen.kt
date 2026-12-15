package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import recipecatalog.app.shared.generated.resources.recipe_steps_heading
import recipecatalog.app.shared.generated.resources.step_number

/**
 * One recipe: its title in the top bar, then its ingredient list and numbered
 * steps (when it has them) and its text.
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
            if (recipe.steps.isNotEmpty()) {
                Text(
                    stringResource(Res.string.recipe_steps_heading),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                recipe.steps.forEachIndexed { index, step ->
                    StepRow(number = index + 1, text = step, Modifier.padding(vertical = 6.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
            Text(recipe.body, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/**
 * "1." and the step's text, wrapped beside the number so the number column
 * stays clear at any text size. Screen readers read the row as one item.
 */
@Composable
private fun StepRow(number: Int, text: String, modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) {}) {
        Text(stringResource(Res.string.step_number, number), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.width(8.dp))
        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}
