package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Recipe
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
class RecipeListViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val recipes = listOf(Recipe("a", "Pancakes", "Mix and fry."))

    /** Returns whatever [result] produces, so a test can switch between failing and succeeding. */
    private class FakeRepository(var result: () -> List<Recipe>) : RecipeRepository {
        var calls = 0
        override suspend fun getRecipes(): List<Recipe> {
            calls++
            return result()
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
    fun init_repositoryReturnsRecipes_showsLoadingThenRecipes() = runTest(dispatcher) {
        val repository = FakeRepository { recipes }

        val viewModel = RecipeListViewModel(repository)

        assertEquals(RecipeListUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
    }

    @Test
    fun init_repositoryThrows_showsError() = runTest(dispatcher) {
        val repository = FakeRepository { throw IllegalStateException("offline") }

        val viewModel = RecipeListViewModel(repository)
        advanceUntilIdle()

        assertEquals(RecipeListUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun load_afterAnError_showsLoadingThenRecipes() = runTest(dispatcher) {
        val repository = FakeRepository { throw IllegalStateException("offline") }
        val viewModel = RecipeListViewModel(repository)
        advanceUntilIdle()
        repository.result = { recipes }

        viewModel.load()

        assertEquals(RecipeListUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeListUiState.Success(recipes), viewModel.uiState.value)
        assertEquals(2, repository.calls)
    }
}
