package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.designsystem.BackButton
import io.github.rayzordragon.recipecatalog.designsystem.LanguageField
import io.github.rayzordragon.recipecatalog.designsystem.LoadingState
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_conflict_keep_mine
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_conflict_load_saved
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_conflict_text
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_conflict_title
import recipecatalog.app.feature.recipes.generated.resources.edit_recipe_title
import recipecatalog.app.feature.recipes.generated.resources.error_too_many_requests
import recipecatalog.app.feature.recipes.generated.resources.ic_add
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_add_ingredient
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_add_step
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_failed
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_network
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_signed_out
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_field_servings
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_field_title
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_labels_heading
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_save
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_saving
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_servings_not_a_number
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_title
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_loading
import recipecatalog.app.feature.recipes.generated.resources.recipe_ingredients_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_steps_heading

/**
 * The recipe form, for a new recipe (RC-45) or an edit (RC-46): title,
 * servings, language by name, ingredient rows with amounts and units
 * ([IngredientEditor], RC-47) and a sheet to pick the recipe one is made from
 * ([LinkPickerSheet], RC-121), dietary labels with a warning while the
 * ingredients contradict them ([DietaryLabelEditor], RC-52), step rows ([StepEditor], RC-48), photos
 * ([PhotoEditor], RC-50), and the
 * optional details ([RecipeDetailsSection], RC-49). Save stays off until everything
 * required is filled in; each field says what it still needs. Server errors
 * show next to their field, and the form scrolls to the first one; any other
 * reason a save failed stays above the form while it scrolls ([SaveProblem], RC-127). An edit first loads the recipe, with a retry if
 * that fails, and asks what to do if the recipe was saved elsewhere meanwhile
 * ([ConflictDialog]). Saving a recipe whose ingredients contradict its
 * dietary labels warns first ([LabelConflictDialog], RC-31). Leaving with changes asks whether to save, discard or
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
    onDietaryLabelClick: (code: String) -> Unit = {},
    linkPickerCallbacks: LinkPickerCallbacks = LinkPickerCallbacks(),
    stepCallbacks: StepEditorCallbacks = StepEditorCallbacks(),
    onAddStep: () -> Unit = {},
    hasCamera: Boolean = true,
    photoCallbacks: PhotoEditorCallbacks = PhotoEditorCallbacks(),
    detailsCallbacks: RecipeDetailsCallbacks = RecipeDetailsCallbacks(),
    onSave: () -> Unit = {},
    onRetryLoad: () -> Unit = {},
    onKeepMyChanges: () -> Unit = {},
    onLoadSavedVersion: () -> Unit = {},
    onDismissConflict: () -> Unit = {},
    onSaveDespiteLabels: () -> Unit = {},
    onDismissLabelConflicts: () -> Unit = {},
    onScrolledToRejected: () -> Unit = {},
    unsavedChangesCallbacks: UnsavedChangesCallbacks = UnsavedChangesCallbacks(),
) {
    if (uiState.conflict != null) ConflictDialog(onKeepMyChanges, onLoadSavedVersion, onDismissConflict)
    if (uiState.labelConflicts.isNotEmpty()) {
        LabelConflictDialog(uiState.labelConflicts, onSaveDespiteLabels, onDismissLabelConflicts)
    }
    if (uiState.linkingKey != null) LinkPickerSheet(uiState, linkPickerCallbacks)
    if (uiState.leaving) LeaveDialog(uiState.canSave, unsavedChangesCallbacks)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (uiState.editing) Res.string.edit_recipe_title else Res.string.new_recipe_title)) },
                navigationIcon = { BackButton(onBack) },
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
            uiState.loading -> LoadingState(stringResource(Res.string.recipe_detail_loading), Modifier.padding(padding))
            loadError != null -> LoadError(loadError, LoadSubject.Recipe, onRetryLoad, Modifier.padding(padding))
            else -> FormContent(
                uiState, padding, onTitleChange, onServingsChange, onLanguageChange,
                ingredientCallbacks, onAddIngredient, onDietaryLabelClick, stepCallbacks, onAddStep, hasCamera, photoCallbacks,
                detailsCallbacks, onScrolledToRejected, unsavedChangesCallbacks,
            )
        }
    }
}

/** Why the last save failed, if it did, above the form's fields, filled in from [uiState]. */
@Composable
private fun FormContent(
    uiState: RecipeFormUiState,
    padding: PaddingValues,
    onTitleChange: (String) -> Unit,
    onServingsChange: (String) -> Unit,
    onLanguageChange: (tag: String) -> Unit,
    ingredientCallbacks: IngredientEditorCallbacks,
    onAddIngredient: () -> Unit,
    onDietaryLabelClick: (code: String) -> Unit,
    stepCallbacks: StepEditorCallbacks,
    onAddStep: () -> Unit,
    hasCamera: Boolean,
    photoCallbacks: PhotoEditorCallbacks,
    detailsCallbacks: RecipeDetailsCallbacks,
    onScrolledToRejected: () -> Unit,
    unsavedChangesCallbacks: UnsavedChangesCallbacks,
) {
    val focusManager = LocalFocusManager.current
    val scroll = rememberScrollState()
    val places = remember { FormFieldPlaces() }
    ScrollToRejected(uiState, places, scroll, onScrolledToRejected)
    Column(
        Modifier
            .fillMaxSize()
            .padding(padding)
            // Tapping outside a field closes the keyboard: iOS's number pad has no Return key.
            .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }
            .imePadding(),
    ) {
        SaveProblem(uiState)
        CompositionLocalProvider(LocalFormFieldPlaces provides places) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scroll)
                    .onPlaced { places.content = it }
                    .padding(MaterialTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
            ) {
                FormFields(
                    uiState, onTitleChange, onServingsChange, onLanguageChange,
                    ingredientCallbacks, onAddIngredient, onDietaryLabelClick, stepCallbacks, onAddStep, hasCamera, photoCallbacks,
                    detailsCallbacks, unsavedChangesCallbacks,
                )
            }
        }
    }
}

/** Scrolls to the first field the server rejected, once for each failed save ([RecipeFormUiState.scrollToRejected]). */
@Composable
private fun ScrollToRejected(uiState: RecipeFormUiState, places: FormFieldPlaces, scroll: ScrollState, onScrolled: () -> Unit) {
    val margin = with(LocalDensity.current) { MaterialTheme.spacing.medium.roundToPx() }
    LaunchedEffect(uiState.scrollToRejected) {
        if (!uiState.scrollToRejected) return@LaunchedEffect
        try {
            // The errors, and the details section if it just opened, are in place a frame later.
            withFrameNanos { }
            places.scrollToFirst(uiState.serverErrors.keys, scroll, margin)
        } finally {
            // Also when the cook scrolls meanwhile, which ends this one.
            onScrolled()
        }
    }
}

@Composable
private fun FormFields(
    uiState: RecipeFormUiState,
    onTitleChange: (String) -> Unit,
    onServingsChange: (String) -> Unit,
    onLanguageChange: (tag: String) -> Unit,
    ingredientCallbacks: IngredientEditorCallbacks,
    onAddIngredient: () -> Unit,
    onDietaryLabelClick: (code: String) -> Unit,
    stepCallbacks: StepEditorCallbacks,
    onAddStep: () -> Unit,
    hasCamera: Boolean,
    photoCallbacks: PhotoEditorCallbacks,
    detailsCallbacks: RecipeDetailsCallbacks,
    unsavedChangesCallbacks: UnsavedChangesCallbacks,
) {
    if (uiState.restored) RestoredNote(unsavedChangesCallbacks)
    val missing = uiState.missing
    FormTextField(
        value = uiState.title,
        onValueChange = onTitleChange,
        label = Res.string.new_recipe_field_title,
        modifier = Modifier.formField(FormField.Title),
        serverError = uiState.serverErrors[FormField.Title]?.text(),
        hint = Res.string.new_recipe_required.takeIf { MissingField.Title in missing },
        capitalization = KeyboardCapitalization.Words,
    )
    FormTextField(
        value = uiState.servings,
        onValueChange = onServingsChange,
        label = Res.string.new_recipe_field_servings,
        modifier = Modifier.formField(FormField.Servings),
        serverError = uiState.serverErrors[FormField.Servings]?.text(),
        hint = when {
            MissingField.Servings in missing -> Res.string.new_recipe_required
            MissingField.ServingsNotANumber in missing -> Res.string.new_recipe_servings_not_a_number
            else -> null
        },
        keyboardType = KeyboardType.Number,
    )
    Column(Modifier.formField(FormField.Language), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        LanguageField(
            selected = uiState.language,
            languages = uiState.languages,
            onSelect = onLanguageChange,
        )
        uiState.serverErrors[FormField.Language]?.let { ErrorText(it.text()) }
    }

    SectionHeading(Res.string.recipe_ingredients_heading)
    uiState.serverErrors[FormField.Ingredients]?.let { ErrorText(it.text(), Modifier.formField(FormField.Ingredients)) }
    IngredientEditor(
        ingredients = uiState.ingredients,
        serverErrors = uiState.serverErrors,
        showRequired = MissingField.Ingredient in missing,
        callbacks = ingredientCallbacks,
        languageTag = uiState.languageTag,
        linkedTitles = remember(uiState.recipes) { uiState.recipes.orEmpty().associate { it.id to it.title } },
        thousandsMark = uiState.thousandsMark,
    )
    AddRowButton(Res.string.new_recipe_add_ingredient, onAddIngredient)

    SectionHeading(Res.string.new_recipe_labels_heading)
    Column(Modifier.formField(FormField.DietaryLabels), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        DietaryLabelEditor(uiState.dietaryLabels, uiState.currentLabelConflicts, onDietaryLabelClick)
        uiState.serverErrors[FormField.DietaryLabels]?.let { ErrorText(it.text()) }
    }

    SectionHeading(Res.string.recipe_steps_heading)
    uiState.serverErrors[FormField.Steps]?.let { ErrorText(it.text(), Modifier.formField(FormField.Steps)) }
    StepEditor(
        steps = uiState.steps,
        serverErrors = uiState.serverErrors,
        splitOffer = uiState.splitOffer,
        showRequired = MissingField.Step in missing,
        callbacks = stepCallbacks,
    )
    AddRowButton(Res.string.new_recipe_add_step, onAddStep)

    PhotosHeading(photosLeft = uiState.photosLeft && !uiState.saving)
    PhotoEditor(uiState, hasCamera, photoCallbacks)

    RecipeDetailsSection(
        details = uiState.details,
        languageTag = uiState.languageTag,
        expanded = uiState.detailsExpanded,
        tagSuggestions = uiState.tagSuggestions,
        serverErrors = uiState.serverErrors,
        callbacks = detailsCallbacks,
    )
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

/**
 * Why saving failed when it wasn't one field: offline, signed out, or fields
 * the form doesn't show. It sits between the top bar and the form, so it's in
 * sight wherever the form is scrolled to (RC-127). Very long text scrolls by
 * itself and leaves part of the form in view.
 */
@Composable
private fun SaveProblem(uiState: RecipeFormUiState) {
    val message = when (val error = uiState.error) {
        null -> null
        DataError.Network -> stringResource(Res.string.new_recipe_error_network)
        DataError.Unauthorized -> stringResource(Res.string.new_recipe_error_signed_out)
        DataError.TooManyRequests -> stringResource(Res.string.error_too_many_requests)
        is DataError.Rejected -> error.message
        else -> stringResource(Res.string.new_recipe_error_failed)
    }
    val messages = listOfNotNull(message) + uiState.otherErrors.map { it.text() }
    if (messages.isEmpty()) return
    Surface(
        Modifier.fillMaxWidth().layout { measurable, constraints ->
            val most = (constraints.maxHeight * SAVE_PROBLEM_MOST_HEIGHT).toInt()
            val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = most))
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        },
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
        ) {
            messages.forEach {
                Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** How much of the space under the top bar [SaveProblem] may take. */
private const val SAVE_PROBLEM_MOST_HEIGHT = 0.75f

@Composable
internal fun ErrorText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
internal fun SectionHeading(text: StringResource) {
    Text(
        stringResource(text),
        // Room below too: at 200% text the next field's label sticks out above the field.
        modifier = Modifier
            .padding(top = MaterialTheme.spacing.medium, bottom = MaterialTheme.spacing.small)
            .semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
internal fun AddRowButton(text: StringResource, onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(onClick = onClick, enabled = enabled) {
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
    modifier: Modifier = Modifier,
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
        modifier = modifier.fillMaxWidth(),
    )
}
