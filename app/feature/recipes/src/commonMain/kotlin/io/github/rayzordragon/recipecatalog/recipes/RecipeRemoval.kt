package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.platform.LocalDateFormat
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.error_too_many_requests
import recipecatalog.app.feature.recipes.generated.resources.ic_more_vert
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_cancel
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_confirm
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_text
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_text_used_by_others
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_text_used_by_own
import recipecatalog.app.feature.recipes.generated.resources.recipe_delete_title
import recipecatalog.app.feature.recipes.generated.resources.recipe_deleting
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_more
import recipecatalog.app.feature.recipes.generated.resources.recipe_keep
import recipecatalog.app.feature.recipes.generated.resources.recipe_keep_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_keep_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_keeping
import recipecatalog.app.feature.recipes.generated.resources.recipe_removal_note
import recipecatalog.app.feature.recipes.generated.resources.retry

/** Where deleting one's own recipe is, or keeping it after all (RC-54). */
sealed interface RemovalState {
    /** Nobody has asked for either. */
    data object Idle : RemovalState

    /** The question whether to delete it is open: unanswered, [inProgress] after a yes, or failed because of [error]. */
    data class Asking(val inProgress: Boolean = false, val error: DataError? = null) : RemovalState

    /** Canceling the deletion. */
    data object Keeping : RemovalState

    data class KeepFailed(val error: DataError) : RemovalState

    /** The recipe is gone; the app closes it. */
    data object Deleted : RemovalState
}

/** What the cook can do about deleting their recipe (RC-54). */
class RemovalCallbacks(
    /** Opens the question. */
    val onAsk: () -> Unit = {},
    val onCancel: () -> Unit = {},
    /** Deletes it, the first time or again after a failure. */
    val onDelete: () -> Unit = {},
    /** Cancels the deletion while the recipe waits for it. */
    val onKeep: () -> Unit = {},
)

/** Whether the reader can delete the recipe: their own, in its latest version, and not being deleted already. */
internal fun Recipe.canBeDeleted() = canEdit && newerVersion == null && removalDate == null

/** The menu in the top bar of one's own recipe, with Delete in it. */
@Composable
internal fun RecipeMenu(onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(Res.drawable.ic_more_vert), contentDescription = stringResource(Res.string.recipe_detail_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.recipe_delete)) },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

/**
 * Asks before deleting [recipe], shown under [title], and says what will
 * happen: gone for good, or after 30 days when other people's recipes use it.
 * It stays open until the recipe is deleted, so a failure shows here, with Retry.
 */
@Composable
internal fun DeleteDialog(recipe: Recipe, title: String, state: RemovalState.Asking, callbacks: RemovalCallbacks) {
    val text = when {
        recipe.usedByOthers -> Res.string.recipe_delete_text_used_by_others
        recipe.usedIn.isNotEmpty() -> Res.string.recipe_delete_text_used_by_own
        else -> Res.string.recipe_delete_text
    }
    val error = state.error
    AlertDialog(
        // Too late to cancel once it's on its way.
        onDismissRequest = { if (!state.inProgress) callbacks.onCancel() },
        title = { Text(stringResource(Res.string.recipe_delete_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)) {
                Text(stringResource(text, title))
                if (state.inProgress) ProgressMessage(stringResource(Res.string.recipe_deleting))
                if (error != null) {
                    Text(
                        errorText(error, Res.string.recipe_delete_error_network, Res.string.recipe_delete_error_server),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = callbacks.onDelete, enabled = !state.inProgress) {
                Text(stringResource(if (error == null) Res.string.recipe_delete_confirm else Res.string.retry))
            }
        },
        dismissButton = {
            TextButton(onClick = callbacks.onCancel, enabled = !state.inProgress) { Text(stringResource(Res.string.recipe_delete_cancel)) }
        },
    )
}

/** On one's own recipe that's waiting to be deleted after [removalDate]: until when it's there, and the button to keep it. */
@Composable
internal fun RemovalNote(removalDate: String, state: RemovalState, onKeep: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        NoteCard(
            text = stringResource(Res.string.recipe_removal_note, LocalDateFormat.current.format(removalDate)),
            actions = {
                if (state != RemovalState.Keeping && state !is RemovalState.KeepFailed) {
                    TextButton(onClick = onKeep) { Text(stringResource(Res.string.recipe_keep)) }
                }
            },
        )
        when (state) {
            RemovalState.Keeping -> ProgressMessage(stringResource(Res.string.recipe_keeping))
            is RemovalState.KeepFailed -> MessageWithButton(
                errorText(state.error, Res.string.recipe_keep_error_network, Res.string.recipe_keep_error_server),
                stringResource(Res.string.retry),
                onKeep,
                Modifier,
            )
            else -> {}
        }
    }
}

@Composable
private fun errorText(error: DataError, network: StringResource, server: StringResource): String = when (error) {
    is DataError.Rejected -> error.message
    DataError.Network -> stringResource(network)
    DataError.TooManyRequests -> stringResource(Res.string.error_too_many_requests)
    else -> stringResource(server)
}
