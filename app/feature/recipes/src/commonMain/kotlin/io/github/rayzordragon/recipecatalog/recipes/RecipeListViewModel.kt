package io.github.rayzordragon.recipecatalog.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.DraftRepository
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.inLabelOrder
import io.github.rayzordragon.recipecatalog.platform.AuthService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** How old the list may be when the user comes back to it before it reloads (RC-132). */
private val STALE_AFTER = 5.minutes

/**
 * A recipe form's changes that weren't saved before the app closed (RC-53).
 *
 * @param recipeId the recipe being edited, or null for a new recipe.
 * @param title the title as typed; may be blank.
 */
data class UnsavedDraft(val recipeId: String?, val title: String)

/**
 * What the list can be filtered by, shown as chips above it.
 *
 * @param tags every tag in use, in alphabetical order.
 * @param selectedTag the tag the list is filtered by, or null when it isn't.
 *   At most one of this and [selectedLabel] is set.
 * @param dietaryLabels every dietary label in use, as `DietaryLabel` codes in
 *   their list's order (RC-31).
 * @param selectedLabel the dietary label the list is filtered by, or null.
 */
data class RecipeFilters(
    val tags: List<String> = emptyList(),
    val selectedTag: String? = null,
    val dietaryLabels: List<String> = emptyList(),
    val selectedLabel: String? = null,
) {
    val isEmpty: Boolean get() = tags.isEmpty() && dietaryLabels.isEmpty()
}

/**
 * What the recipe list screen shows. [canCreateRecipe] is true while someone
 * is signed in: only then is "New recipe" offered (RC-45). [unsavedDrafts]
 * are the signed-in user's unsaved forms, offered to open or discard
 * whatever the list's own state (RC-53 AC2). [filters] stay on screen too, so
 * a filter that fails to load can be turned off or changed (RC-134); they're
 * empty until the unfiltered list has loaded once. [removalNotices] tell the
 * signed-in user about recipes that are going away and that theirs are made
 * from (RC-40), also in every state.
 */
sealed interface RecipeListUiState {
    val canCreateRecipe: Boolean
    val unsavedDrafts: List<UnsavedDraft>
    val filters: RecipeFilters
    val removalNotices: List<RemovalNotice>

    data class Loading(
        override val canCreateRecipe: Boolean = false,
        override val unsavedDrafts: List<UnsavedDraft> = emptyList(),
        override val filters: RecipeFilters = RecipeFilters(),
        override val removalNotices: List<RemovalNotice> = emptyList(),
    ) : RecipeListUiState

    /**
     * @param recipes the recipes to list: all of them, or those with
     *   [selectedTag] or [selectedLabel].
     * @param tags every tag in use, to filter by, in alphabetical order.
     * @param selectedTag the tag the list is filtered by, or null when it isn't.
     *   At most one of this and [selectedLabel] is set.
     * @param isFiltering true while the recipes for a newly picked filter load;
     *   the tags stay on screen meanwhile.
     * @param dietaryLabels every dietary label in use, to filter by, as
     *   `DietaryLabel` codes in their list's order (RC-31).
     * @param selectedLabel the dietary label the list is filtered by, or null.
     * @param isRefreshing true while a refresh the user asked for runs; the
     *   recipes stay on screen meanwhile (RC-132).
     * @param refreshError why that refresh failed, until the screen has said
     *   so and calls [RecipeListViewModel.refreshErrorShown].
     */
    data class Success(
        val recipes: List<Recipe>,
        val tags: List<String> = emptyList(),
        val selectedTag: String? = null,
        val isFiltering: Boolean = false,
        override val canCreateRecipe: Boolean = false,
        override val unsavedDrafts: List<UnsavedDraft> = emptyList(),
        val dietaryLabels: List<String> = emptyList(),
        val selectedLabel: String? = null,
        val isRefreshing: Boolean = false,
        val refreshError: DataError? = null,
        override val removalNotices: List<RemovalNotice> = emptyList(),
    ) : RecipeListUiState {
        override val filters: RecipeFilters get() = RecipeFilters(tags, selectedTag, dietaryLabels, selectedLabel)
    }

    /**
     * Loading failed because of [error]. Carries no message on purpose: the
     * screen picks a localized string resource for it.
     */
    data class Error(
        val error: DataError,
        override val canCreateRecipe: Boolean = false,
        override val unsavedDrafts: List<UnsavedDraft> = emptyList(),
        override val filters: RecipeFilters = RecipeFilters(),
        override val removalNotices: List<RemovalNotice> = emptyList(),
    ) : RecipeListUiState
}

/**
 * Loads the recipe list and exposes it as [uiState]. Starts loading when
 * created, and loads again, without a spinner, when the repository says the
 * recipes changed (a recipe was added). Filtering by tag ([selectTag]) or
 * dietary label ([selectLabel]), one at a time, asks the server for the
 * matching recipes; the tags and labels to pick from come from the
 * unfiltered list. Follows [authService] to offer "New recipe" only to
 * signed-in users, and to list that user's unsaved [drafts] (RC-53) and the
 * recipes going away that theirs are made from (RC-40). Those load with the
 * list; when they fail to, it keeps the ones it has and says nothing.
 *
 * The user can [refresh] the list, and it reloads by itself when they come
 * back to it after a while ([reloadIfStale]); if either fails, the recipes
 * stay (RC-132). [clock] tells how old the list is. It's the phone's own, since
 * a monotonic one stops while an Android phone sleeps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecipeListViewModel(
    private val repository: RecipeRepository,
    authService: AuthService,
    private val drafts: DraftRepository,
    private val clock: Clock = Clock.System,
) : ViewModel() {

    private val userId = MutableStateFlow(authService.currentUser()?.id)
    private val signedIn get() = userId.value != null
    private var unsaved: List<UnsavedDraft> = emptyList()
    private var removalNotices: List<RemovalNotice> = emptyList()
    private var noticesJob: Job? = null

    private val _uiState = MutableStateFlow<RecipeListUiState>(RecipeListUiState.Loading(signedIn))
    val uiState: StateFlow<RecipeListUiState> = _uiState.asStateFlow()

    private val userSubscription = authService.observeUser { user ->
        userId.value = user?.id
        _uiState.update { it.withAccount(signedIn, unsaved) }
    }

    private var loadJob: Job? = null

    /** When the list on screen came from the server. */
    private var loadedAt: Instant? = null
    private var selectedTag: String? = null
    private var selectedLabel: String? = null

    /** Every tag in the unfiltered list; kept while a filter is on. */
    private var allTags: List<String> = emptyList()

    /** Every dietary label in the unfiltered list; kept while a filter is on. */
    private var allLabels: List<String> = emptyList()

    init {
        load()
        viewModelScope.launch {
            repository.changes.collect {
                fetch()
                loadRemovalNotices()
            }
        }
        viewModelScope.launch {
            userId.collect {
                // Someone else's now, if anyone's.
                showRemovalNotices(emptyList())
                loadRemovalNotices()
            }
        }
        viewModelScope.launch { userId.drop(1).collect { userChanged() } }
        viewModelScope.launch {
            userId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else drafts.drafts(id) }.collect { list ->
                unsaved = list.map { UnsavedDraft(it.recipeId, it.title) }
                _uiState.update { it.withAccount(signedIn, unsaved) }
            }
        }
    }

    /** The recipes that are being deleted are listed only for their own cook (RC-54), so the list is another one now. */
    private fun userChanged() {
        updateList { state -> state.copy(recipes = state.recipes.filter { it.removalDate == null }) }
        val current = _uiState.value
        if (current is RecipeListUiState.Success && !current.isFiltering) {
            // Like reloadIfStale: nobody asked for it, so a failure keeps the list and says nothing.
            fetch { updateList { it.copy(isRefreshing = false) } }
        } else {
            fetch()
        }
    }

    override fun onCleared() {
        userSubscription.cancel()
    }

    /** Loads the recipes again with the current filter, for example from a retry button. */
    fun load() {
        _uiState.value = RecipeListUiState.Loading(signedIn, unsaved, currentFilters(), removalNotices)
        fetch()
        loadRemovalNotices()
    }

    /** Asks the server for the signed-in user's [removalNotices], if anyone is signed in. */
    private fun loadRemovalNotices() {
        noticesJob?.cancel()
        if (!signedIn) return
        noticesJob = viewModelScope.launch {
            try {
                showRemovalNotices(repository.getRemovalNotices())
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                // The next load asks again. The recipe itself says it too, and "Recipe updates" if they're on.
            }
        }
    }

    private fun showRemovalNotices(notices: List<RemovalNotice>) {
        removalNotices = notices
        _uiState.update {
            when (it) {
                is RecipeListUiState.Loading -> it.copy(removalNotices = notices)
                is RecipeListUiState.Success -> it.copy(removalNotices = notices)
                is RecipeListUiState.Error -> it.copy(removalNotices = notices)
            }
        }
    }

    /**
     * Loads the recipes again with the current filter, keeping the ones on
     * screen. A failure is told as [RecipeListUiState.Success.refreshError].
     * Does nothing unless a list is showing: the other states load or offer Retry.
     */
    fun refresh() {
        val current = _uiState.value as? RecipeListUiState.Success ?: return
        if (current.isFiltering || current.isRefreshing) return
        _uiState.value = current.copy(isRefreshing = true, refreshError = null)
        fetch { error -> updateList { it.copy(isRefreshing = false, refreshError = error) } }
        loadRemovalNotices()
    }

    /** The user has been told about the failed refresh. */
    fun refreshErrorShown() = updateList { it.copy(refreshError = null) }

    /**
     * Call when the user comes back to the list. Loads it again if it's at
     * least [STALE_AFTER] old, without showing so; if that fails, nothing
     * changes and the next return tries again.
     */
    fun reloadIfStale() {
        if (_uiState.value !is RecipeListUiState.Success || loadJob?.isActive == true) return
        val age = loadedAt?.let { clock.now() - it } ?: return
        // Less than nothing: the phone's clock was set back, so the age is unknown.
        if (age < STALE_AFTER && age >= Duration.ZERO) return
        fetch(onFailure = {})
        loadRemovalNotices()
    }

    private fun updateList(change: (RecipeListUiState.Success) -> RecipeListUiState.Success) {
        _uiState.update { if (it is RecipeListUiState.Success) change(it) else it }
    }

    /** Shows only the recipes tagged [tag], or all of them if it's already selected. */
    fun selectTag(tag: String) = filter(tag = tag.takeIf { it != selectedTag })

    /** Shows only the recipes with this dietary label, a `DietaryLabel` code, or all of them if it's already selected. */
    fun selectLabel(label: String) = filter(label = label.takeIf { it != selectedLabel })

    /** Shows all recipes again. */
    fun clearFilter() = filter()

    /** One filter at a time: the one not given is cleared. */
    private fun filter(tag: String? = null, label: String? = null) {
        selectedTag = tag
        selectedLabel = label
        val current = _uiState.value
        _uiState.value = if (current is RecipeListUiState.Success) {
            current.copy(selectedTag = tag, selectedLabel = label, isFiltering = true, isRefreshing = false, refreshError = null)
        } else {
            RecipeListUiState.Loading(signedIn, unsaved, currentFilters(), removalNotices)
        }
        fetch()
    }

    /** The filters to offer. The selected one stays offered even if no recipe matches it any more, so it can be turned off. */
    private fun currentFilters() = RecipeFilters(
        tags = (allTags + listOfNotNull(selectedTag)).distinct().sorted(),
        selectedTag = selectedTag,
        dietaryLabels = (allLabels + listOfNotNull(selectedLabel)).inLabelOrder(),
        selectedLabel = selectedLabel,
    )

    /** Drops the unsaved changes for [recipeId] (null: the new recipe). */
    fun discardDraft(recipeId: String?) {
        val user = userId.value ?: return
        viewModelScope.launch { drafts.deleteDraft(user, recipeId) }
    }

    /** Loads the recipes with the current filter, instead of any load still running. */
    private fun fetch(onFailure: (DataError) -> Unit = ::showError) {
        loadJob?.cancel()
        val tag = selectedTag
        val label = selectedLabel
        loadJob = viewModelScope.launch {
            try {
                val recipes = repository.getRecipes(tag, label)
                if (tag == null && label == null) {
                    allTags = recipes.flatMap { it.tags }.distinct().sorted()
                    allLabels = recipes.flatMap { it.dietaryLabels }.inLabelOrder()
                }
                loadedAt = clock.now()
                val filters = currentFilters()
                _uiState.value = RecipeListUiState.Success(
                    recipes,
                    filters.tags,
                    filters.selectedTag,
                    canCreateRecipe = signedIn,
                    unsavedDrafts = unsaved,
                    dietaryLabels = filters.dietaryLabels,
                    selectedLabel = filters.selectedLabel,
                    removalNotices = removalNotices,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                // No automatic retry, also not after TooManyRequests: retrying
                // right away would only hit the limit again. The user retries.
                onFailure(e.error)
            }
        }
    }

    private fun showError(error: DataError) {
        _uiState.value = RecipeListUiState.Error(error, signedIn, unsaved, currentFilters(), removalNotices)
    }
}

private fun RecipeListUiState.withAccount(canCreate: Boolean, drafts: List<UnsavedDraft>): RecipeListUiState = when (this) {
    is RecipeListUiState.Loading -> copy(canCreateRecipe = canCreate, unsavedDrafts = drafts)
    is RecipeListUiState.Success -> copy(canCreateRecipe = canCreate, unsavedDrafts = drafts)
    is RecipeListUiState.Error -> copy(canCreateRecipe = canCreate, unsavedDrafts = drafts)
}
