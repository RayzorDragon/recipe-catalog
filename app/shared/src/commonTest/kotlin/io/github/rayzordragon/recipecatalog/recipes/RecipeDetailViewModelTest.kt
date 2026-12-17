package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    /** Returns whatever [result] produces for the requested id, and remembers the ids asked for. */
    private class FakeRepository(var result: (id: String) -> Recipe) : RecipeRepository {
        val requestedIds = mutableListOf<String>()

        override suspend fun getRecipes(tag: String?): List<Recipe> = error("The detail doesn't load lists")

        override suspend fun getRecipe(id: String): Recipe {
            requestedIds += id
            return result(id)
        }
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

        val viewModel = RecipeDetailViewModel("a", repository)

        assertEquals(RecipeDetailUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeDetailUiState.Success(pancakes), viewModel.uiState.value)
        assertEquals(listOf("a"), repository.requestedIds)
    }

    @Test
    fun init_recipeNotFound_showsNotFoundError() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.NotFound) }

        val viewModel = RecipeDetailViewModel("gone", repository)
        advanceUntilIdle()

        assertEquals(RecipeDetailUiState.Error(DataError.NotFound), viewModel.uiState.value)
    }

    @Test
    fun init_tooManyRequests_showsThatErrorWithoutRetrying() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.TooManyRequests) }

        val viewModel = RecipeDetailViewModel("a", repository)
        advanceUntilIdle()

        assertEquals(RecipeDetailUiState.Error(DataError.TooManyRequests), viewModel.uiState.value)
        assertEquals(1, repository.requestedIds.size)
    }

    @Test
    fun load_afterError_showsRecipe() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.Network) }
        val viewModel = RecipeDetailViewModel("a", repository)
        advanceUntilIdle()
        repository.result = { pancakes }

        viewModel.load()
        advanceUntilIdle()

        assertEquals(RecipeDetailUiState.Success(pancakes), viewModel.uiState.value)
    }

    @Test
    fun scaleTo_loadedRecipe_showsTheSameRecipeAtThatScale() = runTest(dispatcher) {
        val viewModel = RecipeDetailViewModel("a", FakeRepository { pancakes })
        advanceUntilIdle()

        viewModel.scaleTo(RecipeScale.DOUBLE)

        assertEquals(RecipeDetailUiState.Success(pancakes, RecipeScale.DOUBLE), viewModel.uiState.value)
    }

    @Test
    fun scaleTo_beforeTheRecipeLoads_changesNothing() = runTest(dispatcher) {
        val viewModel = RecipeDetailViewModel("a", FakeRepository { pancakes })

        viewModel.scaleTo(RecipeScale.DOUBLE)

        assertEquals(RecipeDetailUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeDetailUiState.Success(pancakes, RecipeScale.ONE), viewModel.uiState.value)
    }

    @Test
    fun init_newViewModelForARecipe_startsAtTheRecipeAsWritten() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }
        val first = RecipeDetailViewModel("a", repository)
        advanceUntilIdle()
        first.scaleTo(RecipeScale.TRIPLE)

        val reopened = RecipeDetailViewModel("a", repository)
        advanceUntilIdle()

        assertEquals(RecipeScale.ONE, (reopened.uiState.value as RecipeDetailUiState.Success).scale)
    }
}
