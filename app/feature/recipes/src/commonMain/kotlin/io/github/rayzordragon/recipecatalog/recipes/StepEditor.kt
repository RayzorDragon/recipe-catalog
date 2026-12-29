package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.ic_delete
import recipecatalog.app.feature.recipes.generated.resources.ic_drag_handle
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_down
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_up
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_keep_as_one
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_label
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_split
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_split_offer
import sh.calvin.reorderable.ReorderableColumn

/** What the step rows report. Keys are [StepDraft.key]s. */
class StepEditorCallbacks(
    val onTextChange: (key: Long, text: String) -> Unit = { _, _ -> },
    val onRemove: (key: Long) -> Unit = {},
    val onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
    val onSplit: (key: Long) -> Unit = {},
    val onKeepAsOne: (key: Long) -> Unit = {},
)

/**
 * The step rows of the recipe form (RC-48), numbered from 1 in their current
 * order. Rows move by dragging their handle; screen readers get "Move up" and
 * "Move down" actions on the text field instead. After a multi-line paste,
 * the row offers to split into one step per line ([splitOffer]).
 *
 * @param splitOffer the [StepDraft.key] of the row that offers to split, if any.
 * @param showRequired says the first row needs filling in: the form has no step yet.
 */
@Composable
fun StepEditor(
    steps: List<StepDraft>,
    serverErrors: Map<FormField, FieldError>,
    splitOffer: Long?,
    showRequired: Boolean,
    callbacks: StepEditorCallbacks,
) {
    ReorderableColumn(
        list = steps,
        onSettle = callbacks.onMove,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
    ) { index, step, isDragging ->
        key(step.key) {
            ReorderableItem {
                val background = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface
                Column(Modifier.background(background)) {
                    Row(verticalAlignment = Alignment.Top) {
                        // Screen readers move rows with the actions on the text field instead.
                        Box(
                            Modifier.minimumInteractiveComponentSize().draggableHandle().clearAndSetSemantics {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(Res.drawable.ic_drag_handle), contentDescription = null)
                        }
                        // The offer sits under the field, lined up with it rather than with the handle.
                        Column(Modifier.weight(1f)) {
                            StepField(
                                step = step,
                                index = index,
                                count = steps.size,
                                serverError = serverErrors[FormField.Step(step.key)]?.text(),
                                showRequired = showRequired && index == 0,
                                callbacks = callbacks,
                            )
                            if (splitOffer == step.key) SplitOffer(step, callbacks)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepField(
    step: StepDraft,
    index: Int,
    count: Int,
    serverError: String?,
    showRequired: Boolean,
    callbacks: StepEditorCallbacks,
    modifier: Modifier = Modifier,
) {
    val number = (index + 1).toString()
    val moveUp = stringResource(Res.string.new_recipe_move_up)
    val moveDown = stringResource(Res.string.new_recipe_move_down)
    val hint = if (showRequired) stringResource(Res.string.new_recipe_step_required) else null
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        OutlinedTextField(
            value = step.text,
            onValueChange = { callbacks.onTextChange(step.key, it) },
            label = { Text(stringResource(Res.string.new_recipe_step_label, number)) },
            supportingText = (serverError ?: hint)?.let { { Text(it) } },
            isError = serverError != null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.weight(1f).formField(FormField.Step(step.key)).semantics {
                customActions = buildList {
                    if (index > 0) add(CustomAccessibilityAction(moveUp) { callbacks.onMove(index, index - 1); true })
                    if (index < count - 1) add(CustomAccessibilityAction(moveDown) { callbacks.onMove(index, index + 1); true })
                }
            },
        )
        IconButton(onClick = { callbacks.onRemove(step.key) }) {
            Icon(painterResource(Res.drawable.ic_delete), contentDescription = stringResource(Res.string.new_recipe_step_remove, number))
        }
    }
}

/** "Split into 4 steps?" under the row a multi-line paste went into, with Keep as one and Split (RC-48 AC2). */
@Composable
private fun SplitOffer(step: StepDraft, callbacks: StepEditorCallbacks) {
    val parts = splitIntoSteps(step.text).size
    Column(Modifier.fillMaxWidth()) {
        Text(
            pluralStringResource(Res.plurals.new_recipe_step_split_offer, parts, parts.toString()),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
        // Wraps onto two lines at large text sizes instead of cutting a button off.
        FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { callbacks.onKeepAsOne(step.key) }) {
                Text(stringResource(Res.string.new_recipe_step_keep_as_one))
            }
            TextButton(onClick = { callbacks.onSplit(step.key) }) {
                Text(stringResource(Res.string.new_recipe_step_split))
            }
        }
    }
}
