package io.github.rayzordragon.recipecatalog.recipes

import kotlinx.coroutines.flow.MutableSharedFlow
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.testing.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val pancakes = Recipe("a", "Pancakes", "Mix and fry.")
    private val english = LanguageLabel("en", "English")

    /** Returns whatever [result] produces for the requested id, and remembers the ids asked for. */
    private class FakeRepository(var result: (id: String) -> Recipe) : RecipeRepository {
        val requestedIds = mutableListOf<String>()

        override suspend fun getRecipes(tag: String?, dietaryLabel: String?): List<Recipe> = error("The detail doesn't load lists")

        override suspend fun getRecipe(id: String): Recipe {
            requestedIds += id
            return result(id)
        }

        override suspend fun createRecipe(recipe: Recipe, key: SaveKey): Recipe = error("The detail doesn't create recipes")

        override suspend fun updateRecipe(recipe: Recipe, key: SaveKey): Recipe = error("The detail doesn't edit recipes")

        override suspend fun addPhoto(recipeId: String, jpeg: ByteArray, altText: String?, key: String): RecipeImage =
            error("The detail doesn't add photos")

        override suspend fun arrangePhotos(recipeId: String, arrangement: RecipeImageArrangement) =
            error("The detail doesn't arrange photos")

        override val changes = MutableSharedFlow<Unit>()
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_recipeExists_showsLoadingThenRecipe() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }

        val viewModel = RecipeDetailViewModel("a", repository, FakeLanguageNames())

        assertEquals(RecipeDetailUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeDetailUiState.Success(pancakes, language = english, availableLanguages = listOf(english)), viewModel.uiState.value)
        assertEquals(listOf("a"), repository.requestedIds)
    }

    @Test
    fun refreshLanguageNames_appLanguageChanged_namesTheLanguageAgain() = runTest(dispatcher) {
        val names = FakeLanguageNames(appLanguage = "en-US")
        val viewModel = RecipeDetailViewModel("a", FakeRepository { pancakes }, names)
        advanceUntilIdle()
        names.appLanguage = "es"

        viewModel.refreshLanguageNames()

        assertEquals(LanguageLabel("en", "English", "Inglés"), (viewModel.uiState.value as RecipeDetailUiState.Success).language)
    }

    @Test
    fun init_spanishRecipe_namesItsLanguageInSpanishAndInTheAppLanguage() = runTest(dispatcher) {
        val sopa = Recipe("s", "Sopa de tortilla", language = "es")

        val viewModel = RecipeDetailViewModel("s", FakeRepository { sopa }, FakeLanguageNames(appLanguage = "en-US"))

        advanceUntilIdle()
        assertEquals(LanguageLabel("es", "Español", "Spanish"), (viewModel.uiState.value as RecipeDetailUiState.Success).language)
    }

    @Test
    fun init_recipeNotFound_showsNotFoundError() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.NotFound) }

        val viewModel = RecipeDetailViewModel("gone", repository, FakeLanguageNames())
        advanceUntilIdle()

        assertEquals(RecipeDetailUiState.Error(DataError.NotFound), viewModel.uiState.value)
    }

    @Test
    fun init_tooManyRequests_showsThatErrorWithoutRetrying() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.TooManyRequests) }

        val viewModel = RecipeDetailViewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()

        assertEquals(RecipeDetailUiState.Error(DataError.TooManyRequests), viewModel.uiState.value)
        assertEquals(1, repository.requestedIds.size)
    }

    @Test
    fun load_afterError_showsRecipe() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.Network) }
        val viewModel = RecipeDetailViewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()
        repository.result = { pancakes }

        viewModel.load()
        advanceUntilIdle()

        assertEquals(RecipeDetailUiState.Success(pancakes, language = english, availableLanguages = listOf(english)), viewModel.uiState.value)
    }

    @Test
    fun scaleTo_loadedRecipe_showsTheSameRecipeAtThatScale() = runTest(dispatcher) {
        val viewModel = RecipeDetailViewModel("a", FakeRepository { pancakes }, FakeLanguageNames())
        advanceUntilIdle()

        viewModel.scaleTo(RecipeScale.DOUBLE)

        assertEquals(RecipeDetailUiState.Success(pancakes, RecipeScale.DOUBLE, english, listOf(english)), viewModel.uiState.value)
    }

    @Test
    fun scaleTo_beforeTheRecipeLoads_changesNothing() = runTest(dispatcher) {
        val viewModel = RecipeDetailViewModel("a", FakeRepository { pancakes }, FakeLanguageNames())

        viewModel.scaleTo(RecipeScale.DOUBLE)

        assertEquals(RecipeDetailUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeDetailUiState.Success(pancakes, RecipeScale.ONE, english, listOf(english)), viewModel.uiState.value)
    }

    @Test
    fun init_newViewModelForARecipe_startsAtTheRecipeAsWritten() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }
        val first = RecipeDetailViewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()
        first.scaleTo(RecipeScale.TRIPLE)

        val reopened = RecipeDetailViewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()

        assertEquals(RecipeScale.ONE, (reopened.uiState.value as RecipeDetailUiState.Success).scale)
    }

    @Test
    fun changes_recipeEdited_reloadsItInPlaceKeepingTheScale() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }
        val viewModel = RecipeDetailViewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()
        viewModel.scaleTo(RecipeScale.DOUBLE)
        repository.result = { pancakes.copy(title = "Fluffy Pancakes", version = 2) }

        repository.changes.emit(Unit)
        advanceUntilIdle()

        val expected = RecipeDetailUiState.Success(pancakes.copy(title = "Fluffy Pancakes", version = 2), RecipeScale.DOUBLE, english, listOf(english))
        assertEquals(expected, viewModel.uiState.value)
    }

    @Test
    fun init_translatedRecipe_namesEveryLanguageItCanBeReadIn() = runTest(dispatcher) {
        val translated = pancakes.copy(translationLanguages = listOf("es"))

        val viewModel = RecipeDetailViewModel("a", FakeRepository { translated }, FakeLanguageNames())

        advanceUntilIdle()
        val languages = (viewModel.uiState.value as RecipeDetailUiState.Success).availableLanguages
        assertEquals(listOf(english, LanguageLabel("es", "Español", "Spanish")), languages)
    }

    @Test
    fun init_languageThePhoneCantName_leavesItOutInsteadOfShowingItsCode() = runTest(dispatcher) {
        val translated = pancakes.copy(translationLanguages = listOf("es", "xx"))

        val viewModel = RecipeDetailViewModel("a", FakeRepository { translated }, FakeLanguageNames())

        advanceUntilIdle()
        val languages = (viewModel.uiState.value as RecipeDetailUiState.Success).availableLanguages
        assertEquals(listOf("English", "Español"), languages.map { it.name })
    }

    @Test
    fun changes_translationAdded_namesItsLanguageToo() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }
        val viewModel = RecipeDetailViewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()
        repository.result = { pancakes.copy(translationLanguages = listOf("fil")) }

        repository.changes.emit(Unit)
        advanceUntilIdle()

        val languages = (viewModel.uiState.value as RecipeDetailUiState.Success).availableLanguages
        assertEquals(listOf("English", "Filipino"), languages.map { it.name })
    }
}
