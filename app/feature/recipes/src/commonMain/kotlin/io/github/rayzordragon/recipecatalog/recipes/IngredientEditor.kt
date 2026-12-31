package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.IngredientUnit
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.designsystem.FieldPair
import io.github.rayzordragon.recipecatalog.designsystem.PairedField
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.platform.LocalNumberFormat
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.ic_close
import recipecatalog.app.feature.recipes.generated.resources.ic_delete
import recipecatalog.app.feature.recipes.generated.resources.ic_drag_handle
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_amount_invalid
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_amount
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_amount_example
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_amount_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_label
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_name_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_note
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_note_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_unit
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_unit_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_keep_version
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_keep_version_hint
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_keep_version_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_link_add
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_link_add_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_link_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_linked
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_linked_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_linked_unknown
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_linked_unknown_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_down
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_up
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_unit_needs_amount
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_unit_none
import sh.calvin.reorderable.ReorderableColumn

/** What the ingredient rows report. Keys are [IngredientDraft.key]s; units are [IngredientUnit.code]s. */
class IngredientEditorCallbacks(
    val onNameChange: (key: Long, name: String) -> Unit = { _, _ -> },
    val onQuantityChange: (key: Long, quantity: String) -> Unit = { _, _ -> },
    val onUnitChange: (key: Long, unit: String?) -> Unit = { _, _ -> },
    val onNoteChange: (key: Long, note: String) -> Unit = { _, _ -> },
    val onLink: (key: Long) -> Unit = {},
    val onUnlink: (key: Long) -> Unit = {},
    val onKeepVersion: (key: Long, keep: Boolean) -> Unit = { _, _ -> },
    /** An allergen, an `Allergen` code, was tapped: flags it, or takes the flag off (RC-52). */
    val onAllergenClick: (key: Long, code: String) -> Unit = { _, _ -> },
    val onRemove: (key: Long) -> Unit = {},
    val onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
)

/**
 * The ingredient rows of the recipe form (RC-47). Each row has a name, an
 * amount ("1 1/2", "1.5" or "½"), a unit from [IngredientUnit] or none, and a
 * note. Rows move by dragging their handle; screen readers get "Move up" and
 * "Move down" actions on the name field instead, and every field says which
 * ingredient it belongs to. An ingredient can be made from another recipe
 * (RC-121): a button picks it, and a linked row names it, with a button to
 * remove the link and a switch to stay on its version (RC-120). Each row can
 * be flagged with allergens ([IngredientAllergens], RC-52).
 *
 * @param languageTag the recipe's language: allergens are suggested when it's English.
 * @param linkedTitles the titles of recipes by id, to name the linked ones.
 * @param thousandsMark the phone's mark between thousands, to read typed amounts with (RC-123).
 * @param showRequired says the first row needs filling in: the form has no ingredient yet.
 */
@Composable
fun IngredientEditor(
    ingredients: List<IngredientDraft>,
    serverErrors: Map<FormField, FieldError>,
    showRequired: Boolean,
    callbacks: IngredientEditorCallbacks,
    languageTag: String = Recipe.DEFAULT_LANGUAGE,
    linkedTitles: Map<String, String> = emptyMap(),
    thousandsMark: Char? = null,
) {
    ReorderableColumn(
        list = ingredients,
        onSettle = callbacks.onMove,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
    ) { index, draft, isDragging ->
        key(draft.key) {
            ReorderableItem {
                // A background, not a Surface: a Surface clips, which cut off the top of the name's floating label at 200% text.
                val background = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface
                Column(Modifier.background(background)) {
                    Row(verticalAlignment = Alignment.Top) {
                        // Screen readers move rows with the actions on the name field instead.
                        Box(
                            Modifier.minimumInteractiveComponentSize().draggableHandle().clearAndSetSemantics {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(Res.drawable.ic_drag_handle), contentDescription = null)
                        }
                        IngredientFields(
                            draft = draft,
                            suggestedAllergens = remember(draft, languageTag) { draft.suggestedAllergens(languageTag) },
                            problem = draft.problem(thousandsMark),
                            index = index,
                            count = ingredients.size,
                            serverErrors = serverErrors,
                            showRequired = showRequired && index == 0,
                            callbacks = callbacks,
                            linkedTitle = draft.recipeId?.let(linkedTitles::get),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (index < ingredients.lastIndex) HorizontalDivider(Modifier.padding(top = MaterialTheme.spacing.small))
                }
            }
        }
    }
}

@Composable
private fun IngredientFields(
    draft: IngredientDraft,
    suggestedAllergens: List<String>,
    problem: IngredientProblem?,
    index: Int,
    count: Int,
    serverErrors: Map<FormField, FieldError>,
    showRequired: Boolean,
    callbacks: IngredientEditorCallbacks,
    linkedTitle: String?,
    modifier: Modifier = Modifier,
) {
    val number = (index + 1).toString()
    @Composable
    fun error(part: IngredientPart) = serverErrors[FormField.Ingredient(draft.key, part)]?.text()
    val moveUp = stringResource(Res.string.new_recipe_move_up)
    val moveDown = stringResource(Res.string.new_recipe_move_down)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        val nameError = error(IngredientPart.Name)
        val nameHint = when {
            showRequired -> stringResource(Res.string.new_recipe_ingredient_required)
            problem == IngredientProblem.NameMissing -> stringResource(Res.string.new_recipe_ingredient_name_required)
            else -> null
        }
        // Only the name's line has the remove button, so the amount and unit get the full width.
        Row(verticalAlignment = Alignment.Top) {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { callbacks.onNameChange(draft.key, it) },
                label = { Text(stringResource(Res.string.new_recipe_ingredient_label, number)) },
                supportingText = (nameError ?: nameHint)?.let { { Text(it) } },
                isError = nameError != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f).formField(FormField.Ingredient(draft.key, IngredientPart.Name)).semantics {
                    customActions = buildList {
                        if (index > 0) add(CustomAccessibilityAction(moveUp) { callbacks.onMove(index, index - 1); true })
                        if (index < count - 1) add(CustomAccessibilityAction(moveDown) { callbacks.onMove(index, index + 1); true })
                    }
                },
            )
            IconButton(onClick = { callbacks.onRemove(draft.key) }) {
                Icon(painterResource(Res.drawable.ic_delete), contentDescription = stringResource(Res.string.new_recipe_ingredient_remove, number))
            }
        }
        FieldPair(
            PairedField(listOf(stringResource(Res.string.new_recipe_ingredient_amount))) { fieldModifier ->
                AmountField(draft, problem, number, error(IngredientPart.Quantity), callbacks, fieldModifier.formField(FormField.Ingredient(draft.key, IngredientPart.Quantity)))
            },
            // Every unit, not just the picked one, so the fields don't move when another is picked.
            PairedField(
                IngredientUnit.entries.map { unitName(it) } +
                    listOf(stringResource(Res.string.new_recipe_unit_none), stringResource(Res.string.new_recipe_ingredient_unit)),
                isDropdown = true,
            ) { fieldModifier ->
                UnitField(draft, number, error(IngredientPart.Unit), callbacks, fieldModifier.formField(FormField.Ingredient(draft.key, IngredientPart.Unit)))
            },
        )
        val noteSpoken = stringResource(Res.string.new_recipe_ingredient_note_spoken, number)
        val noteError = error(IngredientPart.Note)
        OutlinedTextField(
            value = draft.note,
            onValueChange = { callbacks.onNoteChange(draft.key, it) },
            label = { SpokenLabel(stringResource(Res.string.new_recipe_ingredient_note), noteSpoken) },
            supportingText = noteError?.let { { Text(it) } },
            isError = noteError != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().formField(FormField.Ingredient(draft.key, IngredientPart.Note)),
        )
        Column(
            Modifier.formField(FormField.Ingredient(draft.key, IngredientPart.Link)),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
        ) {
            IngredientLink(draft, number, linkedTitle, error(IngredientPart.Link), callbacks)
        }
        Column(
            Modifier.formField(FormField.Ingredient(draft.key, IngredientPart.Allergens)),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
        ) {
            IngredientAllergens(draft, number, suggestedAllergens, onAllergenClick = { callbacks.onAllergenClick(draft.key, it) })
            error(IngredientPart.Allergens)?.let { ErrorText(it) }
        }
    }
}

/**
 * The recipe the ingredient is made from (RC-121), named by [title] when it's
 * known, with a button to remove the link and a switch to stay on its version
 * (RC-120); or a button to pick one.
 */
@Composable
private fun IngredientLink(
    draft: IngredientDraft,
    number: String,
    title: String?,
    serverError: String?,
    callbacks: IngredientEditorCallbacks,
) {
    if (draft.recipeId == null) {
        val spoken = stringResource(Res.string.new_recipe_link_add_spoken, number)
        TextButton(onClick = { callbacks.onLink(draft.key) }) {
            Text(stringResource(Res.string.new_recipe_link_add), Modifier.semantics { contentDescription = spoken })
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val shown = if (title == null) stringResource(Res.string.new_recipe_linked_unknown) else stringResource(Res.string.new_recipe_linked, title)
            val spoken = if (title == null) {
                stringResource(Res.string.new_recipe_linked_unknown_spoken, number)
            } else {
                stringResource(Res.string.new_recipe_linked_spoken, number, title)
            }
            Text(shown, Modifier.weight(1f).semantics { contentDescription = spoken }, style = MaterialTheme.typography.bodyLarge)
            IconButton(onClick = { callbacks.onUnlink(draft.key) }) {
                Icon(painterResource(Res.drawable.ic_close), contentDescription = stringResource(Res.string.new_recipe_link_remove, number))
            }
        }
        KeepVersionSwitch(draft, number, onChange = { callbacks.onKeepVersion(draft.key, it) })
    }
    serverError?.let { ErrorText(it) }
}

/**
 * Whether the ingredient stays on a version of its recipe (RC-120), with which
 * one, or what that means, under it. The whole row is the switch.
 */
@Composable
private fun KeepVersionSwitch(draft: IngredientDraft, number: String, onChange: (Boolean) -> Unit) {
    val hint = draft.recipeVersion?.let { versionNote(it, newerExists = draft.newerRecipeVersion != null) }
        ?: stringResource(Res.string.new_recipe_keep_version_hint)
    val spoken = stringResource(Res.string.new_recipe_keep_version_spoken, number, hint)
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = draft.keepVersion, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = spoken }
            .padding(vertical = MaterialTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = MaterialTheme.spacing.medium)) {
            Text(stringResource(Res.string.new_recipe_keep_version), style = MaterialTheme.typography.bodyLarge)
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = draft.keepVersion, onCheckedChange = null)
    }
}

@Composable
private fun AmountField(
    draft: IngredientDraft,
    problem: IngredientProblem?,
    number: String,
    serverError: String?,
    callbacks: IngredientEditorCallbacks,
    modifier: Modifier,
) {
    val spoken = stringResource(Res.string.new_recipe_ingredient_amount_spoken, number)
    val hint = when (problem) {
        IngredientProblem.BadQuantity -> stringResource(Res.string.new_recipe_amount_invalid, LocalNumberFormat.current.format(1.5))
        IngredientProblem.UnitWithoutQuantity -> stringResource(Res.string.new_recipe_unit_needs_amount)
        else -> null
    }
    OutlinedTextField(
        value = draft.quantity,
        onValueChange = { callbacks.onQuantityChange(draft.key, it) },
        label = { SpokenLabel(stringResource(Res.string.new_recipe_ingredient_amount), spoken) },
        placeholder = { Text(stringResource(Res.string.new_recipe_ingredient_amount_example, LocalNumberFormat.current.format(1.5))) },
        supportingText = (serverError ?: hint)?.let { { Text(it) } },
        isError = serverError != null,
        singleLine = true,
        // The text keyboard: number pads have no space or slash for "1 1/2".
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        modifier = modifier,
    )
}

/** Picks one of [IngredientUnit] by its full name ("tablespoons"), or no unit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitField(
    draft: IngredientDraft,
    number: String,
    serverError: String?,
    callbacks: IngredientEditorCallbacks,
    modifier: Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    // Picking leaves nothing focused, so the next tap goes straight to the field it's on.
    fun pick(unit: String?) {
        callbacks.onUnitChange(draft.key, unit)
        expanded = false
        focusManager.clearFocus()
    }
    val spoken = stringResource(Res.string.new_recipe_ingredient_unit_spoken, number)
    val selected = draft.unit?.let { code -> IngredientUnit.fromCode(code)?.let { unitName(it) } ?: code }
        ?: stringResource(Res.string.new_recipe_unit_none)
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            label = { SpokenLabel(stringResource(Res.string.new_recipe_ingredient_unit), spoken) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            supportingText = serverError?.let { { Text(it) } },
            isError = serverError != null,
            // Not singleLine: a name too long for even the full width at 200% text wraps instead of being cut off.
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.exposedDropdownSize()) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.new_recipe_unit_none)) },
                onClick = { pick(null) },
            )
            IngredientUnit.entries.forEach { unit ->
                DropdownMenuItem(
                    text = { Text(unitName(unit)) },
                    onClick = { pick(unit.code) },
                )
            }
        }
    }
}

/**
 * A field label that shows [text] ("Amount") and tells screen readers [spoken]
 * ("Amount, ingredient 2") instead, so each row's fields say which row they're in.
 * It still gives its layout, which tests use to see whether it's cut off.
 */
@Composable
internal fun SpokenLabel(text: String, spoken: String) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text,
        Modifier.clearAndSetSemantics {
            contentDescription = spoken
            getTextLayoutResult { results -> layout?.let(results::add) ?: false }
        },
        onTextLayout = { layout = it },
    )
}

/** The unit's full name as the picker lists it: "grams", "tablespoons". */
@Composable
private fun unitName(unit: IngredientUnit): String = pluralStringResource(unit.spokenName(), 2)
