package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.platform.LocalDateFormat
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.open_recipe_action
import recipecatalog.app.feature.recipes.generated.resources.recipe_linked_save_copy
import recipecatalog.app.feature.recipes.generated.resources.recipe_linked_save_copy_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_linked_saving_copy
import recipecatalog.app.feature.recipes.generated.resources.recipe_linked_unavailable_after
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_removal_notice
import recipecatalog.app.feature.recipes.generated.resources.retry

/** Saving one's own copy of linked recipe [recipeId], which is going away (RC-40): under way, or failed because of [error]. */
data class LinkedCopyState(val recipeId: String, val error: DataError? = null) {
    val inProgress: Boolean get() = error == null
}

/**
 * Under an ingredient whose recipe is going away (RC-40): until when it's
 * there, and with [onSaveCopy], on one's own recipe, the button to save a copy
 * or how that is going. Shows nothing for other ingredients.
 */
@Composable
internal fun LinkedRemoval(ingredient: Ingredient, copy: LinkedCopyState?, onSaveCopy: (() -> Unit)?) {
    val removalDate = ingredient.linkedRemovalDate ?: return
    Text(
        stringResource(Res.string.recipe_linked_unavailable_after, LocalDateFormat.current.format(removalDate)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
    if (onSaveCopy == null) return
    val mine = copy?.takeIf { it.recipeId == ingredient.recipeId }
    val error = mine?.error
    when {
        mine == null -> {
            val spoken = stringResource(Res.string.recipe_linked_save_copy_spoken, ingredient.name)
            // One at a time: each changes the recipe.
            OutlinedButton(onClick = onSaveCopy, enabled = copy?.inProgress != true) {
                Text(stringResource(Res.string.recipe_linked_save_copy), Modifier.semantics { contentDescription = spoken })
            }
        }
        error == null -> ProgressMessage(stringResource(Res.string.recipe_linked_saving_copy))
        else -> MessageWithButton(copyErrorText(error), stringResource(Res.string.retry), onSaveCopy, Modifier)
    }
}

/**
 * The recipe list's notes about other cooks' recipes that are going away and
 * that the reader's own are made from (RC-40), with a button to open each of
 * those, where a copy can be saved.
 */
@Composable
internal fun RemovalNotices(notices: List<RemovalNotice>, onOpenRecipe: (recipeId: String) -> Unit) {
    if (notices.isEmpty()) return
    val openAction = stringResource(Res.string.open_recipe_action)
    Column(
        Modifier.padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
    ) {
        notices.forEach { notice ->
            NoteCard(
                text = stringResource(Res.string.recipe_list_removal_notice, notice.recipe.title, LocalDateFormat.current.format(notice.removalDate)),
                actions = {
                    notice.usedBy.forEach { mine ->
                        TextButton(onClick = { onOpenRecipe(mine.id) }, Modifier.semantics { onClick(openAction, action = null) }) { Text(mine.title) }
                    }
                },
            )
        }
    }
}
