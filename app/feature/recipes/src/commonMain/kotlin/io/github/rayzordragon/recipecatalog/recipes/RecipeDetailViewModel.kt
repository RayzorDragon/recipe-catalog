package io.github.rayzordragon.recipecatalog.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.availableLanguages
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.platform.LanguageNames
import io.github.rayzordragon.recipecatalog.platform.label
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** What the recipe detail screen shows. */
sealed interface RecipeDetailUiState {
    data object Loading : RecipeDetailUiState

    /**
     * [recipe] as stored, shown at [scale] (RC-26). The screen scales what it
     * shows; [recipe] itself never changes. [language] is the recipe's
     * language by name (RC-108), or null when the phone knows no name for it.
     * [availableLanguages] are all the languages it can be read in, its own
     * first (RC-74), without any the phone can't name.
     */
    data class Success(
        val recipe: Recipe,
        val scale: RecipeScale = RecipeScale.ONE,
        val language: LanguageLabel? = null,
        val availableLanguages: List<LanguageLabel> = emptyList(),
    ) : RecipeDetailUiState

    /**
     * Loading failed because of [error], for example [DataError.NotFound] when
     * the recipe was removed. The screen picks a localized message for it.
     */
    data class Error(val error: DataError) : RecipeDetailUiState
}

/**
 * Loads the recipe with [recipeId] and exposes it as [uiState]. Starts loading
 * when created, at [RecipeScale.ONE]; the scale lasts as long as this
 * ViewModel, so it resets when the cook leaves the recipe. Loading by id, not taking the recipe from the list, lets the
 * screen come back after process death and open from a link later (ADR 5).
 * When the repository reports a change, such as an edit of this recipe
 * (RC-46), it loads the recipe again in place, keeping the scale.
 */
class RecipeDetailViewModel(
    private val recipeId: String,
    private val repository: RecipeRepository,
    private val languageNames: LanguageNames,
) : ViewModel() {

    private val _uiState = MutableStateFlow<RecipeDetailUiState>(RecipeDetailUiState.Loading)
    val uiState: StateFlow<RecipeDetailUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
        viewModelScope.launch { repository.changes.collect { refresh() } }
    }

    /** Shows the loaded recipe at [scale]. Does nothing until the recipe has loaded. */
    fun scaleTo(scale: RecipeScale) {
        _uiState.update { state -> if (state is RecipeDetailUiState.Success) state.copy(scale = scale) else state }
    }

    /** Names the recipe's language again, after the app's language changed while this was open (RC-66). */
    fun refreshLanguageNames() {
        _uiState.update { state ->
            if (state is RecipeDetailUiState.Success) state.showing(state.recipe) else state
        }
    }

    /** Loads the recipe again without a loading screen, keeping the scale. On failure it keeps what it shows. */
    private suspend fun refresh() {
        if (_uiState.value !is RecipeDetailUiState.Success) {
            load()
            return
        }
        try {
            val recipe = repository.getRecipe(recipeId)
            _uiState.update { state ->
                if (state is RecipeDetailUiState.Success) state.showing(recipe) else state
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: DataException) {
            // The next visit loads it again; there's nothing to tell the cook here.
        }
    }

    /** This state with [recipe] in it and its languages named, at the same scale. */
    private fun RecipeDetailUiState.Success.showing(recipe: Recipe) = copy(
        recipe = recipe,
        language = languageNames.label(recipe.language),
        availableLanguages = recipe.availableLanguages().mapNotNull(languageNames::label),
    )

    /** Loads the recipe again, for example from a retry button. */
    fun load() {
        loadJob?.cancel()
        _uiState.value = RecipeDetailUiState.Loading
        loadJob = viewModelScope.launch {
            _uiState.value = try {
                val recipe = repository.getRecipe(recipeId)
                RecipeDetailUiState.Success(recipe).showing(recipe)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                // No automatic retry (ADR 2); the user retries.
                RecipeDetailUiState.Error(e.error)
            }
        }
    }
}
