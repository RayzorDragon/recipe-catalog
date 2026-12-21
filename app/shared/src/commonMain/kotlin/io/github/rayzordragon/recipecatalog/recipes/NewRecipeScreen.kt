package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.designsystem.LanguageField
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.error_too_many_requests
import recipecatalog.app.shared.generated.resources.ic_add
import recipecatalog.app.shared.generated.resources.ic_arrow_back
import recipecatalog.app.shared.generated.resources.navigate_back
import recipecatalog.app.shared.generated.resources.new_recipe_add_ingredient
import recipecatalog.app.shared.generated.resources.new_recipe_add_step
import recipecatalog.app.shared.generated.resources.new_recipe_error_failed
import recipecatalog.app.shared.generated.resources.new_recipe_error_network
import recipecatalog.app.shared.generated.resources.new_recipe_error_signed_out
import recipecatalog.app.shared.generated.resources.new_recipe_field_servings
import recipecatalog.app.shared.generated.resources.new_recipe_field_title
import recipecatalog.app.shared.generated.resources.new_recipe_ingredient_label
import recipecatalog.app.shared.generated.resources.new_recipe_ingredient_required
import recipecatalog.app.shared.generated.resources.new_recipe_required
import recipecatalog.app.shared.generated.resources.new_recipe_save
import recipecatalog.app.shared.generated.resources.new_recipe_saving
import recipecatalog.app.shared.generated.resources.new_recipe_servings_not_a_number
import recipecatalog.app.shared.generated.resources.new_recipe_step_label
import recipecatalog.app.shared.generated.resources.new_recipe_step_required
import recipecatalog.app.shared.generated.resources.new_recipe_title
import recipecatalog.app.shared.generated.resources.recipe_ingredients_heading
import recipecatalog.app.shared.generated.resources.recipe_steps_heading

/**
 * The new recipe form (RC-45): title, servings, language by name, and simple
 * rows for ingredients and steps. Save stays off until everything required is
 * filled in; each field says what it still needs. Server errors show next to
 * their field.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewRecipeScreen(
    uiState: NewRecipeUiState,
    onBack: () -> Unit,
    onTitleChange: (String) -> Unit = {},
    onServingsChange: (String) -> Unit = {},
    onLanguageChange: (tag: String) -> Unit = {},
    onIngredientChange: (row: Int, name: String) -> Unit = { _, _ -> },
    onAddIngredient: () -> Unit = {},
    onStepChange: (row: Int, text: String) -> Unit = { _, _ -> },
    onAddStep: () -> Unit = {},
    onSave: () -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.new_recipe_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = stringResource(Res.string.navigate_back))
                    }
                },
                actions = {
                    if (uiState.saving) {
                        val saving = stringResource(Res.string.new_recipe_saving)
                        CircularProgressIndicator(
                            Modifier.padding(horizontal = MaterialTheme.spacing.medium)
                                .semantics { contentDescription = saving },
                        )
                    } else {
                        TextButton(onClick = onSave, enabled = uiState.canSave) {
                            Text(stringResource(Res.string.new_recipe_save))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val focusManager = LocalFocusManager.current
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // Tapping outside a field closes the keyboard: iOS's number pad has no Return key.
                .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(MaterialTheme.spacing.medium),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
        ) {
            FormErrors(uiState)
            val missing = uiState.missing
            FormTextField(
                value = uiState.title,
                onValueChange = onTitleChange,
                label = Res.string.new_recipe_field_title,
                serverError = uiState.serverErrors[FormField.Title],
                hint = Res.string.new_recipe_required.takeIf { MissingField.Title in missing },
                capitalization = KeyboardCapitalization.Words,
            )
            FormTextField(
                value = uiState.servings,
                onValueChange = onServingsChange,
                label = Res.string.new_recipe_field_servings,
                serverError = uiState.serverErrors[FormField.Servings],
                hint = when {
                    MissingField.Servings in missing -> Res.string.new_recipe_required
                    MissingField.ServingsNotANumber in missing -> Res.string.new_recipe_servings_not_a_number
                    else -> null
                },
                keyboardType = KeyboardType.Number,
            )
            LanguageField(
                selected = uiState.language,
                languages = uiState.languages,
                onSelect = onLanguageChange,
            )
            uiState.serverErrors[FormField.Language]?.let { ErrorText(it) }

            SectionHeading(Res.string.recipe_ingredients_heading)
            uiState.serverErrors[FormField.Ingredients]?.let { ErrorText(it) }
            uiState.ingredients.forEachIndexed { row, name ->
                FormTextField(
                    value = name,
                    onValueChange = { onIngredientChange(row, it) },
                    label = Res.string.new_recipe_ingredient_label,
                    labelNumber = row + 1,
                    serverError = uiState.serverErrors[FormField.IngredientRow(row)],
                    hint = Res.string.new_recipe_ingredient_required.takeIf { row == 0 && MissingField.Ingredient in missing },
                )
            }
            AddRowButton(Res.string.new_recipe_add_ingredient, onAddIngredient)

            SectionHeading(Res.string.recipe_steps_heading)
            uiState.serverErrors[FormField.Steps]?.let { ErrorText(it) }
            uiState.steps.forEachIndexed { row, text ->
                FormTextField(
                    value = text,
                    onValueChange = { onStepChange(row, it) },
                    label = Res.string.new_recipe_step_label,
                    labelNumber = row + 1,
                    serverError = uiState.serverErrors[FormField.StepRow(row)],
                    hint = Res.string.new_recipe_step_required.takeIf { row == 0 && MissingField.Step in missing },
                    singleLine = false,
                )
            }
            AddRowButton(Res.string.new_recipe_add_step, onAddStep)
        }
    }
}

/** Why saving failed when it wasn't one field: offline, signed out, or fields the form doesn't show. */
@Composable
private fun FormErrors(uiState: NewRecipeUiState) {
    val message = when (uiState.error) {
        null -> null
        DataError.Network -> Res.string.new_recipe_error_network
        DataError.Unauthorized -> Res.string.new_recipe_error_signed_out
        DataError.TooManyRequests -> Res.string.error_too_many_requests
        else -> Res.string.new_recipe_error_failed
    }
    message?.let { ErrorText(stringResource(it)) }
    uiState.otherErrors.forEach { ErrorText(it) }
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun SectionHeading(text: StringResource) {
    Text(
        stringResource(text),
        modifier = Modifier.padding(top = MaterialTheme.spacing.medium).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun AddRowButton(text: StringResource, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(painterResource(Res.drawable.ic_add), contentDescription = null)
        Text(stringResource(text), Modifier.padding(start = MaterialTheme.spacing.small))
    }
}

/**
 * A labelled text field. A [serverError] shows in the error colour; otherwise
 * [hint] says what the field still needs.
 */
@Composable
private fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: StringResource,
    serverError: String?,
    hint: StringResource?,
    labelNumber: Int? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    singleLine: Boolean = true,
) {
    val labelText = if (labelNumber != null) stringResource(label, labelNumber.toString()) else stringResource(label)
    val supporting = serverError ?: hint?.let { stringResource(it) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(labelText) },
        supportingText = supporting?.let { { Text(it) } },
        isError = serverError != null,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            keyboardType = keyboardType,
            imeAction = if (singleLine) ImeAction.Next else ImeAction.Default,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
