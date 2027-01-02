package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.testing.FakeDraftRepository
import io.github.rayzordragon.recipecatalog.data.RecipeDraft
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.SignInResult
import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeListViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val drafts = FakeDraftRepository()
    private val recipes = listOf(Recipe("a", "Pancakes", "Mix and fry."))

    private val cake = Recipe("cake", "Cake", "", tags = listOf("dessert"))
    private val soup = Recipe("soup", "Soup", "", tags = listOf("dinner", "winter"))
    private val pie = Recipe("pie", "Pie", "", tags = listOf("dessert", "dinner"))

    /**
     * Returns whatever [result] produces for the requested tag, so a test can
     * switch between failing and succeeding. With a dietary label it picks from
     * [labeled] instead, if given. Remembers the tags and labels asked for.
     */
    private class FakeRepository(
        private val labeled: List<Recipe>? = null,
        var result: (tag: String?) -> List<Recipe>,
    ) : RecipeRepository {
        var calls = 0
        val requestedTags = mutableListOf<String?>()
        val requestedLabels = mutableListOf<String?>()
        override suspend fun getRecipes(tag: String?, dietaryLabel: String?): List<Recipe> {
            calls++
            requestedTags += tag
            requestedLabels += dietaryLabel
            val recipes = if (dietaryLabel != null && labeled != null) labeled else result(tag)
            return recipes.filter { dietaryLabel == null || dietaryLabel in it.dietaryLabels }
        }

        override suspend fun getRecipe(id: String, version: Int?): Recipe = error("The list doesn't load single recipes")

        override suspend fun getTranslation(recipeId: String, language: String): TranslatedRecipe = error("The list doesn't translate recipes")

        override suspend fun copyRecipe(id: String, key: SaveKey): Recipe = error("The list doesn't copy recipes")

        /** What [getRemovalNotices] answers with. */
        var notices: () -> List<RemovalNotice> = { emptyList() }

        override suspend fun getRemovalNotices() = notices()

        override suspend fun saveLinkedCopy(recipeId: String, linkedId: String): Recipe = error("The list doesn't copy recipes")

        override suspend fun deleteRecipe(id: String, withNotice: Boolean): Recipe? = error("The list doesn't delete recipes")

        override suspend fun keepRecipe(id: String): Recipe = error("The list doesn't delete recipes")

        override suspend fun createRecipe(recipe: Recipe, key: SaveKey): Recipe = error("The list doesn't create recipes")

        override suspend fun updateRecipe(recipe: Recipe, key: SaveKey): Recipe = error("The list doesn't edit recipes")

        override suspend fun addPhoto(recipeId: String, jpeg: ByteArray, altText: String?, key: String): RecipeImage =
            error("The list doesn't add photos")

        override suspend fun arrangePhotos(recipeId: String, arrangement: RecipeImageArrangement) =
            error("The list doesn't arrange photos")

        override val changes = MutableSharedFlow<Unit>()
    }

    /** Filters like the server does. */
    private fun serverWith(vararg recipes: Recipe) =
        FakeRepository { tag -> recipes.filter { tag == null || tag in it.tags } }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_repositoryReturnsRecipes_showsLoadingThenRecipes() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }

        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)

        assertEquals(RecipeListUiState.Loading(), viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
    }

    @Test
    fun init_repositoryThrows_showsError() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.Network) }

        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Error(DataError.Network), viewModel.uiState.value)
    }

    @Test
    fun init_tooManyRequests_showsThatErrorWithoutRetrying() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.TooManyRequests) }

        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Error(DataError.TooManyRequests), viewModel.uiState.value)
        assertEquals(1, repository.calls)
    }

    @Test
    fun load_afterAnError_showsLoadingThenRecipes() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.Network) }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        repository.result = { recipes }

        viewModel.load()

        assertEquals(RecipeListUiState.Loading(), viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
        assertEquals(2, repository.calls)
    }

    @Test
    fun init_recipesHaveTags_offersEachTagOnceInOrder() = runTest(dispatcher) {
        val repository = serverWith(cake, soup, pie)

        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()

        assertEquals(
            RecipeListUiState.Success(listOf(cake, soup, pie), tags = listOf("dessert", "dinner", "winter")),
            viewModel.uiState.value,
        )
    }

    @Test
    fun selectTag_tag_asksTheServerAndShowsOnlyItsRecipes() = runTest(dispatcher) {
        val repository = serverWith(cake, soup, pie)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()

        viewModel.selectTag("dessert")
        advanceUntilIdle()

        assertEquals(listOf(null, "dessert"), repository.requestedTags)
        assertEquals(
            RecipeListUiState.Success(listOf(cake, pie), tags = listOf("dessert", "dinner", "winter"), selectedTag = "dessert"),
            viewModel.uiState.value,
        )
    }

    @Test
    fun selectTag_whileLoading_keepsTheTagsAndMarksItFiltering() = runTest(dispatcher) {
        val viewModel = RecipeListViewModel(serverWith(cake, soup), FakeAuthService(), drafts)
        advanceUntilIdle()

        viewModel.selectTag("winter")

        assertEquals(
            RecipeListUiState.Success(listOf(cake, soup), listOf("dessert", "dinner", "winter"), "winter", isFiltering = true),
            viewModel.uiState.value,
        )
    }

    @Test
    fun selectTag_theSelectedTagAgain_showsAllRecipes() = runTest(dispatcher) {
        val viewModel = RecipeListViewModel(serverWith(cake, soup), FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectTag("dessert")
        advanceUntilIdle()

        viewModel.selectTag("dessert")
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Success(listOf(cake, soup), listOf("dessert", "dinner", "winter")), viewModel.uiState.value)
    }

    @Test
    fun clearFilter_afterFilteringToNothing_showsAllRecipes() = runTest(dispatcher) {
        val repository = serverWith(cake)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        repository.result = { tag -> if (tag == null) listOf(cake) else emptyList() }
        viewModel.selectTag("dessert")
        advanceUntilIdle()

        viewModel.clearFilter()
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Success(listOf(cake), listOf("dessert")), viewModel.uiState.value)
    }

    @Test
    fun load_whileFiltered_reloadsTheSameFilter() = runTest(dispatcher) {
        val repository = serverWith(cake, soup)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectTag("dinner")
        advanceUntilIdle()

        viewModel.load()
        advanceUntilIdle()

        assertEquals(listOf(null, "dinner", "dinner"), repository.requestedTags)
    }

    @Test
    fun init_signedIn_offersNewRecipe() = runTest(dispatcher) {
        val authService = FakeAuthService(user = AuthUser("ada", "Ada", null))

        val viewModel = RecipeListViewModel(FakeRepository { recipes }, authService, drafts)

        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canCreateRecipe)
    }

    @Test
    fun init_signedOut_doesNotOfferNewRecipe() = runTest(dispatcher) {
        val viewModel = RecipeListViewModel(FakeRepository { recipes }, FakeAuthService(), drafts)

        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.canCreateRecipe)
    }

    @Test
    fun observeUser_signsOutWhileOpen_stopsOfferingNewRecipe() = runTest(dispatcher) {
        val authService = FakeAuthService(user = AuthUser("ada", "Ada", null))
        val viewModel = RecipeListViewModel(FakeRepository { recipes }, authService, drafts)
        advanceUntilIdle()

        authService.endSession()

        assertEquals(RecipeListUiState.Success(recipes, canCreateRecipe = false), viewModel.uiState.value)
    }

    @Test
    fun changes_recipeAdded_loadsAgainWithoutASpinner() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        val added = recipes + Recipe("b", "Soup")
        repository.result = { added }

        repository.changes.emit(Unit)

        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeListUiState.Success(added), viewModel.uiState.value)
        assertEquals(2, repository.calls)
    }

    // Dietary labels (RC-31).

    private val salad = Recipe("salad", "Salad", tags = listOf("dinner"), dietaryLabels = listOf("vegan", "nut-free"))
    private val omelette = Recipe("omelette", "Omelette", dietaryLabels = listOf("vegetarian", "nut-free"))

    @Test
    fun init_recipesHaveLabels_offersEachOnceInTheListsOrder() = runTest(dispatcher) {
        val viewModel = RecipeListViewModel(serverWith(omelette, salad), FakeAuthService(), drafts)

        advanceUntilIdle()

        val state = viewModel.uiState.value as RecipeListUiState.Success
        assertEquals(listOf("vegan", "vegetarian", "nut-free"), state.dietaryLabels)
        assertEquals(null, state.selectedLabel)
    }

    @Test
    fun selectLabel_label_asksTheServerAndShowsOnlyItsRecipes() = runTest(dispatcher) {
        val repository = serverWith(omelette, salad)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()

        viewModel.selectLabel("vegan")
        advanceUntilIdle()

        assertEquals(listOf(null, "vegan"), repository.requestedLabels)
        assertEquals(
            RecipeListUiState.Success(
                listOf(salad),
                tags = listOf("dinner"),
                dietaryLabels = listOf("vegan", "vegetarian", "nut-free"),
                selectedLabel = "vegan",
            ),
            viewModel.uiState.value,
        )
    }

    @Test
    fun selectLabel_whileATagIsSelected_replacesIt() = runTest(dispatcher) {
        val repository = serverWith(omelette, salad)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectTag("dinner")
        advanceUntilIdle()

        viewModel.selectLabel("vegetarian")
        advanceUntilIdle()

        val state = viewModel.uiState.value as RecipeListUiState.Success
        assertEquals(listOf(omelette), state.recipes)
        assertEquals(null to "vegetarian", state.selectedTag to state.selectedLabel)
        assertEquals(null to "vegetarian", repository.requestedTags.last() to repository.requestedLabels.last())
    }

    @Test
    fun selectTag_whileALabelIsSelected_replacesIt() = runTest(dispatcher) {
        val viewModel = RecipeListViewModel(serverWith(omelette, salad), FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectLabel("vegetarian")
        advanceUntilIdle()

        viewModel.selectTag("dinner")
        advanceUntilIdle()

        val state = viewModel.uiState.value as RecipeListUiState.Success
        assertEquals(listOf(salad), state.recipes)
        assertEquals("dinner" to null, state.selectedTag to state.selectedLabel)
    }

    @Test
    fun selectLabel_theSelectedLabelAgain_showsAllRecipes() = runTest(dispatcher) {
        val viewModel = RecipeListViewModel(serverWith(omelette, salad), FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectLabel("vegan")
        advanceUntilIdle()

        viewModel.selectLabel("vegan")
        advanceUntilIdle()

        val state = viewModel.uiState.value as RecipeListUiState.Success
        assertEquals(listOf(omelette, salad), state.recipes)
        assertEquals(null, state.selectedLabel)
    }

    @Test
    fun selectLabel_noRecipeHasItAnyMore_keepsOfferingItUntilCleared() = runTest(dispatcher) {
        val repository = FakeRepository(labeled = emptyList()) { listOf(salad) }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()

        viewModel.selectLabel("vegan")
        advanceUntilIdle()

        val state = viewModel.uiState.value as RecipeListUiState.Success
        assertEquals(emptyList(), state.recipes)
        assertEquals(listOf("vegan", "nut-free"), state.dietaryLabels)
        viewModel.clearFilter()
        advanceUntilIdle()
        assertEquals(listOf(salad), (viewModel.uiState.value as RecipeListUiState.Success).recipes)
    }

    // A filter that fails to load (RC-134).

    private val saladFilters = RecipeFilters(tags = listOf("dinner"), dietaryLabels = listOf("vegan", "nut-free"))

    /** A list that loaded [salad], and whose server can't be reached any more. */
    private fun unreachableAfterLoading() = serverWith(salad).also { repository ->
        val loaded = repository.result
        repository.result = { tag -> if (repository.calls == 1) loaded(tag) else throw DataException(DataError.Network) }
    }

    @Test
    fun selectLabel_failsToLoad_keepsTheFiltersWithItSelected() = runTest(dispatcher) {
        val viewModel = RecipeListViewModel(unreachableAfterLoading(), FakeAuthService(), drafts)
        advanceUntilIdle()

        viewModel.selectLabel("vegan")
        advanceUntilIdle()

        assertEquals(
            RecipeListUiState.Error(DataError.Network, filters = saladFilters.copy(selectedLabel = "vegan")),
            viewModel.uiState.value,
        )
    }

    @Test
    fun selectTag_failsToLoad_keepsTheFiltersWithItSelected() = runTest(dispatcher) {
        val viewModel = RecipeListViewModel(unreachableAfterLoading(), FakeAuthService(), drafts)
        advanceUntilIdle()

        viewModel.selectTag("dinner")
        advanceUntilIdle()

        assertEquals(
            RecipeListUiState.Error(DataError.Network, filters = saladFilters.copy(selectedTag = "dinner")),
            viewModel.uiState.value,
        )
    }

    @Test
    fun selectLabel_theFailedLabelAgain_requestsAllRecipes() = runTest(dispatcher) {
        val repository = unreachableAfterLoading()
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectLabel("vegan")
        advanceUntilIdle()
        repository.result = { listOf(salad) }

        viewModel.selectLabel("vegan")
        advanceUntilIdle()

        assertEquals(listOf(null, "vegan", null), repository.requestedLabels)
        assertEquals(
            RecipeListUiState.Success(listOf(salad), tags = listOf("dinner"), dietaryLabels = listOf("vegan", "nut-free")),
            viewModel.uiState.value,
        )
    }

    @Test
    fun selectTag_afterALabelFailed_requestsTheTagAndKeepsTheFiltersMeanwhile() = runTest(dispatcher) {
        val repository = unreachableAfterLoading()
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectLabel("vegan")
        advanceUntilIdle()

        viewModel.selectTag("dinner")

        assertEquals(RecipeListUiState.Loading(filters = saladFilters.copy(selectedTag = "dinner")), viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals("dinner" to null, repository.requestedTags.last() to repository.requestedLabels.last())
    }

    @Test
    fun load_afterAFilterFailed_requestsItAgainAndShowsItsRecipes() = runTest(dispatcher) {
        val repository = unreachableAfterLoading()
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectLabel("vegan")
        advanceUntilIdle()
        repository.result = { listOf(salad) }

        viewModel.load()

        assertEquals(RecipeListUiState.Loading(filters = saladFilters.copy(selectedLabel = "vegan")), viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(listOf(null, "vegan", "vegan"), repository.requestedLabels)
        assertEquals(
            RecipeListUiState.Success(
                listOf(salad),
                tags = listOf("dinner"),
                dietaryLabels = listOf("vegan", "nut-free"),
                selectedLabel = "vegan",
            ),
            viewModel.uiState.value,
        )
    }

    @Test
    fun load_afterTurningTheFilterOffFailedToo_requestsAllRecipes() = runTest(dispatcher) {
        val repository = unreachableAfterLoading()
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectLabel("vegan")
        advanceUntilIdle()
        viewModel.selectLabel("vegan")
        advanceUntilIdle()
        assertEquals(RecipeListUiState.Error(DataError.Network, filters = saladFilters), viewModel.uiState.value)

        viewModel.load()
        advanceUntilIdle()

        assertEquals(listOf(null, "vegan", null, null), repository.requestedLabels)
    }

    // Unsaved drafts (RC-53).

    @Test
    fun init_signedInWithDrafts_listsThatUsersDrafts() = runTest(dispatcher) {
        drafts.saveDraft("ada", RecipeDraft(null, "Bread", "{}"))
        drafts.saveDraft("bob", RecipeDraft("a", "Pancakes", "{}"))

        val viewModel = RecipeListViewModel(FakeRepository { recipes }, FakeAuthService(user = AuthUser("ada", "Ada", null)), drafts)
        advanceUntilIdle()

        assertEquals(listOf(UnsavedDraft(null, "Bread")), viewModel.uiState.value.unsavedDrafts)
    }

    @Test
    fun init_listFailsToLoad_stillListsTheDrafts() = runTest(dispatcher) {
        drafts.saveDraft("ada", RecipeDraft(null, "Bread", "{}"))
        val repository = FakeRepository { throw DataException(DataError.Network) }

        val viewModel = RecipeListViewModel(repository, FakeAuthService(user = AuthUser("ada", "Ada", null)), drafts)
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Error(DataError.Network, canCreateRecipe = true, unsavedDrafts = listOf(UnsavedDraft(null, "Bread"))), viewModel.uiState.value)
    }

    @Test
    fun observeUser_signsOutWhileOpen_listsNoDrafts() = runTest(dispatcher) {
        drafts.saveDraft("ada", RecipeDraft(null, "Bread", "{}"))
        val authService = FakeAuthService(user = AuthUser("ada", "Ada", null))
        val viewModel = RecipeListViewModel(FakeRepository { recipes }, authService, drafts)
        advanceUntilIdle()

        authService.endSession()
        advanceUntilIdle()

        assertEquals(emptyList(), viewModel.uiState.value.unsavedDrafts)
    }

    @Test
    fun discardDraft_listedDraft_removesIt() = runTest(dispatcher) {
        drafts.saveDraft("ada", RecipeDraft(null, "Bread", "{}"))
        drafts.saveDraft("ada", RecipeDraft("a", "Pancakes", "{}"))
        val viewModel = RecipeListViewModel(FakeRepository { recipes }, FakeAuthService(user = AuthUser("ada", "Ada", null)), drafts)
        advanceUntilIdle()

        viewModel.discardDraft(null)
        advanceUntilIdle()

        assertEquals(listOf(UnsavedDraft("a", "Pancakes")), viewModel.uiState.value.unsavedDrafts)
        assertEquals(listOf("a"), drafts.draftsOf("ada").map { it.recipeId })
    }

    // Refreshing (RC-132).

    private class FakeClock : Clock {
        private var now = Instant.parse("2027-01-01T12:00:00Z")
        override fun now() = now
        fun advance(time: Duration) {
            now += time
        }
    }

    private val clock = FakeClock()

    @Test
    fun refresh_recipeAddedElsewhere_keepsTheListThenShowsIt() = runTest(dispatcher) {
        val repository = serverWith(cake)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        repository.result = { listOf(cake, pie) }

        viewModel.refresh()

        assertEquals(
            RecipeListUiState.Success(listOf(cake), tags = listOf("dessert"), isRefreshing = true),
            viewModel.uiState.value,
        )
        advanceUntilIdle()
        assertEquals(
            RecipeListUiState.Success(listOf(cake, pie), tags = listOf("dessert", "dinner")),
            viewModel.uiState.value,
        )
    }

    @Test
    fun refresh_tagSelected_keepsTheFilter() = runTest(dispatcher) {
        val repository = serverWith(cake, soup)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectTag("dessert")
        advanceUntilIdle()
        repository.result = { tag -> listOf(cake, soup, pie).filter { tag == null || tag in it.tags } }

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(null, "dessert", "dessert"), repository.requestedTags)
        assertEquals(
            RecipeListUiState.Success(listOf(cake, pie), tags = listOf("dessert", "dinner", "winter"), selectedTag = "dessert"),
            viewModel.uiState.value,
        )
    }

    @Test
    fun refresh_labelSelected_keepsTheFilter() = runTest(dispatcher) {
        val repository = serverWith(salad)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.selectLabel("vegan")
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(null, "vegan", "vegan"), repository.requestedLabels)
        assertEquals("vegan", viewModel.uiState.value.filters.selectedLabel)
    }

    @Test
    fun refresh_fails_keepsTheRecipesAndSaysWhyWithoutRetrying() = runTest(dispatcher) {
        listOf(DataError.Network, DataError.Server, DataError.TooManyRequests).forEach { error ->
            val repository = FakeRepository { recipes }
            val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
            advanceUntilIdle()
            repository.result = { throw DataException(error) }

            viewModel.refresh()
            advanceUntilIdle()

            assertEquals(RecipeListUiState.Success(recipes, refreshError = error), viewModel.uiState.value)
            assertEquals(2, repository.calls)
        }
    }

    @Test
    fun refresh_afterAFailedOne_loadsAgainAndDropsTheError() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        repository.result = { throw DataException(DataError.Network) }
        viewModel.refresh()
        advanceUntilIdle()
        repository.result = { recipes }

        viewModel.refresh()

        assertEquals(RecipeListUiState.Success(recipes, isRefreshing = true), viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
    }

    @Test
    fun refresh_alreadyRefreshing_asksTheServerOnce() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()

        viewModel.refresh()
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(2, repository.calls)
    }

    @Test
    fun refresh_listFailedToLoad_doesNothing() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.Network) }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(1, repository.calls)
        assertEquals(RecipeListUiState.Error(DataError.Network), viewModel.uiState.value)
    }

    @Test
    fun selectTag_whileRefreshing_showsTheFilterLoadingInstead() = runTest(dispatcher) {
        val repository = serverWith(cake, soup)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        viewModel.refresh()

        viewModel.selectTag("dessert")

        val state = viewModel.uiState.value as RecipeListUiState.Success
        assertTrue(state.isFiltering)
        assertFalse(state.isRefreshing)
    }

    @Test
    fun refreshErrorShown_afterAFailedRefresh_dropsTheError() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()
        repository.result = { throw DataException(DataError.Network) }
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.refreshErrorShown()

        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
    }

    @Test
    fun reloadIfStale_loadedFiveMinutesAgo_loadsAgainWithoutShowingSo() = runTest(dispatcher) {
        val repository = serverWith(cake)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts, clock)
        advanceUntilIdle()
        val before = viewModel.uiState.value
        repository.result = { listOf(cake, pie) }
        clock.advance(5.minutes)

        viewModel.reloadIfStale()

        assertEquals(before, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(
            RecipeListUiState.Success(listOf(cake, pie), tags = listOf("dessert", "dinner")),
            viewModel.uiState.value,
        )
    }

    @Test
    fun reloadIfStale_loadedLessThanFiveMinutesAgo_asksNothing() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts, clock)
        advanceUntilIdle()
        clock.advance(5.minutes - 1.seconds)

        viewModel.reloadIfStale()
        advanceUntilIdle()

        assertEquals(1, repository.calls)
    }

    @Test
    fun reloadIfStale_refreshedSince_countsFromTheRefresh() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts, clock)
        advanceUntilIdle()
        clock.advance(4.minutes)
        viewModel.refresh()
        advanceUntilIdle()
        clock.advance(4.minutes)

        viewModel.reloadIfStale()
        advanceUntilIdle()

        assertEquals(2, repository.calls)
    }

    @Test
    fun reloadIfStale_clockSetBack_loadsAgain() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts, clock)
        advanceUntilIdle()
        clock.advance(-60.minutes)

        viewModel.reloadIfStale()
        advanceUntilIdle()

        assertEquals(2, repository.calls)
    }

    @Test
    fun reloadIfStale_fails_changesNothingAndTriesAgainNextTime() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts, clock)
        advanceUntilIdle()
        repository.result = { throw DataException(DataError.Network) }
        clock.advance(5.minutes)

        viewModel.reloadIfStale()
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
        assertEquals(2, repository.calls)
        viewModel.reloadIfStale()
        advanceUntilIdle()
        assertEquals(3, repository.calls)
    }

    @Test
    fun reloadIfStale_listFailedToLoad_leavesRetryToTheUser() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.Network) }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts, clock)
        advanceUntilIdle()
        clock.advance(5.minutes)

        viewModel.reloadIfStale()
        advanceUntilIdle()

        assertEquals(1, repository.calls)
    }

    @Test
    fun reloadIfStale_tagSelected_keepsTheFilter() = runTest(dispatcher) {
        val repository = serverWith(cake, soup)
        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts, clock)
        advanceUntilIdle()
        viewModel.selectTag("dessert")
        advanceUntilIdle()
        clock.advance(5.minutes)

        viewModel.reloadIfStale()
        advanceUntilIdle()

        assertEquals(listOf(null, "dessert", "dessert"), repository.requestedTags)
    }

    // Recipes that are going away (RC-40).

    private val creamNotice =
        RemovalNotice(RecipeReference("cream", "Pastry Cream"), "2027-01-31", listOf(RecipeReference("tart", "Fruit Tart")))
    private val grace = AuthUser("grace", "Grace", "grace@example.com")

    @Test
    fun init_signedInWithARecipeGoingAway_showsTheNotice() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }.apply { notices = { listOf(creamNotice) } }

        val viewModel = RecipeListViewModel(repository, FakeAuthService(user = grace), drafts)
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Success(recipes, canCreateRecipe = true, removalNotices = listOf(creamNotice)), viewModel.uiState.value)
    }

    @Test
    fun init_listFailsToLoad_showsTheNoticeAnyway() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.Server) }.apply { notices = { listOf(creamNotice) } }

        val viewModel = RecipeListViewModel(repository, FakeAuthService(user = grace), drafts)
        advanceUntilIdle()

        assertEquals(listOf(creamNotice), viewModel.uiState.value.removalNotices)
    }

    @Test
    fun init_signedOut_asksForNoNotices() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }.apply { notices = { error("Nobody is signed in") } }

        val viewModel = RecipeListViewModel(repository, FakeAuthService(), drafts)
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
    }

    @Test
    fun changes_linkRemoved_clearsTheNotice() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }.apply { notices = { listOf(creamNotice) } }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(user = grace), drafts)
        advanceUntilIdle()
        repository.notices = { emptyList() }

        repository.changes.emit(Unit)
        advanceUntilIdle()

        assertEquals(emptyList(), viewModel.uiState.value.removalNotices)
    }

    @Test
    fun refresh_noticesFailToLoad_keepsThemAndSaysNothing() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }.apply { notices = { listOf(creamNotice) } }
        val viewModel = RecipeListViewModel(repository, FakeAuthService(user = grace), drafts)
        advanceUntilIdle()
        repository.notices = { throw DataException(DataError.Server) }

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Success(recipes, canCreateRecipe = true, removalNotices = listOf(creamNotice)), viewModel.uiState.value)
    }

    @Test
    fun signOut_noticeShowing_takesItAway() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }.apply { notices = { listOf(creamNotice) } }
        val authService = FakeAuthService(user = grace)
        val viewModel = RecipeListViewModel(repository, authService, drafts)
        advanceUntilIdle()

        authService.signOut()
        advanceUntilIdle()

        assertEquals(emptyList(), viewModel.uiState.value.removalNotices)
    }

    // The cook's own recipes that are being deleted (RC-54).

    private val going = Recipe("going", "Crêpes", removalDate = "2027-01-31")

    @Test
    fun signOut_ownRecipeGoingAway_hidesItAtOnceEvenIfReloadingFails() = runTest(dispatcher) {
        val repository = FakeRepository { recipes + going }
        val authService = FakeAuthService(user = grace)
        val viewModel = RecipeListViewModel(repository, authService, drafts)
        advanceUntilIdle()
        repository.result = { throw DataException(DataError.Network) }

        authService.signOut()
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
    }

    @Test
    fun signIn_ownRecipeGoingAway_loadsItWithTheList() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }
        val authService = FakeAuthService(result = { SignInResult.SignedIn(grace) })
        val viewModel = RecipeListViewModel(repository, authService, drafts)
        advanceUntilIdle()
        repository.result = { recipes + going }

        authService.signIn(AuthProvider.Google)
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Success(recipes + going, canCreateRecipe = true), viewModel.uiState.value)
    }
}
