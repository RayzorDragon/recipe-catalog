package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.designsystem.FieldPair
import io.github.rayzordragon.recipecatalog.designsystem.PairedField
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.ic_close
import recipecatalog.app.feature.recipes.generated.resources.ic_delete
import recipecatalog.app.feature.recipes.generated.resources.ic_expand_more
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_add_equipment
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_collapsed
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_expanded
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_heading
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_problem
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_summary
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_equipment_label
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_equipment_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_field_yield
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_source_author
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_source_name
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_source_url
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_source_url_invalid
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_tag_add_suggestion
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_tag_input
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_tag_input_hint
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_tag_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_tag_suggestions
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_tags_heading
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_cook
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_heading
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_hours
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_hours_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_invalid
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_minutes
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_minutes_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_prep
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_total
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_total_hint
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_total_too_short
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_yield_example
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_yield_plural
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_yield_plural_hint
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_yield_singular
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_yield_singular_hint
import recipecatalog.app.feature.recipes.generated.resources.recipe_equipment_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_notes_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_source_heading

/** What the user does in the details section; each event names its field or row. */
class RecipeDetailsCallbacks(
    val onToggle: () -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onYieldChange: (String) -> Unit = {},
    /** The yield's plural was typed, or its singular when the yield is more than one (RC-118). */
    val onOtherYieldFormChange: (String) -> Unit = {},
    val onTimeChange: (TimeKind, DurationDraft) -> Unit = { _, _ -> },
    val onEquipmentChange: (key: Long, text: String) -> Unit = { _, _ -> },
    val onAddEquipment: () -> Unit = {},
    val onRemoveEquipment: (key: Long) -> Unit = {},
    val onSourceNameChange: (String) -> Unit = {},
    val onSourceAuthorChange: (String) -> Unit = {},
    val onSourceUrlChange: (String) -> Unit = {},
    val onTagInputChange: (String) -> Unit = {},
    /** A suggestion was tapped (the tag), or the tag being typed was ended (null). */
    val onAddTag: (tag: String?) -> Unit = {},
    val onRemoveTag: (tag: String) -> Unit = {},
)

/**
 * The recipe form's optional details (RC-49): notes, yield, times, equipment,
 * source and tags, under a heading that opens and closes them so the basic
 * form stays short (AC4). Closed, it says what's inside, and warns when
 * something in it stops the recipe from saving. A yield with an amount and an
 * item also asks for the item's other form ("pies" for "1 pie"), suggested when
 * the recipe's language, [languageTag], is English (RC-118).
 */
@Composable
internal fun RecipeDetailsSection(
    details: RecipeDetailsDraft,
    languageTag: String,
    expanded: Boolean,
    tagSuggestions: List<String>,
    serverErrors: Map<FormField, FieldError>,
    callbacks: RecipeDetailsCallbacks,
) {
    DetailsHeader(expanded, callbacks.onToggle)
    if (!expanded) {
        if (details.problems.isNotEmpty()) ErrorText(stringResource(Res.string.new_recipe_details_problem))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        val notesError = serverErrors[FormField.Notes]?.text()
        val notesLabel = stringResource(Res.string.recipe_notes_heading)
        OutlinedTextField(
            value = details.notes,
            onValueChange = callbacks.onNotesChange,
            label = { Text(notesLabel) },
            supportingText = notesError?.let { { Text(it) } },
            isError = notesError != null,
            minLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().formField(FormField.Notes),
        )
        FormTextField(
            value = details.yieldLabel,
            onValueChange = callbacks.onYieldChange,
            label = Res.string.new_recipe_field_yield,
            serverError = serverErrors[FormField.Yield]?.text(),
            hint = Res.string.new_recipe_yield_example,
            modifier = Modifier.formField(FormField.Yield),
        )
        details.splitYield?.let { split ->
            FormTextField(
                value = details.otherYieldFormText(languageTag),
                onValueChange = callbacks.onOtherYieldFormChange,
                label = if (split.isPlural) Res.string.new_recipe_yield_singular else Res.string.new_recipe_yield_plural,
                serverError = null,
                hint = if (split.isPlural) Res.string.new_recipe_yield_singular_hint else Res.string.new_recipe_yield_plural_hint,
                capitalization = KeyboardCapitalization.None,
            )
        }

        SubHeading(Res.string.new_recipe_time_heading)
        TimeKind.entries.forEach { kind ->
            TimeField(kind, details, serverErrors[FormField.Time(kind)]?.text(), callbacks.onTimeChange)
        }

        SubHeading(Res.string.recipe_equipment_heading)
        details.equipment.forEachIndexed { index, row ->
            EquipmentRow(index + 1, row, serverErrors[FormField.Equipment(row.key)]?.text(), callbacks)
        }
        AddRowButton(Res.string.new_recipe_add_equipment, callbacks.onAddEquipment)

        SubHeading(Res.string.recipe_source_heading)
        serverErrors[FormField.Source]?.let { ErrorText(it.text(), Modifier.formField(FormField.Source)) }
        FormTextField(
            value = details.sourceName,
            onValueChange = callbacks.onSourceNameChange,
            label = Res.string.new_recipe_source_name,
            serverError = null,
            hint = null,
            capitalization = KeyboardCapitalization.Words,
        )
        FormTextField(
            value = details.sourceAuthor,
            onValueChange = callbacks.onSourceAuthorChange,
            label = Res.string.new_recipe_source_author,
            serverError = null,
            hint = null,
            capitalization = KeyboardCapitalization.Words,
        )
        FormTextField(
            value = details.sourceUrl,
            onValueChange = callbacks.onSourceUrlChange,
            label = Res.string.new_recipe_source_url,
            serverError = serverErrors[FormField.SourceUrl]?.text(),
            hint = Res.string.new_recipe_source_url_invalid.takeIf { DetailsProblem.SourceUrl in details.problems },
            keyboardType = KeyboardType.Uri,
            capitalization = KeyboardCapitalization.None,
            hintIsError = true,
            modifier = Modifier.formField(FormField.SourceUrl),
        )

        SubHeading(Res.string.new_recipe_tags_heading)
        TagEditor(details, tagSuggestions, serverErrors[FormField.Tags]?.text(), callbacks)
    }
}

/** The section's heading: a button that opens or closes it, announced with its state. */
@Composable
private fun DetailsHeader(expanded: Boolean, onToggle: () -> Unit) {
    val state = stringResource(if (expanded) Res.string.new_recipe_details_expanded else Res.string.new_recipe_details_collapsed)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = MaterialTheme.spacing.medium)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = state
            }
            .padding(vertical = MaterialTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.new_recipe_details_heading), style = MaterialTheme.typography.titleMedium)
            if (!expanded) {
                Text(
                    stringResource(Res.string.new_recipe_details_summary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            painterResource(Res.drawable.ic_expand_more),
            contentDescription = null,
            modifier = Modifier.rotate(if (expanded) 180f else 0f),
        )
    }
}

@Composable
private fun SubHeading(text: StringResource) {
    Text(
        stringResource(text),
        modifier = Modifier.padding(vertical = MaterialTheme.spacing.small).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
    )
}

/** One time as hours and minutes, with what's wrong with it or, for the total, how it's worked out. */
@Composable
private fun TimeField(
    kind: TimeKind,
    details: RecipeDetailsDraft,
    serverError: String?,
    onChange: (TimeKind, DurationDraft) -> Unit,
) {
    val time = details.time(kind)
    val name = stringResource(
        when (kind) {
            TimeKind.Prep -> Res.string.new_recipe_time_prep
            TimeKind.Cook -> Res.string.new_recipe_time_cook
            TimeKind.Total -> Res.string.new_recipe_time_total
        },
    )
    val problems = details.problems
    val problem = when {
        serverError != null -> serverError
        !time.isValid -> stringResource(Res.string.new_recipe_time_invalid)
        kind == TimeKind.Total && DetailsProblem.TotalTooShort in problems -> stringResource(Res.string.new_recipe_time_total_too_short)
        else -> null
    }
    Column(Modifier.formField(FormField.Time(kind))) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        val hours = stringResource(Res.string.new_recipe_time_hours)
        val minutes = stringResource(Res.string.new_recipe_time_minutes)
        FieldPair(
            PairedField(listOf(hours)) { fieldModifier ->
                NumberField(
                    value = time.hours,
                    onValueChange = { onChange(kind, time.copy(hours = it)) },
                    label = hours,
                    spoken = stringResource(Res.string.new_recipe_time_hours_spoken, name),
                    isError = problem != null,
                    modifier = fieldModifier,
                )
            },
            PairedField(listOf(minutes)) { fieldModifier ->
                NumberField(
                    value = time.minutes,
                    onValueChange = { onChange(kind, time.copy(minutes = it)) },
                    label = minutes,
                    spoken = stringResource(Res.string.new_recipe_time_minutes_spoken, name),
                    isError = problem != null,
                    modifier = fieldModifier,
                )
            },
        )
        // Lined up with the supporting text under other fields.
        Column(Modifier.padding(start = MaterialTheme.spacing.medium)) {
            when {
                problem != null -> ErrorText(problem)
                kind == TimeKind.Total -> Text(
                    stringResource(Res.string.new_recipe_time_total_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    spoken: String,
    isError: Boolean,
    modifier: Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { SpokenLabel(label, spoken) },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = modifier,
    )
}

@Composable
private fun EquipmentRow(number: Int, row: EquipmentDraft, serverError: String?, callbacks: RecipeDetailsCallbacks) {
    val label = stringResource(Res.string.new_recipe_equipment_label, number.toString())
    Row(Modifier.formField(FormField.Equipment(row.key)), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = row.text,
            onValueChange = { callbacks.onEquipmentChange(row.key, it) },
            label = { Text(label) },
            supportingText = serverError?.let { { Text(it) } },
            isError = serverError != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { callbacks.onRemoveEquipment(row.key) }) {
            Icon(
                painterResource(Res.drawable.ic_delete),
                contentDescription = stringResource(Res.string.new_recipe_equipment_remove, number.toString()),
            )
        }
    }
}

/**
 * The tags added so far as chips that remove them, a field to type one, and
 * existing tags that match what's typed (AC3). Return or a comma adds what's typed.
 */
@Composable
private fun TagEditor(
    details: RecipeDetailsDraft,
    suggestions: List<String>,
    serverError: String?,
    callbacks: RecipeDetailsCallbacks,
) {
    if (details.tags.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
            details.tags.forEach { tag ->
                val remove = stringResource(Res.string.new_recipe_tag_remove, tag)
                InputChip(
                    selected = false,
                    onClick = { callbacks.onRemoveTag(tag) },
                    label = { Text(tag, Modifier.clearAndSetSemantics {}) },
                    trailingIcon = { Icon(painterResource(Res.drawable.ic_close), contentDescription = null) },
                    modifier = Modifier.semantics { contentDescription = remove },
                )
            }
        }
    }
    val label = stringResource(Res.string.new_recipe_tag_input)
    val supporting = serverError ?: stringResource(Res.string.new_recipe_tag_input_hint)
    OutlinedTextField(
        value = details.tagInput,
        onValueChange = callbacks.onTagInputChange,
        label = { Text(label) },
        supportingText = { Text(supporting) },
        isError = serverError != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { callbacks.onAddTag(null) }),
        modifier = Modifier.fillMaxWidth().formField(FormField.Tags),
    )
    if (suggestions.isNotEmpty()) {
        Text(
            stringResource(Res.string.new_recipe_tag_suggestions),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
            suggestions.forEach { tag ->
                val add = stringResource(Res.string.new_recipe_tag_add_suggestion, tag)
                SuggestionChip(
                    onClick = { callbacks.onAddTag(tag) },
                    label = { Text(tag, Modifier.clearAndSetSemantics {}) },
                    modifier = Modifier.semantics { contentDescription = add },
                )
            }
        }
    }
}
