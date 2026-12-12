package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Recipe
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ServerResponseException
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
    fun parsesTheRecipesFromTheServer() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Pancakes","body":"Mix and fry."},{"id":"b","title":"Soup","body":"Simmer."}]""",
        )

        assertEquals(
            listOf(Recipe("a", "Pancakes", "Mix and fry."), Recipe("b", "Soup", "Simmer.")),
            repository.getRecipes(),
        )
    }

    @Test
    fun requestsTheRecipesPathOnTheBaseUrl() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith("[]", baseUrl = "http://test-server/", onRequestUrl = { urls += it })

        repository.getRecipes()

        assertEquals(listOf("http://test-server/recipes"), urls)
    }

    @Test
    fun ignoresFieldsTheAppDoesNotKnowYet() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Pancakes","body":"Mix and fry.","servings":4}]""",
        )

        assertEquals(listOf(Recipe("a", "Pancakes", "Mix and fry.")), repository.getRecipes())
    }

    @Test
    fun throwsWhenTheServerReturnsAnError() = runTest {
        val repository = repositoryRespondingWith("oops", status = HttpStatusCode.InternalServerError)

        assertFailsWith<ServerResponseException> { repository.getRecipes() }
    }
}
