package io.github.rayzordragon.recipecatalog.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.LabelConflict
import io.github.rayzordragon.recipecatalog.MAX_ALT_TEXT_LENGTH
import io.github.rayzordragon.recipecatalog.MAX_RECIPE_IMAGES
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.containedAllergens
import io.github.rayzordragon.recipecatalog.inLabelOrder
import io.github.rayzordragon.recipecatalog.labelConflicts
import io.github.rayzordragon.recipecatalog.normalizeTag
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.DraftPhotoStore
import io.github.rayzordragon.recipecatalog.data.DraftRepository
import io.github.rayzordragon.recipecatalog.data.RecipeDraft
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.platform.LanguageNames
import io.github.rayzordragon.recipecatalog.platform.NumberFormat
import io.github.rayzordragon.recipecatalog.platform.PickedPhoto
import io.github.rayzordragon.recipecatalog.platform.label
import io.github.rayzordragon.recipecatalog.platform.newRecipeLanguage
import io.github.rayzordragon.recipecatalog.platform.recipeLanguages
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid

/** A required part of the form that isn't filled in yet, or is filled in wrong (RC-45 AC2). */
enum class MissingField { Title, Servings, ServingsNotANumber, Ingredient, Step }

/**
 * What the recipe form shows, for a new recipe (RC-45) or an edit (RC-46). Each ingredient row has a name,
 * amount, unit and note (RC-47); steps are rows of text that can be moved,
 * removed, and split after a multi-line paste (RC-48). The optional details
 * (notes, source, yield, equipment, times, tags; RC-49) sit in a section that
 * starts closed unless the recipe has some. Blank rows are left
 * out when saving. Errors the server
 * returned sit next to their field until that field is changed; anything the
 * user typed stays.
 *
 * @param language the recipe's language by name, or null when the phone has no name for it.
 * @param languages the languages to pick from, by name.
 * @param serverErrors what the server says is wrong with each field it rejected; the screen puts it into words.
 * @param otherErrors the same, for fields the form doesn't show.
 * @param error why saving failed, when it wasn't the fields (offline, signed out).
 * @param scrollToRejected set when the server rejected fields the form shows (RC-127): the
 *   screen scrolls to the first of them, then calls [RecipeFormViewModel.scrolledToRejected].
 * @param editing true when changing a stored recipe, false for a new one.
 * @param loading true while an edit loads the recipe to fill the form with.
 * @param loadError why that failed; the screen offers a retry.
 * @param conflict set when the recipe was saved somewhere else since the edit
 *   started: the stored recipe. The screen asks whether to keep these changes
 *   ([RecipeFormViewModel.keepMyChanges]) or load that one
 *   ([RecipeFormViewModel.loadSavedVersion]).
 * @param splitOffer the [StepDraft.key] of the step a multi-line paste went
 *   into: the screen offers to split it into one step per line
 *   ([RecipeFormViewModel.splitStep]) or keep it as one
 *   ([RecipeFormViewModel.keepStepAsOne]). Editing that step drops the offer.
 * @param dietaryLabels the codes of the recipe's dietary labels (RC-52), in the list's order.
 * @param details the optional details as typed (RC-49).
 * @param detailsExpanded true when the details section is open.
 * @param knownTags the tags already on recipes, to suggest while typing a tag;
 *   empty when they couldn't be loaded.
 * @param recipeId the recipe being edited, or null for one that isn't stored yet.
 * @param recipes every recipe, to pick the one an ingredient is made from and
 *   to name linked ones (RC-121); null until they've loaded.
 * @param recipesError why they couldn't load; the picker offers a retry.
 * @param linkingKey the [IngredientDraft.key] of the row whose recipe is being
 *   picked: the screen shows the picker ([RecipeFormViewModel.linkIngredient],
 *   [RecipeFormViewModel.closeLinkPicker]). Null when it's closed.
 * @param labelConflicts set when saving a recipe whose ingredients contradict
 *   its dietary labels (RC-31): the screen warns, and offers to save it anyway
 *   ([RecipeFormViewModel.saveDespiteLabels]) or keep editing
 *   ([RecipeFormViewModel.dismissLabelConflicts]).
 * @param savedRecipeId set once the recipe is saved: the screen opens it (new)
 *   or goes back to it (edit), then calls [RecipeFormViewModel.savedRecipeOpened].
 * @param baseline the form's content when it was opened or last loaded, to
 *   tell whether anything changed ([hasChanges]); null until an edit has loaded.
 * @param leaving true while the screen asks whether to save, discard or keep
 *   editing the changes before leaving (RC-53 AC1).
 * @param left set when the form should close: the screen goes back, then
 *   calls [RecipeFormViewModel.leftForm].
 * @param restored true when the form opened with unsaved changes kept from
 *   last time (RC-53 AC2): the screen says so and offers to start over.
 * @param photos the photo rows (RC-50), the cover first.
 * @param photoUploads how far the uploads are, by [PhotoDraft.key].
 * @param preparingPhotos how many picked photos are still being read.
 * @param photoProblem why the last photo couldn't be added.
 * @param photosLeft true after a save that stored the recipe but not all of
 *   its photos: the screen says so, and each failed row offers to try again
 *   ([RecipeFormViewModel.retryPhoto]).
 * @param thousandsMark the phone's mark between thousands, to read typed
 *   amounts with ([parseQuantity], RC-123).
 */
data class RecipeFormUiState(
    val title: String = "",
    val servings: String = "",
    val languageTag: String = Recipe.DEFAULT_LANGUAGE,
    val language: LanguageLabel? = null,
    val languages: List<LanguageLabel> = emptyList(),
    val ingredients: List<IngredientDraft> = listOf(IngredientDraft(key = 0)),
    val steps: List<StepDraft> = listOf(StepDraft(key = 0)),
    val splitOffer: Long? = null,
    val dietaryLabels: List<String> = emptyList(),
    val details: RecipeDetailsDraft = RecipeDetailsDraft(),
    val detailsExpanded: Boolean = false,
    val knownTags: List<String> = emptyList(),
    val recipeId: String? = null,
    val recipes: List<Recipe>? = null,
    val recipesError: DataError? = null,
    val linkingKey: Long? = null,
    val serverErrors: Map<FormField, FieldError> = emptyMap(),
    val otherErrors: List<FieldError> = emptyList(),
    val scrollToRejected: Boolean = false,
    val saving: Boolean = false,
    val error: DataError? = null,
    val editing: Boolean = false,
    val loading: Boolean = false,
    val loadError: DataError? = null,
    val conflict: Recipe? = null,
    val labelConflicts: List<LabelConflict> = emptyList(),
    val savedRecipeId: String? = null,
    val baseline: FormContent? = null,
    val leaving: Boolean = false,
    val left: Boolean = false,
    val restored: Boolean = false,
    val photos: List<PhotoDraft> = emptyList(),
    val photoUploads: Map<Long, PhotoUpload> = emptyMap(),
    val preparingPhotos: Int = 0,
    val photoProblem: PhotoProblem? = null,
    val photosLeft: Boolean = false,
    val thousandsMark: Char? = null,
) {
    /** The form as typed, to keep on the device until it's saved. */
    val draft: RecipeFormDraft
        get() = RecipeFormDraft(title, servings, languageTag, ingredients, steps, details, photos = photos, dietaryLabels = dietaryLabels)

    /** True when something was changed since the form opened or loaded. */
    val hasChanges: Boolean
        get() = baseline != null && draft.content != baseline

    /** True when the photos are the only thing that changed: then the recipe itself needs no save. */
    internal val onlyPhotosChanged: Boolean
        get() = hasChanges && draft.content.copy(photos = emptyList()) == baseline?.copy(photos = emptyList())

    /** How many more photos the recipe can have. */
    val photoRoom: Int
        get() = (MAX_RECIPE_IMAGES - photos.size - preparingPhotos).coerceAtLeast(0)

    /** The rows that are saved: all but the blank ones. */
    internal val sentIngredients: List<IngredientDraft> get() = ingredients.filterNot { it.isBlank }
    internal val sentSteps: List<StepDraft> get() = steps.filterNot { it.text.isBlank() }

    /**
     * The dietary labels the ingredients contradict right now (RC-52): the form
     * warns about them while typing, which doesn't stop the recipe from saving.
     */
    val currentLabelConflicts: List<LabelConflict>
        get() = Recipe(
            id = "",
            title = "",
            ingredients = sentIngredients.map { Ingredient(it.name, allergens = it.allergens, linkedAllergens = it.linkedAllergens) },
            dietaryLabels = dietaryLabels,
        ).labelConflicts()

    /** What still needs filling in before Save is allowed. */
    val missing: Set<MissingField>
        get() = buildSet {
            if (title.isBlank()) add(MissingField.Title)
            val count = servings.trim()
            when {
                count.isEmpty() -> add(MissingField.Servings)
                count.toIntOrNull()?.takeIf { it >= 1 } == null -> add(MissingField.ServingsNotANumber)
            }
            if (ingredients.all { it.isBlank }) add(MissingField.Ingredient)
            if (steps.all { it.text.isBlank() }) add(MissingField.Step)
        }

    /** Existing tags that match the tag being typed (RC-49 AC3). */
    val tagSuggestions: List<String>
        get() = suggestTags(details.tagInput, knownTags, details.tags)

    val canSave: Boolean
        get() = missing.isEmpty() && ingredients.all { it.problem(thousandsMark) == null } && details.problems.isEmpty() &&
            !saving && !loading && loadError == null && preparingPhotos == 0
}

/** The fields of an ingredient row. */
enum class IngredientPart { Name, Quantity, Unit, Note, Link, Allergens }

/** A place on the form where a server error can show. */
sealed interface FormField {
    data object Title : FormField
    data object Servings : FormField
    data object Language : FormField
    data object Ingredients : FormField
    data object DietaryLabels : FormField
    data object Steps : FormField

    /** One field of the ingredient row with this [IngredientDraft.key]. */
    data class Ingredient(val key: Long, val part: IngredientPart) : FormField

    /** The step row with this [StepDraft.key]. */
    data class Step(val key: Long) : FormField

    // The optional details (RC-49).
    data object Notes : FormField
    data object Source : FormField
    data object SourceUrl : FormField
    data object Yield : FormField
    data object Tags : FormField
    data class Time(val kind: TimeKind) : FormField

    /** The equipment row with this [EquipmentDraft.key]. */
    data class Equipment(val key: Long) : FormField
}

/** The details section's fields: a server error on one of them opens the section. */
private fun FormField.isDetail(): Boolean = when (this) {
    FormField.Notes, FormField.Source, FormField.SourceUrl, FormField.Yield, FormField.Tags -> true
    is FormField.Time, is FormField.Equipment -> true
    else -> false
}

/**
 * Runs the recipe form. With no [recipeId] it adds a new recipe (RC-45); the
 * language starts as the app's language when it's offered (RC-108). With one
 * it edits that recipe (RC-46): it loads it, fills the form, and saves over it,
 * keeping what the form doesn't show (related recipes, …) as stored. All
 * recipes are loaded too, to suggest their tags (RC-49) and to link
 * ingredients to them (RC-121). [save]
 * sends the recipe; on success [RecipeFormUiState.savedRecipeId] says which
 * recipe was saved.
 *
 * Unsaved changes are kept on the device in [drafts] as they're typed, for
 * the signed-in user (RC-53). Opening the form again brings them back, and
 * saving or discarding removes them. An edit's draft keeps the recipe it
 * started from, so it comes back offline and its save still notices changes
 * made elsewhere meanwhile.
 *
 * Every save carries the form's [SaveKey] (RC-126), so saving again after a
 * timeout goes over what the server stored after all, instead of adding a
 * second recipe or conflicting with this form's own edit.
 *
 * Photos (RC-50) are kept on the device in [photoStore] until they're uploaded,
 * after the recipe is saved: a new one has nowhere to put them before. A photo
 * that fails leaves the form open, now as an edit of the saved recipe, to try
 * again. Their order, descriptions and removals are sent last.
 */
class RecipeFormViewModel(
    private val recipeId: String?,
    private val repository: RecipeRepository,
    private val languageNames: LanguageNames,
    private val drafts: DraftRepository,
    authService: AuthService,
    private val numbers: NumberFormat,
    private val photoStore: DraftPhotoStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        freshForm().let { if (recipeId == null) it.copy(baseline = it.draft.content) else it.copy(loading = true) },
    )
    val uiState: StateFlow<RecipeFormUiState> = _uiState.asStateFlow()

    /** Whose drafts these are; no drafts are kept while signed out. */
    private val userId = authService.currentUser()?.id

    /** True once the form was saved or its changes discarded: its draft goes and stays gone. */
    private val closed = MutableStateFlow(false)

    /** The [IngredientDraft.key] for the next new ingredient row; row 0 has key 0. */
    private var nextKey = 1L

    /** The [StepDraft.key] for the next new step row; row 0 has key 0. */
    private var nextStepKey = 1L

    /** The [EquipmentDraft.key] for the next new equipment row; row 0 has key 0. */
    private var nextEquipmentKey = 1L

    /** The [PhotoDraft.key] for the next new photo row. */
    private var nextPhotoKey = 0L

    /**
     * When editing, the stored recipe the form started from: its version goes
     * with the save, and the fields the form doesn't show are saved as they are.
     * A new recipe has one once it's saved but its photos aren't. Its images
     * are the ones this form knows of, so that only those can be removed.
     */
    private var stored: Recipe? = null

    /** The recipe the draft on the device is for. [recipeId], until a new recipe is saved without all its photos. */
    private val draftRecipeId = MutableStateFlow(recipeId)

    /** Lets the draft be written by one at a time, each with the form as it is by then. */
    private val draftWrites = Mutex()

    /** Done once the draft from last time, if any, is back in the form. */
    private val opened = CompletableDeferred<Unit>()

    /** This form's key, with the attempts made so far; [save] sends the next one. Kept with the draft. */
    private val saveKey = MutableStateFlow(newSaveKey())

    init {
        viewModelScope.launch {
            openForm()
            opened.complete(Unit)
            keepDraft()
        }
        loadRecipes()
    }

    /** An empty form, with the language picker filled in. */
    private fun freshForm(): RecipeFormUiState = languageNames.newRecipeLanguage().let { tag ->
        RecipeFormUiState(
            languageTag = tag,
            language = languageNames.label(tag),
            languages = languageNames.recipeLanguages(),
            editing = recipeId != null,
            recipeId = recipeId,
            thousandsMark = numbers.thousandsMark,
        )
    }

    /**
     * Brings back the draft from last time, if there is one; otherwise an edit
     * loads its recipe. A new recipe's draft is only brought back while
     * nothing has been typed yet.
     */
    private suspend fun openForm() {
        val draft = userId?.let { drafts.draft(it, recipeId) }?.content?.let(RecipeFormDraft::decode)
        val base = draft?.base
        when {
            draft != null && recipeId == null -> if (!_uiState.value.hasChanges) restore(draft)
            draft != null && base != null -> {
                fill(base)
                restore(draft)
            }
            recipeId != null -> load()
        }
    }

    /** Puts [draft]'s fields in the form, keeping the baseline so they count as changes. */
    private suspend fun restore(draft: RecipeFormDraft) {
        // A photo's file can be gone, such as after moving to a new phone.
        val photos = draft.photos?.filter { it.imageId != null || (it.file != null && photoStore.exists(it.file)) }
        if (photos != null) nextPhotoKey = (photos.maxOfOrNull { it.key } ?: -1) + 1
        nextKey = (draft.ingredients.maxOfOrNull { it.key } ?: 0) + 1
        nextStepKey = (draft.steps.maxOfOrNull { it.key } ?: 0) + 1
        nextEquipmentKey = (draft.details.equipment.maxOfOrNull { it.key } ?: 0) + 1
        draft.saveKey?.let { saveKey.value = it }
        _uiState.update {
            val restored = it.copy(
                title = draft.title,
                servings = draft.servings,
                languageTag = draft.languageTag,
                language = languageNames.label(draft.languageTag),
                ingredients = draft.ingredients.ifEmpty { listOf(IngredientDraft(nextKey++)) },
                steps = draft.steps.ifEmpty { listOf(StepDraft(nextStepKey++)) },
                dietaryLabels = draft.dietaryLabels ?: it.dietaryLabels,
                details = draft.details,
                detailsExpanded = it.detailsExpanded || !draft.details.isEmpty,
                photos = photos ?: it.photos,
            )
            restored.copy(restored = restored.hasChanges)
        }
    }

    /**
     * Keeps the draft on the device in step with the form, for as long as the
     * view model lives: written while there are changes, removed when there
     * are none or the form was saved or discarded.
     */
    private suspend fun keepDraft() {
        val user = userId ?: return
        combine(_uiState, closed, saveKey, draftRecipeId) { _, _, _, _ -> draftAction() }.distinctUntilChanged().collectLatest {
            // Asks again once it's this one's turn: a save may have moved the draft to another recipe meanwhile.
            draftWrites.withLock {
                when (val action = draftAction()) {
                    DraftAction.Wait -> Unit
                    is DraftAction.Remove -> drafts.deleteDraft(user, action.recipeId)
                    is DraftAction.Keep -> drafts.saveDraft(user, action.draft)
                }
            }
        }
    }

    /** What the form as it is now needs done with its draft. */
    private fun draftAction(): DraftAction {
        val state = _uiState.value
        val id = draftRecipeId.value
        return when {
            closed.value -> DraftAction.Remove(id)
            state.baseline == null || state.loading -> DraftAction.Wait
            state.hasChanges -> DraftAction.Keep(state.toDraft(id, saveKey.value))
            else -> DraftAction.Remove(id)
        }
    }

    private fun RecipeFormUiState.toDraft(recipeId: String?, key: SaveKey) = RecipeDraft(
        recipeId = recipeId,
        title = title.trim(),
        content = draft.copy(base = stored, saveKey = key).encode(),
        photos = photos.mapNotNull { it.file },
    )

    /** Stops keeping a draft and removes the one kept so far. */
    private suspend fun closeDraft() {
        closed.value = true
        val user = userId ?: return
        draftWrites.withLock { drafts.deleteDraft(user, draftRecipeId.value) }
    }

    /**
     * Loads every recipe, for tag suggestions and for the picker of linked
     * recipes; also the picker's retry. Without them the rest of the form
     * works the same. Ones loaded before stay if loading again fails.
     */
    fun loadRecipes() {
        _uiState.update { it.copy(recipesError = null) }
        viewModelScope.launch {
            try {
                val recipes = repository.getRecipes()
                val tags = recipes.flatMap { it.tags }.distinct().sorted()
                _uiState.update { it.copy(recipes = recipes, recipesError = null, knownTags = tags) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                _uiState.update { it.copy(recipesError = e.error) }
            }
        }
    }

    /** Loads the recipe to edit and fills the form with it; also the retry after a failed load. */
    fun load() {
        val id = recipeId ?: return
        _uiState.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            try {
                fill(repository.getRecipe(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                _uiState.update { it.copy(loading = false, loadError = e.error) }
            }
        }
    }

    /** Puts [recipe] in the form, replacing whatever was typed; that's now the unchanged form. */
    private fun fill(recipe: Recipe) {
        stored = recipe
        val ingredients = recipe.ingredients.mapIndexed { index, ingredient -> IngredientDraft.from(index.toLong(), ingredient, numbers) }
        nextKey = ingredients.size.toLong().coerceAtLeast(1)
        val steps = recipe.steps.mapIndexed { index, text -> StepDraft(index.toLong(), text) }
        nextStepKey = steps.size.toLong().coerceAtLeast(1)
        val details = RecipeDetailsDraft.from(recipe)
        nextEquipmentKey = details.equipment.size.toLong().coerceAtLeast(1)
        val photos = recipe.images.toDrafts()
        nextPhotoKey = photos.size.toLong()
        _uiState.update {
            val filled = it.copy(
                title = recipe.title,
                servings = recipe.servings?.toString().orEmpty(),
                languageTag = recipe.language,
                language = languageNames.label(recipe.language),
                ingredients = ingredients.ifEmpty { listOf(IngredientDraft(0)) },
                steps = steps.ifEmpty { listOf(StepDraft(0)) },
                splitOffer = null,
                dietaryLabels = recipe.dietaryLabels,
                details = details,
                detailsExpanded = !details.isEmpty,
                serverErrors = emptyMap(),
                otherErrors = emptyList(),
                scrollToRejected = false,
                error = null,
                loading = false,
                loadError = null,
                conflict = null,
                restored = false,
                photos = photos,
                photoUploads = emptyMap(),
                photoProblem = null,
                photosLeft = false,
            )
            filled.copy(baseline = filled.draft.content)
        }
    }

    fun setTitle(title: String) = edit(FormField.Title) { copy(title = title) }

    fun setServings(servings: String) = edit(FormField.Servings) { copy(servings = servings) }

    /** Names the languages again, after the app's language changed while the form was open (RC-66). */
    fun refreshLanguageNames() = _uiState.update {
        it.copy(language = languageNames.label(it.languageTag), languages = languageNames.recipeLanguages())
    }

    /** [tag] is the picked language's code, from the language picker. */
    fun setLanguage(tag: String) = edit(FormField.Language) {
        copy(languageTag = tag, language = languageNames.label(tag))
    }

    fun setIngredientName(key: Long, name: String) = editIngredient(key, IngredientPart.Name) { copy(name = name) }

    /** [quantity] as typed: "1 1/2", "1.5" or "½". */
    fun setIngredientQuantity(key: Long, quantity: String) =
        editIngredient(key, IngredientPart.Quantity) { copy(quantity = quantity) }

    /** [unit] is an [io.github.rayzordragon.recipecatalog.IngredientUnit.code], or null for none. */
    fun setIngredientUnit(key: Long, unit: String?) = editIngredient(key, IngredientPart.Unit) { copy(unit = unit) }

    fun setIngredientNote(key: Long, note: String) = editIngredient(key, IngredientPart.Note) { copy(note = note) }

    /** Flags the row with an allergen, an [io.github.rayzordragon.recipecatalog.Allergen.code], or takes the flag off (RC-52). */
    fun toggleIngredientAllergen(key: Long, code: String) =
        editIngredient(key, IngredientPart.Allergens) { withAllergenToggled(code) }

    /** Gives the recipe a dietary label, a [io.github.rayzordragon.recipecatalog.DietaryLabel.code], or takes it off (RC-52). */
    fun toggleDietaryLabel(code: String) = edit(FormField.DietaryLabels) {
        copy(dietaryLabels = (if (code in dietaryLabels) dietaryLabels - code else dietaryLabels + code).inLabelOrder())
    }

    /** Opens the picker for the recipe this row is made from (RC-121), and loads the recipes again: they may have changed. */
    fun openLinkPicker(key: Long) {
        _uiState.update { it.copy(linkingKey = key) }
        loadRecipes()
    }

    /** Closes the picker without picking. */
    fun closeLinkPicker() = _uiState.update { it.copy(linkingKey = null) }

    /**
     * Makes the row the picker is open for from the recipe [recipeId], and
     * closes the picker. A row without a name gets the recipe's title. Does
     * nothing for a recipe that would make a loop: the picker says why.
     */
    fun linkIngredient(recipeId: String) {
        val state = _uiState.value
        val key = state.linkingKey ?: return
        val recipe = state.recipes?.firstOrNull { it.id == recipeId } ?: return
        if (linkChoices(state.recipes, state.recipeId).none { it.id == recipeId && !it.makesLoop }) return
        closeLinkPicker()
        edit(FormField.Ingredient(key, IngredientPart.Link), FormField.Ingredient(key, IngredientPart.Name), FormField.Ingredients) {
            copy(
                ingredients = ingredients.map {
                    if (it.key != key) {
                        it
                    } else {
                        // Its allergens too, so that saving warns about labels they contradict.
                        it.linkedTo(recipe.id, recipe.containedAllergens()).copy(name = it.name.ifBlank { recipe.title })
                    }
                },
            )
        }
    }

    /** Makes the row a plain ingredient again; its name, amount and note stay. */
    fun unlinkIngredient(key: Long) = editIngredient(key, IngredientPart.Link) { linkedTo(null, emptyList()) }

    /**
     * Makes the row's link stay on a version of its recipe, or follow the
     * latest again (RC-120). The version is the latest one when the recipe is
     * saved, which [storeRecipe] looks up.
     */
    fun keepIngredientVersion(key: Long, keep: Boolean) {
        val recipes = _uiState.value.recipes.orEmpty()
        editIngredient(key, IngredientPart.Link) {
            // Either way it's the latest version from here on, so its allergens are too.
            val latest = recipes.firstOrNull { it.id == recipeId }
            linkedTo(recipeId, latest?.containedAllergens() ?: linkedAllergens).copy(keepVersion = keep)
        }
    }

    fun addIngredient() = _uiState.update { it.copy(ingredients = it.ingredients + IngredientDraft(nextKey++)) }

    /** Removes the row. Removing the last one leaves an empty row to type in. */
    fun removeIngredient(key: Long) = _uiState.update { state ->
        val left = state.ingredients.filterNot { it.key == key }
        state.copy(
            ingredients = left.ifEmpty { listOf(IngredientDraft(nextKey++)) },
            serverErrors = state.serverErrors.filterKeys { !(it is FormField.Ingredient && it.key == key) },
        )
    }

    /** Moves the row at [from] to [to], by dragging or a screen reader's move action. */
    fun moveIngredient(from: Int, to: Int) = _uiState.update { state ->
        if (from !in state.ingredients.indices || to !in state.ingredients.indices) return@update state
        state.copy(ingredients = state.ingredients.toMutableList().apply { add(to, removeAt(from)) })
    }

    /**
     * Changes a step's text. When the change pasted several lines, the screen
     * offers to split the step ([RecipeFormUiState.splitOffer]); any other
     * change to that step drops the offer.
     */
    fun setStep(key: Long, text: String) = edit(FormField.Step(key), FormField.Steps) {
        val old = steps.firstOrNull { it.key == key } ?: return@edit this
        val offer = when {
            isMultiLinePaste(old.text, text) -> key
            splitOffer == key -> null
            else -> splitOffer
        }
        copy(steps = steps.map { if (it.key == key) it.copy(text = text) else it }, splitOffer = offer)
    }

    fun addStep() = _uiState.update { it.copy(steps = it.steps + StepDraft(nextStepKey++)) }

    /** Removes the step. Removing the last one leaves an empty row to type in. */
    fun removeStep(key: Long) = _uiState.update { state ->
        val left = state.steps.filterNot { it.key == key }
        state.copy(
            steps = left.ifEmpty { listOf(StepDraft(nextStepKey++)) },
            serverErrors = state.serverErrors - FormField.Step(key),
            splitOffer = state.splitOffer.takeUnless { it == key },
        )
    }

    /** Moves the step at [from] to [to], by dragging or a screen reader's move action. */
    fun moveStep(from: Int, to: Int) = _uiState.update { state ->
        if (from !in state.steps.indices || to !in state.steps.indices) return@update state
        state.copy(steps = state.steps.toMutableList().apply { add(to, removeAt(from)) })
    }

    /**
     * Replaces the step with one step per line of its text ([splitIntoSteps]):
     * no blank lines, no numbering of their own. The first keeps the step's key.
     */
    fun splitStep(key: Long) = edit(FormField.Step(key), FormField.Steps) {
        val index = steps.indexOfFirst { it.key == key }
        if (index < 0) return@edit copy(splitOffer = null)
        val parts = splitIntoSteps(steps[index].text)
        val split = parts.mapIndexed { i, text -> StepDraft(if (i == 0) key else nextStepKey++, text) }
        copy(
            steps = steps.subList(0, index) + split.ifEmpty { listOf(StepDraft(key)) } + steps.subList(index + 1, steps.size),
            splitOffer = null,
        )
    }

    /** Keeps the pasted lines as one step and drops the offer to split it. */
    fun keepStepAsOne(key: Long) = _uiState.update { state ->
        state.copy(splitOffer = state.splitOffer.takeUnless { it == key })
    }

    /**
     * Adds the photos the user picked, or the one they took, after the ones
     * there are (RC-50). Those that don't fit any more are left out. They're
     * read one at a time and kept on the device until they're uploaded.
     */
    fun addPhotos(picked: List<PickedPhoto>) {
        _uiState.update { it.copy(preparingPhotos = it.preparingPhotos + picked.size, photoProblem = null) }
        viewModelScope.launch {
            // Android may have closed the app while the camera was open: then the form comes back first.
            opened.await()
            _uiState.first { it.baseline != null && !it.loading }
            for (photo in picked) {
                val full = _uiState.value.photos.size >= MAX_RECIPE_IMAGES
                val file = if (full) null else photo.toJpeg()?.let { photoStore.save(it) }
                val row = file?.let { PhotoDraft(nextPhotoKey++, file = it) }
                _uiState.update {
                    it.copy(
                        photos = it.photos + listOfNotNull(row),
                        preparingPhotos = (it.preparingPhotos - 1).coerceAtLeast(0),
                        photoProblem = if (row == null && !full) PhotoProblem.Unreadable else it.photoProblem,
                    )
                }
            }
        }
    }

    /** The app may not use the camera: says so. */
    fun cameraBlocked() = _uiState.update { it.copy(photoProblem = PhotoProblem.CameraBlocked) }

    /** Changes what a photo shows, for screen readers; cut off at [MAX_ALT_TEXT_LENGTH]. */
    fun setPhotoText(key: Long, text: String) = edit {
        copy(photos = photos.map { if (it.key == key) it.copy(altText = text.take(MAX_ALT_TEXT_LENGTH)) else it })
    }

    /** Removes the photo from the form; saving removes it from the recipe. */
    fun removePhoto(key: Long) = _uiState.update { state ->
        if (state.saving) return@update state
        val uploads = state.photoUploads - key
        state.copy(
            photos = state.photos.filterNot { it.key == key },
            photoUploads = uploads,
            photosLeft = state.photosLeft && uploads.isNotEmpty(),
        )
    }

    /** Moves the photo at [from] to [to], by dragging or a screen reader's move action. The first one is the cover. */
    fun movePhoto(from: Int, to: Int) = _uiState.update { state ->
        if (state.saving || from !in state.photos.indices || to !in state.photos.indices) return@update state
        state.copy(photos = state.photos.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Puts the photo first, which makes it the cover. */
    fun makeCover(key: Long) = movePhoto(_uiState.value.photos.indexOfFirst { it.key == key }, 0)

    /**
     * Tries a failed upload again. When that was the last thing left to save,
     * the form closes as it does after Save.
     */
    fun retryPhoto(key: Long) {
        if (stored == null || _uiState.value.saving) return
        _uiState.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                sendPhotos(only = key)
                finishSaving(leaveWithChanges = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                _uiState.update { it.copy(saving = false, error = e.error) }
            }
        }
    }

    /** Opens or closes the optional details section. */
    fun toggleDetails() = _uiState.update { it.copy(detailsExpanded = !it.detailsExpanded) }

    fun setNotes(notes: String) = editDetails(FormField.Notes) { copy(notes = notes) }

    fun setSourceName(name: String) = editDetails(FormField.Source) { copy(sourceName = name) }

    fun setSourceAuthor(author: String) = editDetails(FormField.Source) { copy(sourceAuthor = author) }

    fun setSourceUrl(url: String) = editDetails(FormField.Source, FormField.SourceUrl) { copy(sourceUrl = url) }

    fun setYield(yieldLabel: String) = editDetails(FormField.Yield) { copy(yieldLabel = yieldLabel) }

    /** The yield's plural, or its singular when the yield is more than one (RC-118). */
    fun setOtherYieldForm(text: String) = editDetails(FormField.Yield) { withOtherYieldForm(text) }

    /** [time] is the hours and minutes as typed. */
    fun setTime(kind: TimeKind, time: DurationDraft) = editDetails(FormField.Time(kind)) { withTime(kind, time) }

    fun setEquipment(key: Long, text: String) = editDetails(FormField.Equipment(key)) {
        copy(equipment = equipment.map { if (it.key == key) it.copy(text = text) else it })
    }

    fun addEquipment() = editDetails { copy(equipment = equipment + EquipmentDraft(nextEquipmentKey++)) }

    /** Removes the row. Removing the last one leaves an empty row to type in. */
    fun removeEquipment(key: Long) = editDetails(FormField.Equipment(key)) {
        copy(equipment = equipment.filterNot { it.key == key }.ifEmpty { listOf(EquipmentDraft(nextEquipmentKey++)) })
    }

    /**
     * Changes the tag being typed. A comma or a line break ends a tag: what's
     * before it is added, as if [addTag] was called.
     */
    fun setTagInput(text: String) = editDetails(FormField.Tags) {
        val parts = text.split(',', '\n')
        if (parts.size == 1) {
            copy(tagInput = text)
        } else {
            copy(tags = withTags(tags, parts.dropLast(1)), tagInput = parts.last().trimStart())
        }
    }

    /** Adds [tag] (a suggestion), or with none the tag being typed, and clears what's typed. */
    fun addTag(tag: String? = null) = editDetails(FormField.Tags) {
        copy(tags = withTags(tags, listOf(tag ?: tagInput)), tagInput = "")
    }

    fun removeTag(tag: String) = editDetails(FormField.Tags) { copy(tags = tags - tag) }

    /**
     * Sends the recipe, or first warns when its ingredients contradict its
     * dietary labels ([RecipeFormUiState.labelConflicts], RC-31). Does nothing
     * while something required is missing or a save is running.
     */
    fun save() {
        val state = _uiState.value
        if (!state.canSave) return
        val conflicts = state.currentLabelConflicts
        if (conflicts.isEmpty()) send() else _uiState.update { it.copy(labelConflicts = conflicts) }
    }

    /** After the warning about the dietary labels: saves the recipe as it is. */
    fun saveDespiteLabels() {
        dismissLabelConflicts()
        send()
    }

    /** Closes the warning about the dietary labels without saving. Saving again warns again. */
    fun dismissLabelConflicts() = _uiState.update { it.copy(labelConflicts = emptyList()) }

    /** The recipe as typed, without blank rows, over the stored one when editing. Call only when it [RecipeFormUiState.canSave]. */
    private fun RecipeFormUiState.toRecipe(): Recipe =
        details.applyTo(stored ?: Recipe(id = "", title = ""), languageTag).copy(
            title = title.trim(),
            ingredients = sentIngredients.map { it.toIngredient(thousandsMark) },
            steps = sentSteps.map { it.text.trim() },
            servings = servings.trim().toInt(),
            language = languageTag,
            dietaryLabels = dietaryLabels,
        )

    private fun send() {
        val state = _uiState.value
        if (!state.canSave) return
        _uiState.update { it.copy(saving = true, error = null, serverErrors = emptyMap(), otherErrors = emptyList(), scrollToRejected = false) }
        viewModelScope.launch {
            try {
                if (stored == null || !state.onlyPhotosChanged) storeRecipe(state)
                sendPhotos()
                finishSaving(leaveWithChanges = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                val error = e.error
                _uiState.update {
                    if (error is DataError.Conflict) {
                        it.copy(saving = false, conflict = error.current)
                    } else if (error is DataError.Invalid) {
                        val keys = RowKeys(
                            state.sentIngredients.map(IngredientDraft::key),
                            state.sentSteps.map(StepDraft::key),
                            state.details.sentEquipment.map(EquipmentDraft::key),
                        )
                        val (onForm, other) = error.errors.partition { fieldOf(it, keys) != null }
                        val serverErrors = onForm.associateBy { fieldError -> fieldOf(fieldError, keys)!! }
                        it.copy(
                            saving = false,
                            serverErrors = serverErrors,
                            otherErrors = other,
                            scrollToRejected = serverErrors.isNotEmpty(),
                            detailsExpanded = it.detailsExpanded || serverErrors.keys.any { field -> field.isDetail() },
                        )
                    } else {
                        it.copy(saving = false, error = error)
                    }
                }
            }
        }
    }

    /** Saves the recipe without its photos. From here on the form edits the stored one. */
    private suspend fun storeRecipe(typed: RecipeFormUiState) {
        val base = stored
        val versions = latestVersionsToKeep(typed.ingredients)
        val state = typed.copy(ingredients = typed.ingredients.map { it.keeping(versions) })
        val recipe = state.toRecipe()
        val key = saveKey.updateAndGet { it.copy(attempt = it.attempt + 1) }
        val saved = if (base == null) repository.createRecipe(recipe, key) else repository.updateRecipe(recipe, key)
        stored = saved.copy(images = base?.images.orEmpty())
        _uiState.update { now ->
            now.copy(
                editing = true,
                recipeId = saved.id,
                ingredients = now.ingredients.map { it.keeping(versions) },
                baseline = state.draft.content.copy(photos = storedPhotos()),
            )
        }
        if (draftRecipeId.value != saved.id && _uiState.value.hasChanges) moveDraftTo(saved.id)
    }

    /** The latest version of each recipe that one of [ingredients] is to stay on from this save (RC-120). */
    private suspend fun latestVersionsToKeep(ingredients: List<IngredientDraft>): Map<String, Int> =
        ingredients.filter { it.keepVersion && it.recipeVersion == null }
            .mapNotNull { it.recipeId }
            .distinct()
            .associateWith { repository.getRecipe(it).version }

    /** This row with its version filled in from [versions], if it's waiting for one. */
    private fun IngredientDraft.keeping(versions: Map<String, Int>): IngredientDraft =
        if (keepVersion && recipeVersion == null) copy(recipeVersion = versions[recipeId]) else this

    /**
     * Keeps the draft for the recipe that was just added, no longer for a new
     * one: opening it again mustn't add the recipe twice. Written before the
     * old one goes, since photos without a draft are deleted.
     */
    private suspend fun moveDraftTo(id: String) {
        val user = userId
        draftWrites.withLock {
            val old = draftRecipeId.value
            if (user != null) drafts.saveDraft(user, _uiState.value.toDraft(id, saveKey.value))
            draftRecipeId.value = id
            if (user != null) drafts.deleteDraft(user, old)
        }
    }

    /**
     * Uploads the photos that aren't stored yet, or just the one with the key
     * [only], one after the other. One that fails is marked and doesn't stop
     * the rest. Then sends their order and descriptions, and removes the ones
     * taken out of the form.
     */
    private suspend fun sendPhotos(only: Long? = null) {
        val tried = mutableSetOf<Long>()
        while (true) {
            val photo = _uiState.value.photos.firstOrNull { it.imageId == null && it.key !in tried && (only == null || it.key == only) } ?: break
            tried += photo.key
            upload(photo)
        }
        val recipe = checkNotNull(stored)
        val wanted = _uiState.value.photos.mapNotNull { it.image }
        if (wanted == recipe.images) return
        val removed = recipe.images.map { it.id } - wanted.map { it.id }.toSet()
        repository.arrangePhotos(recipe.id, RecipeImageArrangement(wanted, removed))
        storedImagesAre(wanted)
    }

    private suspend fun upload(photo: PhotoDraft) {
        val recipe = checkNotNull(stored)
        val file = checkNotNull(photo.file)
        _uiState.update { it.copy(photoUploads = it.photoUploads + (photo.key to PhotoUpload.Running)) }
        try {
            // A file that's gone can't be uploaded: the row says it failed, and can be removed.
            val jpeg = photoStore.read(file) ?: throw DataException(DataError.NotFound)
            val image = repository.addPhoto(recipe.id, jpeg, photo.sentAltText, key = file)
            _uiState.update { state ->
                state.copy(
                    photos = state.photos.map { if (it.key == photo.key) it.copy(imageId = image.id, file = null) else it },
                    photoUploads = state.photoUploads - photo.key,
                )
            }
            storedImagesAre(recipe.images + image)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DataException) {
            _uiState.update { it.copy(photoUploads = it.photoUploads + (photo.key to PhotoUpload.Failed(e.error))) }
        }
    }

    /** Remembers which photos the recipe has on the server, so they no longer count as changes. */
    private fun storedImagesAre(images: List<RecipeImage>) {
        stored = stored?.copy(images = images)
        _uiState.update { it.copy(baseline = it.baseline?.copy(photos = storedPhotos())) }
    }

    private fun storedPhotos(): List<PhotoContent> = stored?.images.orEmpty().toDrafts().map(PhotoDraft::content)

    /**
     * After saving: closes the form, or keeps it open when a photo is left.
     * With [leaveWithChanges] false it also stays when something else has
     * changed since the save.
     */
    private suspend fun finishSaving(leaveWithChanges: Boolean) {
        val state = _uiState.value
        val photosLeft = state.photos.any { it.imageId == null }
        if (photosLeft || (!leaveWithChanges && state.hasChanges)) {
            _uiState.update { it.copy(saving = false, photosLeft = photosLeft) }
            return
        }
        // Gone before the screen leaves, which ends this view model.
        closeDraft()
        _uiState.update { it.copy(saving = false, photosLeft = false, savedRecipeId = checkNotNull(stored).id) }
    }

    /**
     * After a conflict: saves what's in the form over the version saved
     * elsewhere. The fields the form doesn't show are taken from that version.
     */
    fun keepMyChanges() {
        val current = _uiState.value.conflict ?: return
        // Its photos stay the ones this form knows: any others were added elsewhere and are kept.
        stored = current.copy(images = stored?.images.orEmpty())
        _uiState.update { it.copy(conflict = null) }
        save()
    }

    /** After a conflict: drops the changes in the form and loads the version saved elsewhere. */
    fun loadSavedVersion() {
        val current = _uiState.value.conflict ?: return
        fill(current)
    }

    /** After a conflict: closes the question and goes on editing. Saving again asks again. */
    fun dismissConflict() = _uiState.update { it.copy(conflict = null) }

    /** The screen scrolled to the first field the server rejected; forget it so it doesn't scroll there again. */
    fun scrolledToRejected() = _uiState.update { it.copy(scrollToRejected = false) }

    /** The screen opened the saved recipe; forget it so it isn't opened twice. */
    fun savedRecipeOpened() = _uiState.update { it.copy(savedRecipeId = null) }

    /** Back, by the button or the system's gesture: asks first when something changed (RC-53 AC1). */
    fun back() = _uiState.update { if (it.hasChanges) it.copy(leaving = true) else it.copy(left = true) }

    /** Closes the question about leaving and stays on the form. */
    fun keepEditing() = _uiState.update { it.copy(leaving = false) }

    /** Saves, from the question about leaving; the form closes once it's saved. */
    fun saveAndLeave() {
        _uiState.update { it.copy(leaving = false) }
        save()
    }

    /** Drops the changes and their draft, then leaves. */
    fun discard() {
        _uiState.update { it.copy(leaving = false) }
        viewModelScope.launch {
            closeDraft()
            _uiState.update { it.copy(left = true) }
        }
    }

    /** The screen went back; forget it. */
    fun leftForm() = _uiState.update { it.copy(left = false) }

    /**
     * Drops a draft brought back from last time: an empty form again, or the
     * recipe as the edit started from it.
     */
    fun startOver() {
        val base = stored
        if (base != null) {
            fill(base)
        } else {
            nextKey = 1
            nextStepKey = 1
            nextEquipmentKey = 1
            nextPhotoKey = 0
            // Another recipe from here on, even if the last one's save was stored after all.
            saveKey.value = newSaveKey()
            _uiState.update {
                freshForm().copy(
                    baseline = it.baseline,
                    knownTags = it.knownTags,
                    recipes = it.recipes,
                    recipesError = it.recipesError,
                )
            }
        }
    }

    /** Closes the note that the changes from last time are back. */
    fun dismissRestored() = _uiState.update { it.copy(restored = false) }

    private fun editIngredient(key: Long, part: IngredientPart, change: IngredientDraft.() -> IngredientDraft) =
        edit(FormField.Ingredient(key, part), FormField.Ingredients) {
            copy(ingredients = ingredients.map { if (it.key == key) it.change() else it })
        }

    private fun editDetails(vararg fields: FormField, change: RecipeDetailsDraft.() -> RecipeDetailsDraft) =
        edit(*fields) { copy(details = details.change()) }

    /**
     * Applies [change] and clears the server's errors for [fields], which the
     * user is changing, and the message above the form about the last save.
     */
    private fun edit(vararg fields: FormField, change: RecipeFormUiState.() -> RecipeFormUiState) =
        _uiState.update { it.change().copy(serverErrors = it.serverErrors - fields.toSet(), otherErrors = emptyList(), error = null) }
}

/** A key for a form that hasn't been saved yet. */
private fun newSaveKey() = SaveKey(Uuid.random().toString(), attempt = 0)

/** What to do with the draft on the device. */
private sealed interface DraftAction {
    /** The form isn't ready yet: leave the draft as it is. */
    data object Wait : DraftAction

    data class Remove(val recipeId: String?) : DraftAction

    data class Keep(val draft: RecipeDraft) : DraftAction
}

/** [tags] with [more] added, normalized, each once. */
private fun withTags(tags: List<String>, more: List<String>): List<String> =
    (tags + more.map(::normalizeTag)).filter { it.isNotEmpty() }.distinct()

private val INGREDIENT = Regex("""ingredients\[(\d+)](?:\.(\w+))?""")
private val STEP = Regex("""steps\[(\d+)]""")
private val EQUIPMENT = Regex("""equipment\[(\d+)]""")
private val TAG = Regex("""tags\[(\d+)]""")

/** The keys of the rows that were sent, in the order sent: the server's indexes count only these. */
private class RowKeys(val ingredients: List<Long>, val steps: List<Long>, val equipment: List<Long>)

/**
 * Where the server's [error] shows on the form, or null when the form has no
 * such field. The server counts only the rows that were sent: [keys] map its
 * indexes back to the form's rows.
 */
private fun fieldOf(error: FieldError, keys: RowKeys): FormField? {
    val field = error.field
    INGREDIENT.matchEntire(field)?.let { match ->
        val key = keys.ingredients.getOrNull(match.groupValues[1].toInt()) ?: return null
        val part = when (match.groupValues[2]) {
            "quantity" -> IngredientPart.Quantity
            "unit" -> IngredientPart.Unit
            "note" -> IngredientPart.Note
            "recipeId", "recipeVersion" -> IngredientPart.Link
            "allergens" -> IngredientPart.Allergens
            else -> IngredientPart.Name
        }
        return FormField.Ingredient(key, part)
    }
    STEP.matchEntire(field)?.let { match ->
        return keys.steps.getOrNull(match.groupValues[1].toInt())?.let(FormField::Step)
    }
    EQUIPMENT.matchEntire(field)?.let { match ->
        return keys.equipment.getOrNull(match.groupValues[1].toInt())?.let(FormField::Equipment)
    }
    if (TAG.matches(field)) return FormField.Tags
    return when (field) {
        "title" -> FormField.Title
        "servings" -> FormField.Servings
        "language" -> FormField.Language
        "ingredients" -> FormField.Ingredients
        "dietaryLabels" -> FormField.DietaryLabels
        "steps" -> FormField.Steps
        "notes" -> FormField.Notes
        "source" -> FormField.Source
        "source.url" -> FormField.SourceUrl
        "yield", "yieldParts.amount", "yieldParts.singular", "yieldParts.plural" -> FormField.Yield
        "tags" -> FormField.Tags
        "prepMinutes" -> FormField.Time(TimeKind.Prep)
        "cookMinutes" -> FormField.Time(TimeKind.Cook)
        "totalMinutes" -> FormField.Time(TimeKind.Total)
        else -> null
    }
}
