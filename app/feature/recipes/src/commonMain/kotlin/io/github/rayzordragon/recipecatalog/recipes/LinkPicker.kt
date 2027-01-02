package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.designsystem.LoadingState
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.link_picker_empty
import recipecatalog.app.feature.recipes.generated.resources.link_picker_loop
import recipecatalog.app.feature.recipes.generated.resources.link_picker_no_results
import recipecatalog.app.feature.recipes.generated.resources.link_picker_search
import recipecatalog.app.feature.recipes.generated.resources.link_picker_title
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_loading

/**
 * A recipe an ingredient could be made from (RC-121).
 *
 * @param makesLoop true when that recipe is itself made from the one in the
 *   form, directly or through others: it can't be picked.
 */
data class LinkChoice(val id: String, val title: String, val makesLoop: Boolean = false)

/**
 * The [recipes] an ingredient of the recipe [editedId] could link to, in
 * order: all but that recipe itself and the cook's own that are being deleted (RC-54). A new recipe has no id yet, and nothing
 * can link to it, so every recipe can be picked.
 */
internal fun linkChoices(recipes: List<Recipe>, editedId: String?): List<LinkChoice> {
    val loops = if (editedId == null) emptySet() else recipesMadeFrom(editedId, recipes)
    return recipes.filter { it.id != editedId && it.removalDate == null }.map { LinkChoice(it.id, it.title, makesLoop = it.id in loops) }
}

/** The ids of the [recipes] whose ingredient links lead to the recipe [id], directly or through others. */
private fun recipesMadeFrom(id: String, recipes: List<Recipe>): Set<String> {
    val found = mutableSetOf<String>()
    val toVisit = ArrayDeque(listOf(id))
    while (toVisit.isNotEmpty()) {
        val target = toVisit.removeFirst()
        recipes.filter { recipe -> recipe.ingredients.any { it.recipeId == target } }
            .forEach { if (found.add(it.id)) toVisit.add(it.id) }
    }
    return found
}

/** What the recipe picker reports. */
class LinkPickerCallbacks(
    val onPick: (recipeId: String) -> Unit = {},
    val onDismiss: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** [LinkPickerContent] for the form's recipes, in a sheet over the form. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LinkPickerSheet(uiState: RecipeFormUiState, callbacks: LinkPickerCallbacks) {
    val choices = remember(uiState.recipes, uiState.recipeId) { uiState.recipes?.let { linkChoices(it, uiState.recipeId) } }
    // Full height from the start: the search box brings up the keyboard.
    ModalBottomSheet(
        onDismissRequest = callbacks.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LinkPickerContent(choices, uiState.recipesError, callbacks)
    }
}

/**
 * Picks the recipe an ingredient is made from (RC-121): a search box, then
 * the [choices] by title. One that would make a loop is listed but can't be
 * picked, and says why. Null [choices] are still loading, or failed to with
 * [error], which offers a retry.
 */
@Composable
fun LinkPickerContent(choices: List<LinkChoice>?, error: DataError?, callbacks: LinkPickerCallbacks, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(modifier.fillMaxWidth().padding(bottom = MaterialTheme.spacing.medium)) {
        Text(
            stringResource(Res.string.link_picker_title),
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        when {
            choices == null && error != null -> LoadError(error, LoadSubject.Recipes, callbacks.onRetry)
            choices == null -> LoadingState(stringResource(Res.string.recipe_list_loading))
            choices.isEmpty() -> PickerNote(stringResource(Res.string.link_picker_empty))
            else -> {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(Res.string.link_picker_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(MaterialTheme.spacing.medium),
                )
                val matching = choices.filter { it.title.contains(query.trim(), ignoreCase = true) }
                if (matching.isEmpty()) PickerNote(stringResource(Res.string.link_picker_no_results, query.trim()))
                LazyColumn {
                    items(matching, key = { it.id }) { choice -> LinkOption(choice, onClick = { callbacks.onPick(choice.id) }) }
                }
            }
        }
    }
}

@Composable
private fun PickerNote(text: String) {
    Text(text, Modifier.padding(MaterialTheme.spacing.medium), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun LinkOption(choice: LinkChoice, onClick: () -> Unit) {
    // clickable merges the row, so a screen reader hears the title, then why it can't be picked.
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !choice.makesLoop, role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
    ) {
        val color = if (choice.makesLoop) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        Text(choice.title, Modifier.fillMaxWidth(), color = color, style = MaterialTheme.typography.bodyLarge)
        if (choice.makesLoop) {
            Text(stringResource(Res.string.link_picker_loop), color = color, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
