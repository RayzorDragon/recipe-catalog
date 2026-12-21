package io.github.rayzordragon.recipecatalog.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.Ingredient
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
 * What the new recipe form shows (RC-45). Ingredients and steps are simple
 * rows of text; blank rows are left out when saving. Errors the server
 * returned sit next to their field until that field is changed; anything the
 * user typed stays.
 *
 * @param language the recipe's language by name, or null when the phone has no name for it.
 * @param languages the languages to pick from, by name.
 * @param serverErrors the server's message for each field it rejected, keyed by [FormField].
 * @param otherErrors server messages for fields the form doesn't show.
 * @param error why saving failed, when it wasn't the fields (offline, signed out).
 * @param createdRecipeId set once the recipe is saved: the screen opens it,
 *   then calls [NewRecipeViewModel.createdRecipeOpened].
 */
data class NewRecipeUiState(
    val title: String = "",
    val servings: String = "",
    val languageTag: String = Recipe.DEFAULT_LANGUAGE,
    val language: LanguageLabel? = null,
    val languages: List<LanguageLabel> = emptyList(),
    val ingredients: List<String> = listOf(""),
    val steps: List<String> = listOf(""),
    val serverErrors: Map<FormField, String> = emptyMap(),
    val otherErrors: List<String> = emptyList(),
    val saving: Boolean = false,
    val error: DataError? = null,
    val createdRecipeId: String? = null,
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
            if (ingredients.all { it.isBlank() }) add(MissingField.Ingredient)
            if (steps.all { it.isBlank() }) add(MissingField.Step)
        }

    val canSave: Boolean get() = missing.isEmpty() && !saving
}

/** A place on the form where a server error can show. */
sealed interface FormField {
    data object Title : FormField
    data object Servings : FormField
    data object Language : FormField
    data object Ingredients : FormField
    data object Steps : FormField

    /** The ingredient on row [row] of the form. */
    data class IngredientRow(val row: Int) : FormField

    /** The step on row [row] of the form. */
    data class StepRow(val row: Int) : FormField
}

/**
 * Runs the new recipe form (RC-45). The language starts as the app's language
 * when it's offered (RC-108). [save] sends the recipe; on success
 * [NewRecipeUiState.createdRecipeId] says which recipe to open.
 */
class NewRecipeViewModel(
    private val repository: RecipeRepository,
    private val languageNames: LanguageNames,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        languageNames.newRecipeLanguage().let { tag ->
            NewRecipeUiState(
                languageTag = tag,
                language = languageNames.label(tag),
                languages = languageNames.recipeLanguages(),
            )
        },
    )
    val uiState: StateFlow<NewRecipeUiState> = _uiState.asStateFlow()

    fun setTitle(title: String) = edit(FormField.Title) { copy(title = title) }

    fun setServings(servings: String) = edit(FormField.Servings) { copy(servings = servings) }

    /** [tag] is the picked language's code, from the language picker. */
    fun setLanguage(tag: String) = edit(FormField.Language) {
        copy(languageTag = tag, language = languageNames.label(tag))
    }

    fun setIngredient(row: Int, name: String) = edit(FormField.IngredientRow(row), FormField.Ingredients) {
        copy(ingredients = ingredients.replace(row, name))
    }

    fun addIngredient() = _uiState.update { it.copy(ingredients = it.ingredients + "") }

    fun setStep(row: Int, text: String) = edit(FormField.StepRow(row), FormField.Steps) {
        copy(steps = steps.replace(row, text))
    }

    fun addStep() = _uiState.update { it.copy(steps = it.steps + "") }

    /** Sends the recipe. Does nothing while something required is missing or a save is running. */
    fun save() {
        val state = _uiState.value
        if (!state.canSave) return
        val ingredientRows = state.ingredients.indices.filter { state.ingredients[it].isNotBlank() }
        val stepRows = state.steps.indices.filter { state.steps[it].isNotBlank() }
        val recipe = Recipe(
            id = "",
            title = state.title.trim(),
            ingredients = ingredientRows.map { Ingredient(name = state.ingredients[it].trim()) },
            steps = stepRows.map { state.steps[it].trim() },
            servings = state.servings.trim().toInt(),
            language = state.languageTag,
        )
        _uiState.update { it.copy(saving = true, error = null, serverErrors = emptyMap(), otherErrors = emptyList()) }
        viewModelScope.launch {
            try {
                val created = repository.createRecipe(recipe)
                _uiState.update { it.copy(saving = false, createdRecipeId = created.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                val error = e.error
                _uiState.update {
                    if (error is DataError.Invalid) {
                        val (onForm, other) = error.errors.partition { fieldOf(it, ingredientRows, stepRows) != null }
                        it.copy(
                            saving = false,
                            serverErrors = onForm.associate { fieldError -> fieldOf(fieldError, ingredientRows, stepRows)!! to fieldError.message },
                            otherErrors = other.map(FieldError::message),
                        )
                    } else {
                        it.copy(saving = false, error = error)
                    }
                }
            }
        }
    }

    /** The screen opened the saved recipe; forget it so it isn't opened twice. */
    fun createdRecipeOpened() = _uiState.update { it.copy(createdRecipeId = null) }

    /** Applies [change] and clears the server's errors for [fields], which the user is changing. */
    private fun edit(vararg fields: FormField, change: NewRecipeUiState.() -> NewRecipeUiState) =
        _uiState.update { it.change().copy(serverErrors = it.serverErrors - fields.toSet(), error = null) }
}

private val INGREDIENT = Regex("""ingredients\[(\d+)].*""")
private val STEP = Regex("""steps\[(\d+)]""")

/**
 * Where the server's [error] shows on the form, or null when the form has no
 * such field. The server counts only the rows that were sent ([ingredientRows],
 * [stepRows] map its indexes back to the form's rows).
 */
private fun fieldOf(error: FieldError, ingredientRows: List<Int>, stepRows: List<Int>): FormField? {
    val field = error.field
    INGREDIENT.matchEntire(field)?.let { match ->
        return ingredientRows.getOrNull(match.groupValues[1].toInt())?.let(FormField::IngredientRow)
    }
    STEP.matchEntire(field)?.let { match ->
        return stepRows.getOrNull(match.groupValues[1].toInt())?.let(FormField::StepRow)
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

private fun List<String>.replace(index: Int, value: String) =
    mapIndexed { i, old -> if (i == index) value else old }
