package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.intl.Locale
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.rayzordragon.recipecatalog.platform.rememberPhotoPicker
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import kotlinx.serialization.modules.subclass
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The recipe list, where the app starts. */
@Serializable
data object RecipeList : NavKey

/**
 * One recipe: its latest version, or [version] when that's set (RC-120).
 * Carries the id, never the recipe, so it survives process death (ADR 5).
 */
@Serializable
data class RecipeDetail(val recipeId: String, val version: Int? = null) : NavKey

/** The new recipe form (RC-45). */
@Serializable
data object NewRecipe : NavKey

/** The form for editing a recipe the user owns (RC-46). */
@Serializable
data class EditRecipe(val recipeId: String) : NavKey

/** Registers this feature's keys so the back stack can be saved on every platform. */
fun PolymorphicModuleBuilder<NavKey>.recipesNavKeys() {
    subclass(RecipeList::class)
    subclass(RecipeDetail::class)
    subclass(NewRecipe::class)
    subclass(EditRecipe::class)
}

/**
 * This feature's destinations. Moving within the feature or out of it is
 * reported through the callbacks; the app root changes the back stack (ADR 5).
 */
fun EntryProviderScope<NavKey>.recipesEntries(
    onOpenRecipe: (recipeId: String) -> Unit,
    onOpenVersion: (recipeId: String, version: Int) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewRecipe: () -> Unit,
    onRecipeCreated: (recipeId: String) -> Unit,
    onEditRecipe: (recipeId: String) -> Unit,
    onRecipeDeleted: (recipeId: String) -> Unit,
    onBack: () -> Unit,
) {
    entry<RecipeList> { RecipeListRoute(onOpenRecipe, onOpenAccount, onOpenSettings, onNewRecipe, onEditRecipe) }
    entry<RecipeDetail> { key -> RecipeDetailRoute(key.recipeId, key.version, onOpenRecipe, onOpenVersion, onEditRecipe, onOpenAccount, onRecipeDeleted, onBack) }
    entry<NewRecipe> { RecipeFormRoute(recipeId = null, onSaved = onRecipeCreated, onBack = onBack) }
    // After an edit, Back returns to the recipe, which reloads itself.
    entry<EditRecipe> { key -> RecipeFormRoute(key.recipeId, onSaved = { onBack() }, onBack = onBack) }
}

/** Koin bindings for this feature's ViewModels (ADR 4). */
val recipesModule = module {
    // Not viewModelOf: it would ask Koin for the clock instead of using the default.
    viewModel { RecipeListViewModel(get(), get(), get()) }
    // The recipe id and version come from the destination: no version for the latest.
    viewModel { (recipeId: String, version: Int?) -> RecipeDetailViewModel(recipeId, version, get(), get(), get(), get(), get(), get()) }
    // The recipe id comes from the destination: null for a new recipe.
    viewModel { (recipeId: String?) -> RecipeFormViewModel(recipeId, get(), get(), get(), get(), get(), get()) }
}

/** Connects the list screen to its ViewModel. */
@Composable
fun RecipeListRoute(
    onOpenRecipe: (recipeId: String) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewRecipe: () -> Unit,
    onEditRecipe: (recipeId: String) -> Unit,
) {
    val viewModel = koinViewModel<RecipeListViewModel>()
    // Runs when the app comes back to the front and when another screen closes (RC-132).
    LifecycleResumeEffect(viewModel) {
        viewModel.reloadIfStale()
        onPauseOrDispose {}
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RecipeListScreen(
        uiState = uiState,
        onRetry = viewModel::load,
        onRecipeClick = { onOpenRecipe(it.id) },
        onRefresh = viewModel::refresh,
        onRefreshErrorShown = viewModel::refreshErrorShown,
        onTagClick = viewModel::selectTag,
        onLabelClick = viewModel::selectLabel,
        onClearFilter = viewModel::clearFilter,
        onAccountClick = onOpenAccount,
        onSettingsClick = onOpenSettings,
        onNewRecipeClick = onNewRecipe,
        onOpenDraft = { draft -> draft.recipeId?.let(onEditRecipe) ?: onNewRecipe() },
        onDiscardDraft = { draft -> viewModel.discardDraft(draft.recipeId) },
        onOpenOwnRecipe = onOpenRecipe,
    )
}

/**
 * Connects the detail screen to a ViewModel for [recipeId], at its latest version when [version] is null. Opening a linked
 * recipe adds it on top, so Back returns here.
 */
@Composable
fun RecipeDetailRoute(
    recipeId: String,
    version: Int?,
    onOpenRecipe: (recipeId: String) -> Unit,
    onOpenVersion: (recipeId: String, version: Int) -> Unit,
    onEditRecipe: (recipeId: String) -> Unit,
    onOpenAccount: () -> Unit,
    onDeleted: (recipeId: String) -> Unit,
    onBack: () -> Unit,
) {
    val viewModel = koinViewModel<RecipeDetailViewModel> { parametersOf(recipeId, version) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // The ViewModel outlives a change of the app's language; its language names don't.
    LaunchedEffect(Locale.current) { viewModel.refreshLanguageNames() }
    val copiedId = ((uiState as? RecipeDetailUiState.Success)?.copy as? CopyState.Copied)?.recipeId
    LaunchedEffect(copiedId) {
        copiedId?.let { id ->
            viewModel.copyOpened()
            // On top of the original, so Back returns to it.
            onOpenRecipe(id)
        }
    }
    val deleted = (uiState as? RecipeDetailUiState.Success)?.removal == RemovalState.Deleted
    LaunchedEffect(deleted) { if (deleted) onDeleted(recipeId) }
    RecipeDetailScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::load,
        onOpenRecipe = onOpenRecipe,
        onOpenVersion = onOpenVersion,
        onScale = viewModel::scaleTo,
        onEdit = { onEditRecipe(recipeId) },
        onShare = viewModel::share,
        translation = TranslationCallbacks(
            onTranslate = viewModel::translate,
            onShowOriginal = viewModel::showOriginal,
            onSignIn = onOpenAccount,
        ),
        copy = CopyCallbacks(onCopy = viewModel::copyRecipe, onSignIn = onOpenAccount),
        onSaveLinkedCopy = viewModel::saveLinkedCopy,
        removal = RemovalCallbacks(
            onAsk = viewModel::askToDelete,
            onCancel = viewModel::cancelDelete,
            onDelete = viewModel::delete,
            onKeep = viewModel::keep,
        ),
    )
}

/**
 * Connects the recipe form to its ViewModel: a new recipe when [recipeId] is
 * null, otherwise an edit of that recipe (RC-46). Once saved, reports the
 * recipe's id through [onSaved]. Back, by the button or the system's gesture,
 * goes through the ViewModel, which asks first when there are changes (RC-53).
 */
@Composable
fun RecipeFormRoute(recipeId: String?, onSaved: (recipeId: String) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<RecipeFormViewModel> { parametersOf(recipeId) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // The ViewModel outlives a change of the app's language; its language names don't.
    LaunchedEffect(Locale.current) { viewModel.refreshLanguageNames() }
    LaunchedEffect(uiState.savedRecipeId) {
        uiState.savedRecipeId?.let { id ->
            viewModel.savedRecipeOpened()
            onSaved(id)
        }
    }
    LaunchedEffect(uiState.left) {
        if (uiState.left) {
            viewModel.leftForm()
            onBack()
        }
    }
    // Only while there are changes: otherwise the back stack handles it as usual.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = uiState.hasChanges,
        onBackCompleted = viewModel::back,
    )
    val photoPicker = rememberPhotoPicker(
        maxPhotos = uiState.photoRoom,
        onPhotos = viewModel::addPhotos,
        onCameraBlocked = viewModel::cameraBlocked,
    )
    RecipeFormScreen(
        uiState = uiState,
        onBack = viewModel::back,
        onTitleChange = viewModel::setTitle,
        onServingsChange = viewModel::setServings,
        onLanguageChange = viewModel::setLanguage,
        ingredientCallbacks = remember(viewModel) {
            IngredientEditorCallbacks(
                onNameChange = viewModel::setIngredientName,
                onQuantityChange = viewModel::setIngredientQuantity,
                onUnitChange = viewModel::setIngredientUnit,
                onNoteChange = viewModel::setIngredientNote,
                onLink = viewModel::openLinkPicker,
                onUnlink = viewModel::unlinkIngredient,
                onKeepVersion = viewModel::keepIngredientVersion,
                onAllergenClick = viewModel::toggleIngredientAllergen,
                onRemove = viewModel::removeIngredient,
                onMove = viewModel::moveIngredient,
            )
        },
        onAddIngredient = viewModel::addIngredient,
        onDietaryLabelClick = viewModel::toggleDietaryLabel,
        linkPickerCallbacks = remember(viewModel) {
            LinkPickerCallbacks(
                onPick = viewModel::linkIngredient,
                onDismiss = viewModel::closeLinkPicker,
                onRetry = viewModel::loadRecipes,
            )
        },
        stepCallbacks = remember(viewModel) {
            StepEditorCallbacks(
                onTextChange = viewModel::setStep,
                onRemove = viewModel::removeStep,
                onMove = viewModel::moveStep,
                onSplit = viewModel::splitStep,
                onKeepAsOne = viewModel::keepStepAsOne,
            )
        },
        onAddStep = viewModel::addStep,
        hasCamera = photoPicker.hasCamera,
        photoCallbacks = PhotoEditorCallbacks(
            onChoose = photoPicker::choosePhotos,
            onTake = photoPicker::takePhoto,
            onTextChange = viewModel::setPhotoText,
            onRemove = viewModel::removePhoto,
            onMove = viewModel::movePhoto,
            onMakeCover = viewModel::makeCover,
            onRetry = viewModel::retryPhoto,
        ),
        detailsCallbacks = remember(viewModel) {
            RecipeDetailsCallbacks(
                onToggle = viewModel::toggleDetails,
                onNotesChange = viewModel::setNotes,
                onYieldChange = viewModel::setYield,
                onOtherYieldFormChange = viewModel::setOtherYieldForm,
                onTimeChange = viewModel::setTime,
                onEquipmentChange = viewModel::setEquipment,
                onAddEquipment = viewModel::addEquipment,
                onRemoveEquipment = viewModel::removeEquipment,
                onSourceNameChange = viewModel::setSourceName,
                onSourceAuthorChange = viewModel::setSourceAuthor,
                onSourceUrlChange = viewModel::setSourceUrl,
                onTagInputChange = viewModel::setTagInput,
                onAddTag = viewModel::addTag,
                onRemoveTag = viewModel::removeTag,
            )
        },
        onSave = viewModel::save,
        onRetryLoad = viewModel::load,
        onKeepMyChanges = viewModel::keepMyChanges,
        onLoadSavedVersion = viewModel::loadSavedVersion,
        onDismissConflict = viewModel::dismissConflict,
        onSaveDespiteLabels = viewModel::saveDespiteLabels,
        onDismissLabelConflicts = viewModel::dismissLabelConflicts,
        onScrolledToRejected = viewModel::scrolledToRejected,
        unsavedChangesCallbacks = remember(viewModel) {
            UnsavedChangesCallbacks(
                onSaveAndLeave = viewModel::saveAndLeave,
                onDiscard = viewModel::discard,
                onKeepEditing = viewModel::keepEditing,
                onStartOver = viewModel::startOver,
                onDismissRestored = viewModel::dismissRestored,
            )
        },
    )
}
