package io.github.rayzordragon.recipecatalog.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.DraftRepository
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.platform.AuthService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * A recipe form's changes that weren't saved before the app closed (RC-53).
 *
 * @param recipeId the recipe being edited, or null for a new recipe.
 * @param title the title as typed; may be blank.
 */
data class UnsavedDraft(val recipeId: String?, val title: String)

/**
 * What the recipe list screen shows. [canCreateRecipe] is true while someone
 * is signed in: only then is "New recipe" offered (RC-45). [unsavedDrafts]
 * are the signed-in user's unsaved forms, offered to open or discard
 * whatever the list's own state (RC-53 AC2).
 */
sealed interface RecipeListUiState {
    val canCreateRecipe: Boolean
    val unsavedDrafts: List<UnsavedDraft>

    data class Loading(
        override val canCreateRecipe: Boolean = false,
        override val unsavedDrafts: List<UnsavedDraft> = emptyList(),
    ) : RecipeListUiState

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
        override val unsavedDrafts: List<UnsavedDraft> = emptyList(),
    ) : RecipeListUiState

    /**
     * Loading failed because of [error]. Carries no message on purpose: the
     * screen picks a localized string resource for it.
     */
    data class Error(
        val error: DataError,
        override val canCreateRecipe: Boolean = false,
        override val unsavedDrafts: List<UnsavedDraft> = emptyList(),
    ) : RecipeListUiState
}

/**
 * Loads the recipe list and exposes it as [uiState]. Starts loading when
 * created, and loads again, without a spinner, when the repository says the
 * recipes changed (a recipe was added). Filtering by tag ([selectTag]) asks
 * the server for that tag's recipes; the tags to pick from come from the
 * unfiltered list. Follows [authService] to offer "New recipe" only to
 * signed-in users, and to list that user's unsaved [drafts] (RC-53).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecipeListViewModel(
    private val repository: RecipeRepository,
    authService: AuthService,
    private val drafts: DraftRepository,
) : ViewModel() {

    private val userId = MutableStateFlow(authService.currentUser()?.id)
    private val signedIn get() = userId.value != null
    private var unsaved: List<UnsavedDraft> = emptyList()

    private val _uiState = MutableStateFlow<RecipeListUiState>(RecipeListUiState.Loading(signedIn))
    val uiState: StateFlow<RecipeListUiState> = _uiState.asStateFlow()

    private val userSubscription = authService.observeUser { user ->
        userId.value = user?.id
        _uiState.update { it.withAccount(signedIn, unsaved) }
    }

    private var loadJob: Job? = null
    private var selectedTag: String? = null

    /** Every tag in the unfiltered list; kept while a filter is on. */
    private var allTags: List<String> = emptyList()

    init {
        load()
        viewModelScope.launch { repository.changes.collect { fetch() } }
        viewModelScope.launch {
            userId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else drafts.drafts(id) }.collect { list ->
                unsaved = list.map { UnsavedDraft(it.recipeId, it.title) }
                _uiState.update { it.withAccount(signedIn, unsaved) }
            }
        }
    }

    override fun onCleared() {
        userSubscription.cancel()
    }

    /** Loads the recipes again with the current filter, for example from a retry button. */
    fun load() {
        _uiState.value = RecipeListUiState.Loading(signedIn, unsaved)
        fetch()
    }

    /** Shows only the recipes tagged [tag], or all of them if [tag] is null or already selected. */
    fun selectTag(tag: String?) {
        selectedTag = tag.takeIf { it != selectedTag }
        val current = _uiState.value
        _uiState.value = if (current is RecipeListUiState.Success) {
            current.copy(selectedTag = selectedTag, isFiltering = true)
        } else {
            RecipeListUiState.Loading(signedIn, unsaved)
        }
        fetch()
    }

    /** Shows all recipes again. */
    fun clearFilter() = selectTag(null)

    /** Drops the unsaved changes for [recipeId] (null: the new recipe). */
    fun discardDraft(recipeId: String?) {
        val user = userId.value ?: return
        viewModelScope.launch { drafts.deleteDraft(user, recipeId) }
    }

    private fun fetch() {
        loadJob?.cancel()
        val tag = selectedTag
        loadJob = viewModelScope.launch {
            _uiState.value = try {
                val recipes = repository.getRecipes(tag)
                if (tag == null) allTags = recipes.flatMap { it.tags }.distinct().sorted()
                // The selected tag stays offered even if no recipe has it any more, so it can be turned off.
                RecipeListUiState.Success(
                    recipes,
                    (allTags + listOfNotNull(tag)).distinct().sorted(),
                    tag,
                    canCreateRecipe = signedIn,
                    unsavedDrafts = unsaved,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                // No automatic retry, also not after TooManyRequests: retrying
                // right away would only hit the limit again. The user retries.
                RecipeListUiState.Error(e.error, signedIn, unsaved)
            }
        }
    }
}

private fun RecipeListUiState.withAccount(canCreate: Boolean, drafts: List<UnsavedDraft>): RecipeListUiState = when (this) {
    is RecipeListUiState.Loading -> copy(canCreateRecipe = canCreate, unsavedDrafts = drafts)
    is RecipeListUiState.Success -> copy(canCreateRecipe = canCreate, unsavedDrafts = drafts)
    is RecipeListUiState.Error -> copy(canCreateRecipe = canCreate, unsavedDrafts = drafts)
}
