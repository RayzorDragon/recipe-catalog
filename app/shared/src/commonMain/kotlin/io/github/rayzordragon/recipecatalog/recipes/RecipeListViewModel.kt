package io.github.rayzordragon.recipecatalog.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.platform.AuthService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * What the recipe list screen shows. [canCreateRecipe] is true while someone
 * is signed in: only then is "New recipe" offered (RC-45).
 */
sealed interface RecipeListUiState {
    val canCreateRecipe: Boolean

    data class Loading(override val canCreateRecipe: Boolean = false) : RecipeListUiState

    /**
     * @param recipes the recipes to list: all of them, or those with [selectedTag].
     * @param tags every tag in use, to filter by, in alphabetical order.
     * @param selectedTag the tag the list is filtered by, or null for all recipes.
     * @param isFiltering true while the recipes for a newly picked filter load;
     *   the tags stay on screen meanwhile.
     */
    data class Success(
        val recipes: List<Recipe>,
        val tags: List<String> = emptyList(),
        val selectedTag: String? = null,
        val isFiltering: Boolean = false,
        override val canCreateRecipe: Boolean = false,
    ) : RecipeListUiState

    /**
     * Loading failed because of [error]. Carries no message on purpose: the
     * screen picks a localized string resource for it.
     */
    data class Error(val error: DataError, override val canCreateRecipe: Boolean = false) : RecipeListUiState
}

/**
 * Loads the recipe list and exposes it as [uiState]. Starts loading when
 * created, and loads again, without a spinner, when the repository says the
 * recipes changed (a recipe was added). Filtering by tag ([selectTag]) asks
 * the server for that tag's recipes; the tags to pick from come from the
 * unfiltered list. Follows [authService] to offer "New recipe" only to
 * signed-in users.
 */
class RecipeListViewModel(
    private val repository: RecipeRepository,
    authService: AuthService,
) : ViewModel() {

    private var signedIn = authService.currentUser() != null

    private val _uiState = MutableStateFlow<RecipeListUiState>(RecipeListUiState.Loading(signedIn))
    val uiState: StateFlow<RecipeListUiState> = _uiState.asStateFlow()

    private val userSubscription = authService.observeUser { user ->
        signedIn = user != null
        _uiState.update { it.withCanCreate(signedIn) }
    }

    private var loadJob: Job? = null
    private var selectedTag: String? = null

    /** Every tag in the unfiltered list; kept while a filter is on. */
    private var allTags: List<String> = emptyList()

    init {
        load()
        viewModelScope.launch { repository.changes.collect { fetch() } }
    }

    override fun onCleared() {
        userSubscription.cancel()
    }

    /** Loads the recipes again with the current filter, for example from a retry button. */
    fun load() {
        _uiState.value = RecipeListUiState.Loading(signedIn)
        fetch()
    }

    /** Shows only the recipes tagged [tag], or all of them if [tag] is null or already selected. */
    fun selectTag(tag: String?) {
        selectedTag = tag.takeIf { it != selectedTag }
        val current = _uiState.value
        _uiState.value = if (current is RecipeListUiState.Success) {
            current.copy(selectedTag = selectedTag, isFiltering = true)
        } else {
            RecipeListUiState.Loading(signedIn)
        }
        fetch()
    }

    /** Shows all recipes again. */
    fun clearFilter() = selectTag(null)

    private fun fetch() {
        loadJob?.cancel()
        val tag = selectedTag
        loadJob = viewModelScope.launch {
            _uiState.value = try {
                val recipes = repository.getRecipes(tag)
                if (tag == null) allTags = recipes.flatMap { it.tags }.distinct().sorted()
                // The selected tag stays offered even if no recipe has it any more, so it can be turned off.
                RecipeListUiState.Success(recipes, (allTags + listOfNotNull(tag)).distinct().sorted(), tag, canCreateRecipe = signedIn)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                // No automatic retry, also not after TooManyRequests: retrying
                // right away would only hit the limit again. The user retries.
                RecipeListUiState.Error(e.error, signedIn)
            }
        }
    }
}

private fun RecipeListUiState.withCanCreate(canCreate: Boolean): RecipeListUiState = when (this) {
    is RecipeListUiState.Loading -> copy(canCreateRecipe = canCreate)
    is RecipeListUiState.Success -> copy(canCreateRecipe = canCreate)
    is RecipeListUiState.Error -> copy(canCreateRecipe = canCreate)
}
