package io.github.rayzordragon.recipecatalog.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** What the recipe list screen shows. */
sealed interface RecipeListUiState {
    data object Loading : RecipeListUiState
    data class Success(val recipes: List<Recipe>) : RecipeListUiState

    /**
     * Loading failed. Carries no message on purpose: the screen picks a
     * localized string resource for it.
     */
    data object Error : RecipeListUiState
}

/** Loads the recipe list and exposes it as [uiState]. Starts loading when created. */
class RecipeListViewModel(
    private val repository: RecipeRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<RecipeListUiState>(RecipeListUiState.Loading)
    val uiState: StateFlow<RecipeListUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    /** Loads the recipes again, for example from a retry button. */
    fun load() {
        loadJob?.cancel()
        _uiState.value = RecipeListUiState.Loading
        loadJob = viewModelScope.launch {
            _uiState.value = try {
                RecipeListUiState.Success(repository.getRecipes())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RecipeListUiState.Error
            }
        }
    }
}
