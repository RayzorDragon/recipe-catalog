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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.open_recipe_action
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_number
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_older
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_open_newest
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_open_newest_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_used
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_used_newer
import recipecatalog.app.feature.recipes.generated.resources.recipe_versions_older

/** "Uses version 2.", and that there's a newer one when [newerExists] (RC-120). */
@Composable
internal fun versionNote(version: Int, newerExists: Boolean): String =
    stringResource(if (newerExists) Res.string.recipe_version_used_newer else Res.string.recipe_version_used, version.toString())

/**
 * Under an ingredient whose link stays on a version (RC-120): which one, and
 * when there's a newer one, a button that calls [onOpenNewest]. Shows nothing
 * for other ingredients.
 */
@Composable
internal fun IngredientVersion(ingredient: Ingredient, onOpenNewest: () -> Unit) {
    val version = ingredient.recipeVersion ?: return
    val newerExists = ingredient.newerRecipeVersion != null
    Text(
        versionNote(version, newerExists),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (newerExists) {
        val spoken = stringResource(Res.string.recipe_version_open_newest_spoken, ingredient.name)
        TextButton(onClick = onOpenNewest) {
            Text(stringResource(Res.string.recipe_version_open_newest), Modifier.semantics { contentDescription = spoken })
        }
    }
}

/** At the top of an older version of a recipe (RC-120): says so, with a button to the newest one. */
@Composable
internal fun OlderVersionNote(version: Int, onOpenNewest: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(stringResource(Res.string.recipe_version_older, version.toString()), style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = onOpenNewest) { Text(stringResource(Res.string.recipe_version_open_newest)) }
    }
}

/** A button that lists the recipe's older [versions] in a sheet, for its owner to look at (RC-120). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OlderVersionsButton(versions: List<Int>, onOpenVersion: (version: Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }) { Text(stringResource(Res.string.recipe_versions_older)) }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }) {
            OlderVersionsContent(versions, onOpenVersion = { open = false; onOpenVersion(it) })
        }
    }
}

/** The list in [OlderVersionsButton]'s sheet: "Version 2", "Version 1". */
@Composable
internal fun OlderVersionsContent(versions: List<Int>, onOpenVersion: (version: Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = MaterialTheme.spacing.medium)) {
        Text(
            stringResource(Res.string.recipe_versions_older),
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        LazyColumn {
            items(versions, key = { it }) { version ->
                Text(
                    stringResource(Res.string.recipe_version_number, version.toString()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = stringResource(Res.string.open_recipe_action), role = Role.Button) { onOpenVersion(version) }
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
