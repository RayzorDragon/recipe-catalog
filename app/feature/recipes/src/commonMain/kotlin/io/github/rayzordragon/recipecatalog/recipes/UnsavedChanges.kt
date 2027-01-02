package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_discard
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_keep_editing
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_save
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_text
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_text_incomplete
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_title
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_restored
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_restored_ok
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_start_over
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_discard
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_discard_cancel
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_discard_text
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_discard_title
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_edit
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_edit_untitled
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_new
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_new_untitled
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_draft_open

/** What the recipe form does with its unsaved changes (RC-53). */
class UnsavedChangesCallbacks(
    val onSaveAndLeave: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onKeepEditing: () -> Unit = {},
    val onStartOver: () -> Unit = {},
    val onDismissRestored: () -> Unit = {},
)

/**
 * Asked when leaving a form with changes (RC-53 AC1): save, discard or keep
 * editing. Save is offered only when the form could be saved now.
 */
@Composable
internal fun LeaveDialog(canSave: Boolean, callbacks: UnsavedChangesCallbacks) {
    AlertDialog(
        onDismissRequest = callbacks.onKeepEditing,
        title = { Text(stringResource(Res.string.recipe_form_leave_title)) },
        text = {
            Text(stringResource(if (canSave) Res.string.recipe_form_leave_text else Res.string.recipe_form_leave_text_incomplete))
        },
        confirmButton = {
            FlowRow(horizontalArrangement = Arrangement.End) {
                TextButton(onClick = callbacks.onDiscard) { Text(stringResource(Res.string.recipe_form_leave_discard)) }
                TextButton(onClick = callbacks.onKeepEditing) { Text(stringResource(Res.string.recipe_form_leave_keep_editing)) }
                if (canSave) {
                    TextButton(onClick = callbacks.onSaveAndLeave) { Text(stringResource(Res.string.recipe_form_leave_save)) }
                }
            }
        },
    )
}

/** Says the form opened with the unsaved changes from last time (RC-53 AC2), and offers to start over. */
@Composable
internal fun RestoredNote(callbacks: UnsavedChangesCallbacks) {
    NoteCard(
        text = stringResource(Res.string.recipe_form_restored),
        actions = {
            TextButton(onClick = callbacks.onStartOver) { Text(stringResource(Res.string.recipe_form_start_over)) }
            TextButton(onClick = callbacks.onDismissRestored) { Text(stringResource(Res.string.recipe_form_restored_ok)) }
        },
    )
}

/**
 * The recipe list's notes about forms left unsaved when the app closed
 * (RC-53 AC2): one per draft, to open it or discard it. Discarding asks first.
 */
@Composable
internal fun UnsavedDrafts(
    drafts: List<UnsavedDraft>,
    onOpen: (UnsavedDraft) -> Unit,
    onDiscard: (UnsavedDraft) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (drafts.isEmpty()) return
    // The recipe id of the draft being discarded; "" for the new recipe's draft.
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    drafts.firstOrNull { (it.recipeId ?: "") == asking }?.let { draft ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(Res.string.recipe_list_draft_discard_title)) },
            text = { Text(stringResource(Res.string.recipe_list_draft_discard_text)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    onDiscard(draft)
                }) { Text(stringResource(Res.string.recipe_list_draft_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { asking = null }) { Text(stringResource(Res.string.recipe_list_draft_discard_cancel)) }
            },
        )
    }
    Column(
        modifier.padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
    ) {
        drafts.forEach { draft ->
            NoteCard(
                text = draftLabel(draft),
                actions = {
                    TextButton(onClick = { asking = draft.recipeId ?: "" }) {
                        Text(stringResource(Res.string.recipe_list_draft_discard))
                    }
                    TextButton(onClick = { onOpen(draft) }) { Text(stringResource(Res.string.recipe_list_draft_open)) }
                },
            )
        }
    }
}

@Composable
private fun draftLabel(draft: UnsavedDraft): String {
    val title = draft.title.trim()
    return when {
        draft.recipeId == null && title.isEmpty() -> stringResource(Res.string.recipe_list_draft_new_untitled)
        draft.recipeId == null -> stringResource(Res.string.recipe_list_draft_new, title)
        title.isEmpty() -> stringResource(Res.string.recipe_list_draft_edit_untitled)
        else -> stringResource(Res.string.recipe_list_draft_edit, title)
    }
}

/** A tinted card with a message and its buttons, which wrap below it when they don't fit. */
@Composable
internal fun NoteCard(text: String, actions: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(start = MaterialTheme.spacing.medium, top = MaterialTheme.spacing.medium, end = MaterialTheme.spacing.small)) {
            Text(
                text,
                modifier = Modifier.padding(end = MaterialTheme.spacing.small).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { actions() }
        }
    }
}
