package io.github.rayzordragon.recipecatalog.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.platform.LanguageNames
import io.github.rayzordragon.recipecatalog.platform.label
import io.github.rayzordragon.recipecatalog.platform.newRecipeLanguage
import io.github.rayzordragon.recipecatalog.platform.recipeLanguages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** A required part of the form that isn't filled in yet, or is filled in wrong (RC-45 AC2). */
enum class MissingField { Title, Servings, ServingsNotANumber, Ingredient, Step }

/**
 * What the recipe form shows, for a new recipe (RC-45) or an edit (RC-46). Each ingredient row has a name,
 * amount, unit and note (RC-47); steps are rows of text that can be moved,
 * removed, and split after a multi-line paste (RC-48). Blank rows are left
 * out when saving. Errors the server
 * returned sit next to their field until that field is changed; anything the
 * user typed stays.
 *
 * @param language the recipe's language by name, or null when the phone has no name for it.
 * @param languages the languages to pick from, by name.
 * @param serverErrors the server's message for each field it rejected, keyed by [FormField].
 * @param otherErrors server messages for fields the form doesn't show.
 * @param error why saving failed, when it wasn't the fields (offline, signed out).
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
 * @param savedRecipeId set once the recipe is saved: the screen opens it (new)
 *   or goes back to it (edit), then calls [RecipeFormViewModel.savedRecipeOpened].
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
    val serverErrors: Map<FormField, String> = emptyMap(),
    val otherErrors: List<String> = emptyList(),
    val saving: Boolean = false,
    val error: DataError? = null,
    val editing: Boolean = false,
    val loading: Boolean = false,
    val loadError: DataError? = null,
    val conflict: Recipe? = null,
    val savedRecipeId: String? = null,
) {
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

    val canSave: Boolean
        get() = missing.isEmpty() && ingredients.all { it.problem == null } && !saving && !loading && loadError == null
}

/** The fields of an ingredient row. */
enum class IngredientPart { Name, Quantity, Unit, Note }

/** A place on the form where a server error can show. */
sealed interface FormField {
    data object Title : FormField
    data object Servings : FormField
    data object Language : FormField
    data object Ingredients : FormField
    data object Steps : FormField

    /** One field of the ingredient row with this [IngredientDraft.key]. */
    data class Ingredient(val key: Long, val part: IngredientPart) : FormField

    /** The step row with this [StepDraft.key]. */
    data class Step(val key: Long) : FormField
}

/**
 * Runs the recipe form. With no [recipeId] it adds a new recipe (RC-45); the
 * language starts as the app's language when it's offered (RC-108). With one
 * it edits that recipe (RC-46): it loads it, fills the form, and saves over it,
 * keeping what the form doesn't show (notes, source, tags…) as stored. [save]
 * sends the recipe; on success [RecipeFormUiState.savedRecipeId] says which
 * recipe was saved.
 */
class RecipeFormViewModel(
    private val recipeId: String?,
    private val repository: RecipeRepository,
    private val languageNames: LanguageNames,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        languageNames.newRecipeLanguage().let { tag ->
            RecipeFormUiState(
                languageTag = tag,
                language = languageNames.label(tag),
                languages = languageNames.recipeLanguages(),
                editing = recipeId != null,
            )
        },
    )
    val uiState: StateFlow<RecipeFormUiState> = _uiState.asStateFlow()

    /** The [IngredientDraft.key] for the next new ingredient row; row 0 has key 0. */
    private var nextKey = 1L

    /** The [StepDraft.key] for the next new step row; row 0 has key 0. */
    private var nextStepKey = 1L

    /**
     * When editing, the stored recipe the form started from: its version goes
     * with the save, and the fields the form doesn't show are saved as they are.
     */
    private var stored: Recipe? = null

    init {
        if (recipeId != null) load()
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

    /** Puts [recipe] in the form, replacing whatever was typed. */
    private fun fill(recipe: Recipe) {
        stored = recipe
        val ingredients = recipe.ingredients.mapIndexed { index, ingredient -> IngredientDraft.from(index.toLong(), ingredient) }
        nextKey = ingredients.size.toLong().coerceAtLeast(1)
        val steps = recipe.steps.mapIndexed { index, text -> StepDraft(index.toLong(), text) }
        nextStepKey = steps.size.toLong().coerceAtLeast(1)
        _uiState.update {
            it.copy(
                title = recipe.title,
                servings = recipe.servings?.toString().orEmpty(),
                languageTag = recipe.language,
                language = languageNames.label(recipe.language),
                ingredients = ingredients.ifEmpty { listOf(IngredientDraft(0)) },
                steps = steps.ifEmpty { listOf(StepDraft(0)) },
                splitOffer = null,
                serverErrors = emptyMap(),
                otherErrors = emptyList(),
                error = null,
                loading = false,
                loadError = null,
                conflict = null,
            )
        }
    }

    fun setTitle(title: String) = edit(FormField.Title) { copy(title = title) }

    fun setServings(servings: String) = edit(FormField.Servings) { copy(servings = servings) }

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

    /** Sends the recipe. Does nothing while something required is missing or a save is running. */
    fun save() {
        val state = _uiState.value
        if (!state.canSave) return
        val sentIngredients = state.ingredients.filterNot { it.isBlank }
        val sentSteps = state.steps.filterNot { it.text.isBlank() }
        val base = stored
        val recipe = (base ?: Recipe(id = "", title = "")).copy(
            title = state.title.trim(),
            ingredients = sentIngredients.map(IngredientDraft::toIngredient),
            steps = sentSteps.map { it.text.trim() },
            servings = state.servings.trim().toInt(),
            language = state.languageTag,
        )
        _uiState.update { it.copy(saving = true, error = null, serverErrors = emptyMap(), otherErrors = emptyList()) }
        viewModelScope.launch {
            try {
                val saved = if (base == null) repository.createRecipe(recipe) else repository.updateRecipe(recipe)
                _uiState.update { it.copy(saving = false, savedRecipeId = saved.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                val error = e.error
                _uiState.update {
                    if (error is DataError.Conflict) {
                        it.copy(saving = false, conflict = error.current)
                    } else if (error is DataError.Invalid) {
                        val ingredientKeys = sentIngredients.map(IngredientDraft::key)
                        val stepKeys = sentSteps.map(StepDraft::key)
                        val (onForm, other) = error.errors.partition { fieldOf(it, ingredientKeys, stepKeys) != null }
                        it.copy(
                            saving = false,
                            serverErrors = onForm.associate { fieldError -> fieldOf(fieldError, ingredientKeys, stepKeys)!! to fieldError.message },
                            otherErrors = other.map(FieldError::message),
                        )
                    } else {
                        it.copy(saving = false, error = error)
                    }
                }
            }
        }
    }

    /**
     * After a conflict: saves what's in the form over the version saved
     * elsewhere. The fields the form doesn't show are taken from that version.
     */
    fun keepMyChanges() {
        val current = _uiState.value.conflict ?: return
        stored = current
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

    /** The screen opened the saved recipe; forget it so it isn't opened twice. */
    fun savedRecipeOpened() = _uiState.update { it.copy(savedRecipeId = null) }

    private fun editIngredient(key: Long, part: IngredientPart, change: IngredientDraft.() -> IngredientDraft) =
        edit(FormField.Ingredient(key, part), FormField.Ingredients) {
            copy(ingredients = ingredients.map { if (it.key == key) it.change() else it })
        }

    /** Applies [change] and clears the server's errors for [fields], which the user is changing. */
    private fun edit(vararg fields: FormField, change: RecipeFormUiState.() -> RecipeFormUiState) =
        _uiState.update { it.change().copy(serverErrors = it.serverErrors - fields.toSet(), error = null) }
}

private val INGREDIENT = Regex("""ingredients\[(\d+)](?:\.(\w+))?""")
private val STEP = Regex("""steps\[(\d+)]""")

/**
 * Where the server's [error] shows on the form, or null when the form has no
 * such field. The server counts only the rows that were sent: [ingredientKeys]
 * and [stepKeys] map its indexes back to the form's rows.
 */
private fun fieldOf(error: FieldError, ingredientKeys: List<Long>, stepKeys: List<Long>): FormField? {
    val field = error.field
    INGREDIENT.matchEntire(field)?.let { match ->
        val key = ingredientKeys.getOrNull(match.groupValues[1].toInt()) ?: return null
        val part = when (match.groupValues[2]) {
            "quantity" -> IngredientPart.Quantity
            "unit" -> IngredientPart.Unit
            "note" -> IngredientPart.Note
            else -> IngredientPart.Name
        }
        return FormField.Ingredient(key, part)
    }
    STEP.matchEntire(field)?.let { match ->
        return stepKeys.getOrNull(match.groupValues[1].toInt())?.let(FormField::Step)
    }
    return when (field) {
        "title" -> FormField.Title
        "servings" -> FormField.Servings
        "language" -> FormField.Language
        "ingredients" -> FormField.Ingredients
        "steps" -> FormField.Steps
        else -> null
    }
}
