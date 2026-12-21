package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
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
import recipecatalog.app.shared.generated.resources.edit_recipe_conflict_keep_mine
import recipecatalog.app.shared.generated.resources.edit_recipe_conflict_load_saved
import recipecatalog.app.shared.generated.resources.edit_recipe_conflict_text
import recipecatalog.app.shared.generated.resources.edit_recipe_conflict_title
import recipecatalog.app.shared.generated.resources.edit_recipe_title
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
import recipecatalog.app.shared.generated.resources.new_recipe_required
import recipecatalog.app.shared.generated.resources.new_recipe_save
import recipecatalog.app.shared.generated.resources.new_recipe_saving
import recipecatalog.app.shared.generated.resources.new_recipe_servings_not_a_number
import recipecatalog.app.shared.generated.resources.new_recipe_title
import recipecatalog.app.shared.generated.resources.recipe_detail_error
import recipecatalog.app.shared.generated.resources.recipe_detail_not_found
import recipecatalog.app.shared.generated.resources.recipe_ingredients_heading
import recipecatalog.app.shared.generated.resources.recipe_steps_heading

/**
 * The recipe form, for a new recipe (RC-45) or an edit (RC-46): title,
 * servings, language by name, ingredient rows with amounts and units
 * ([IngredientEditor], RC-47), step rows ([StepEditor], RC-48), and the
 * optional details ([RecipeDetailsSection], RC-49). Save stays off until everything
 * required is filled in; each field says what it still needs. Server errors
 * show next to their field. An edit first loads the recipe, with a retry if
 * that fails, and asks what to do if the recipe was saved elsewhere meanwhile
 * ([ConflictDialog]). Leaving with changes asks whether to save, discard or
 * keep editing ([LeaveDialog]); changes kept from last time are pointed out,
 * with a way to start over ([RestoredNote], RC-53).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeFormScreen(
    uiState: RecipeFormUiState,
    onBack: () -> Unit,
    onTitleChange: (String) -> Unit = {},
    onServingsChange: (String) -> Unit = {},
    onLanguageChange: (tag: String) -> Unit = {},
    ingredientCallbacks: IngredientEditorCallbacks = IngredientEditorCallbacks(),
    onAddIngredient: () -> Unit = {},
    stepCallbacks: StepEditorCallbacks = StepEditorCallbacks(),
    onAddStep: () -> Unit = {},
    detailsCallbacks: RecipeDetailsCallbacks = RecipeDetailsCallbacks(),
    onSave: () -> Unit = {},
    onRetryLoad: () -> Unit = {},
    onKeepMyChanges: () -> Unit = {},
    onLoadSavedVersion: () -> Unit = {},
    onDismissConflict: () -> Unit = {},
    unsavedChangesCallbacks: UnsavedChangesCallbacks = UnsavedChangesCallbacks(),
) {
    if (uiState.conflict != null) ConflictDialog(onKeepMyChanges, onLoadSavedVersion, onDismissConflict)
    if (uiState.leaving) LeaveDialog(uiState.canSave, unsavedChangesCallbacks)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (uiState.editing) Res.string.edit_recipe_title else Res.string.new_recipe_title)) },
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
        val loadError = uiState.loadError
        when {
            uiState.loading -> Box(Modifier.fillMaxSize().padding(padding)) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
            loadError != null -> Box(Modifier.fillMaxSize().padding(padding)) {
                when (loadError) {
                    DataError.NotFound -> LoadError(Res.string.recipe_detail_not_found, onRetry = null, Modifier.align(Alignment.Center))
                    DataError.TooManyRequests -> LoadError(Res.string.error_too_many_requests, onRetryLoad, Modifier.align(Alignment.Center))
                    else -> LoadError(Res.string.recipe_detail_error, onRetryLoad, Modifier.align(Alignment.Center))
                }
            }
            else -> FormContent(
                uiState, padding, onTitleChange, onServingsChange, onLanguageChange,
                ingredientCallbacks, onAddIngredient, stepCallbacks, onAddStep, detailsCallbacks, unsavedChangesCallbacks,
            )
        }
    }
}

/** The form's fields, filled in from [uiState]. */
@Composable
private fun FormContent(
    uiState: RecipeFormUiState,
    padding: PaddingValues,
    onTitleChange: (String) -> Unit,
    onServingsChange: (String) -> Unit,
    onLanguageChange: (tag: String) -> Unit,
    ingredientCallbacks: IngredientEditorCallbacks,
    onAddIngredient: () -> Unit,
    stepCallbacks: StepEditorCallbacks,
    onAddStep: () -> Unit,
    detailsCallbacks: RecipeDetailsCallbacks,
    unsavedChangesCallbacks: UnsavedChangesCallbacks,
) {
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
        if (uiState.restored) RestoredNote(unsavedChangesCallbacks)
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
        IngredientEditor(
            ingredients = uiState.ingredients,
            serverErrors = uiState.serverErrors,
            showRequired = MissingField.Ingredient in missing,
            callbacks = ingredientCallbacks,
        )
        AddRowButton(Res.string.new_recipe_add_ingredient, onAddIngredient)

        SectionHeading(Res.string.recipe_steps_heading)
        uiState.serverErrors[FormField.Steps]?.let { ErrorText(it) }
        StepEditor(
            steps = uiState.steps,
            serverErrors = uiState.serverErrors,
            splitOffer = uiState.splitOffer,
            showRequired = MissingField.Step in missing,
            callbacks = stepCallbacks,
        )
        AddRowButton(Res.string.new_recipe_add_step, onAddStep)

        RecipeDetailsSection(
            details = uiState.details,
            expanded = uiState.detailsExpanded,
            tagSuggestions = uiState.tagSuggestions,
            serverErrors = uiState.serverErrors,
            callbacks = detailsCallbacks,
        )
    }
}

/**
 * Asks what to do when the recipe was saved somewhere else after this edit
 * started (RC-46 AC3): keep these changes and save them over it, or load the
 * saved version instead. Either way it's the user's choice; nothing is lost
 * without asking.
 */
@Composable
private fun ConflictDialog(onKeepMine: () -> Unit, onLoadSaved: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.edit_recipe_conflict_title)) },
        text = { Text(stringResource(Res.string.edit_recipe_conflict_text)) },
        confirmButton = {
            TextButton(onClick = onKeepMine) { Text(stringResource(Res.string.edit_recipe_conflict_keep_mine)) }
        },
        dismissButton = {
            TextButton(onClick = onLoadSaved) { Text(stringResource(Res.string.edit_recipe_conflict_load_saved)) }
        },
    )
}

/** Why saving failed when it wasn't one field: offline, signed out, or fields the form doesn't show. */
@Composable
private fun FormErrors(uiState: RecipeFormUiState) {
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
internal fun ErrorText(text: String) {
    Text(
        text,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
internal fun SectionHeading(text: StringResource) {
    Text(
        stringResource(text),
        modifier = Modifier.padding(top = MaterialTheme.spacing.medium).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
internal fun AddRowButton(text: StringResource, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(painterResource(Res.drawable.ic_add), contentDescription = null)
        Text(stringResource(text), Modifier.padding(start = MaterialTheme.spacing.small))
    }
}

/**
 * A labelled text field. A [serverError] shows in the error colour; otherwise
 * [hint] says what the field still needs, in the error colour too when
 * [hintIsError] (what's typed is wrong, not just missing).
 */
@Composable
internal fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: StringResource,
    serverError: String?,
    hint: StringResource?,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    hintIsError: Boolean = false,
) {
    val labelText = stringResource(label)
    val supporting = serverError ?: hint?.let { stringResource(it) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(labelText) },
        supportingText = supporting?.let { { Text(it) } },
        isError = serverError != null || (hint != null && hintIsError),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            keyboardType = keyboardType,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
