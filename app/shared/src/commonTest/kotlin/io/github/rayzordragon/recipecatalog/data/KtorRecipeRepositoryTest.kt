package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.io.IOException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KtorRecipeRepositoryTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private fun repositoryRespondingWith(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        baseUrl: String = "http://test-server",
        onRequestUrl: (String) -> Unit = {},
    ): KtorRecipeRepository {
        val engine = MockEngine { request ->
            onRequestUrl(request.url.toString())
            respond(body, status, jsonHeaders)
        }
        return KtorRecipeRepository(createHttpClient(engine), baseUrl)
    }

    @Test
    fun getRecipes_serverReturnsRecipes_returnsThemParsed() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Pancakes","body":"Mix and fry."},{"id":"b","title":"Soup","body":"Simmer."}]""",
        )

        val recipes = repository.getRecipes()

        assertEquals(listOf(Recipe("a", "Pancakes", "Mix and fry."), Recipe("b", "Soup", "Simmer.")), recipes)
    }

    @Test
    fun getRecipes_recipeHasIngredients_returnsThemInOrder() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Squash","body":"","ingredients":[""" +
                """{"name":"flour","quantity":1.75,"unit":"cup","note":null},""" +
                """{"name":"acorn squash","quantity":2},""" +
                """{"name":"salt","note":"to taste"}]}]""",
        )

        val recipes = repository.getRecipes()

        val expected = listOf(
            Ingredient("flour", quantity = 1.75, unit = "cup"),
            Ingredient("acorn squash", quantity = 2.0),
            Ingredient("salt", note = "to taste"),
        )
        assertEquals(expected, recipes.single().ingredients)
    }

    @Test
    fun getRecipes_recipeHasSteps_returnsThemInOrder() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Soup","body":"","steps":["Chop.","Simmer.","Serve."]}]""",
        )

        val recipes = repository.getRecipes()

        assertEquals(listOf("Chop.", "Simmer.", "Serve."), recipes.single().steps)
    }

    @Test
    fun getRecipes_recipeHasNotesLanguageAndSource_returnsThem() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Soup","body":"","notes":"Freezes well.","language":"fr",""" +
                """"source":{"name":"Le Livre","author":null,"url":"https://example.com/soupe"}}]""",
        )

        val recipe = repository.getRecipes().single()

        assertEquals("Freezes well.", recipe.notes)
        assertEquals("fr", recipe.language)
        assertEquals(RecipeSource(name = "Le Livre", url = "https://example.com/soupe"), recipe.source)
    }

    @Test
    fun getRecipes_recipeHasServingsAndYield_returnsThem() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"pie","title":"Apple Pie","body":"","servings":8,"yield":"1 pie"}]""",
        )

        val recipe = repository.getRecipes().single()

        assertEquals(8, recipe.servings)
        assertEquals("1 pie", recipe.yieldLabel)
    }

    @Test
    fun getRecipes_baseUrlEndsWithSlash_requestsTheRecipesPath() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith("[]", baseUrl = "http://test-server/", onRequestUrl = { urls += it })

        repository.getRecipes()

        assertEquals(listOf("http://test-server/recipes"), urls)
    }

    @Test
    fun getRecipes_tag_sendsItAsTheTagParameter() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith("[]", onRequestUrl = { urls += it })

        repository.getRecipes(tag = "weeknight dinner")

        assertEquals(listOf("http://test-server/recipes?tag=weeknight+dinner"), urls)
    }

    @Test
    fun getRecipes_recipeHasTags_returnsThem() = runTest {
        val repository = repositoryRespondingWith("""[{"id":"a","title":"A","body":"","tags":["dessert","quick"]}]""")

        val recipe = repository.getRecipes().single()

        assertEquals(listOf("dessert", "quick"), recipe.tags)
    }

    @Test
    fun getRecipes_responseHasUnknownFields_ignoresThem() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Pancakes","body":"Mix and fry.","addedInAFutureVersion":true}]""",
        )

        val recipes = repository.getRecipes()

        assertEquals(listOf(Recipe("a", "Pancakes", "Mix and fry.")), recipes)
    }

    @Test
    fun getRecipe_serverReturnsRecipe_returnsItParsed() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith(
            """{"id":"a","title":"Pancakes","body":"Mix and fry."}""",
            baseUrl = "http://test-server/",
            onRequestUrl = { urls += it },
        )

        val recipe = repository.getRecipe("a")

        assertEquals(Recipe("a", "Pancakes", "Mix and fry."), recipe)
        assertEquals(listOf("http://test-server/recipes/a"), urls)
    }

    @Test
    fun getRecipe_idWithSlashAndSpace_requestsItAsOneEncodedSegment() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith(
            """{"id":"a/b c","title":"Odd","body":""}""",
            onRequestUrl = { urls += it },
        )

        repository.getRecipe("a/b c")

        assertEquals(listOf("http://test-server/recipes/a%2Fb%20c"), urls)
    }

    @Test
    fun getRecipe_serverReturns404_failsWithNotFound() = runTest {
        val repository = repositoryRespondingWith("", status = HttpStatusCode.NotFound)

        val error = assertFailsWith<DataException> { repository.getRecipe("gone") }.error

        assertEquals(DataError.NotFound, error)
    }

    private suspend fun errorOf(repository: KtorRecipeRepository): DataError =
        assertFailsWith<DataException> { repository.getRecipes() }.error

    @Test
    fun getRecipes_serverReturns500_failsWithServer() = runTest {
        val repository = repositoryRespondingWith("oops", status = HttpStatusCode.InternalServerError)

        val error = errorOf(repository)

        assertEquals(DataError.Server, error)
    }

    @Test
    fun getRecipes_serverReturns429_failsWithTooManyRequests() = runTest {
        val repository = repositoryRespondingWith("", status = HttpStatusCode.TooManyRequests)

        val error = errorOf(repository)

        assertEquals(DataError.TooManyRequests, error)
    }

    @Test
    fun getRecipes_serverReturns429_asksOnlyOnce() = runTest {
        var requests = 0
        val repository = repositoryRespondingWith("", status = HttpStatusCode.TooManyRequests, onRequestUrl = { requests++ })

        errorOf(repository)

        assertEquals(1, requests, "the app shouldn't retry on its own")
    }

    @Test
    fun getRecipes_serverReturns401_failsWithUnauthorized() = runTest {
        val repository = repositoryRespondingWith("", status = HttpStatusCode.Unauthorized)

        val error = errorOf(repository)

        assertEquals(DataError.Unauthorized, error)
    }

    @Test
    fun getRecipes_serverReturns404_failsWithNotFound() = runTest {
        val repository = repositoryRespondingWith("", status = HttpStatusCode.NotFound)

        val error = errorOf(repository)

        assertEquals(DataError.NotFound, error)
    }

    @Test
    fun getRecipes_bodyIsNotRecipes_failsWithServer() = runTest {
        val repository = repositoryRespondingWith("""{"not":"a list"}""")

        val error = errorOf(repository)

        assertEquals(DataError.Server, error)
    }

    @Test
    fun getRecipes_serverUnreachable_failsWithNetwork() = runTest {
        val engine = MockEngine { throw IOException("Connection refused") }
        val repository = KtorRecipeRepository(createHttpClient(engine), "http://test-server")

        val error = errorOf(repository)

        assertEquals(DataError.Network, error)
    }
}
