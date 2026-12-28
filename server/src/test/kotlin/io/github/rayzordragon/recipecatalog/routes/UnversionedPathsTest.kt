package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.DisplayName
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.PreferredLanguage
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.HttpClient
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/**
 * The paths without `/api/v1`, which apps released before RC-111 call. The other
 * route tests use the versioned paths; both serve the same routes.
 */
class UnversionedPathsTest {

    private val keys = FakeFirebaseKeys()
    private val cake = Recipe("cake", "Cake", tags = listOf("dessert"), steps = listOf("Bake."), servings = 8)
    private val soup = Recipe(
        id = "soup",
        title = "Soup",
        tags = listOf("dinner"),
        ingredients = listOf(Ingredient("tomatoes", quantity = 800.0, unit = "g")),
        steps = listOf("Simmer."),
        servings = 4,
    )
    private val recipes = FakeRecipeRepository()
    private val users = FakeUserRepository()

    init {
        runBlocking {
            recipes.save(cake, ownerId = "ada")
            recipes.save(soup, ownerId = "ada")
        }
    }

    private fun testApp(
        rateLimits: RateLimitConfig = RateLimitConfig(),
        block: suspend (HttpClient) -> Unit,
    ) = testApplication {
        application { module(recipes, users, FakeDeviceRepository(), rateLimits, FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)) }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private fun HttpRequestBuilder.signedInJson(body: Any) {
        bearerAuth(keys.token(uid = "ada"))
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    @Test
    fun getRecipes_unversionedPath_answersTheSameAsVersion1() = testApp { client ->
        val answers = listOf("/recipes", "/api/v1/recipes").map { client.get(it) }

        assertEquals(listOf(HttpStatusCode.OK, HttpStatusCode.OK), answers.map { it.status })
        assertEquals(listOf(cake, soup), answers.first().body<List<Recipe>>())
        assertEquals(answers.first().bodyAsText(), answers.last().bodyAsText())
    }

    @Test
    fun getRecipes_unversionedPathWithTag_answersTheSameAsVersion1() = testApp { client ->
        val answers = listOf("/recipes?tag=dessert", "/api/v1/recipes?tag=dessert").map { client.get(it) }

        assertEquals(listOf(cake), answers.first().body<List<Recipe>>())
        assertEquals(answers.first().bodyAsText(), answers.last().bodyAsText())
    }

    @Test
    fun getRecipe_unversionedPath_returnsThatRecipe() = testApp { client ->
        val response = client.get("/recipes/cake")

        assertEquals(cake, response.body<Recipe>())
    }

    @Test
    fun postRecipes_unversionedPath_addsTheRecipe() = testApp { client ->
        val response = client.post("/recipes") { signedInJson(soup.copy(title = "Second soup")) }

        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals("Second soup", runBlocking { recipes.byId(response.body<Recipe>().id) }?.title)
    }

    @Test
    fun putRecipe_unversionedPath_savesTheRecipe() = testApp { client ->
        val response = client.put("/recipes/soup") { signedInJson(soup.copy(title = "Roasted soup")) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("Roasted soup", runBlocking { recipes.byId("soup") }?.title)
    }

    @Test
    fun putPreferredLanguage_unversionedPath_storesIt() = testApp { client ->
        val response = client.put("/me/preferred-language") { signedInJson(PreferredLanguage("es-PR")) }

        assertEquals(HttpStatusCode.NoContent, response.status)
        assertEquals("es-PR", runBlocking { users.preferredLanguage("ada") })
    }

    @Test
    fun getDisplayName_unversionedPath_returnsIt() = testApp { client ->
        users.saveDisplayName("ada", "Chef Ada")

        val response = client.get("/me/display-name") { bearerAuth(keys.token(uid = "ada")) }

        assertEquals(DisplayName("Chef Ada"), response.body<DisplayName>())
    }

    @Test
    fun getRecipes_readsUsedUpOnTheUnversionedPath_returnsTooManyRequests() =
        testApp(RateLimitConfig(readsPerMinute = 1)) { client ->
            client.get("/recipes")

            val response = client.get("/api/v1/recipes")

            assertEquals(HttpStatusCode.TooManyRequests, response.status)
        }

    @Test
    fun getHealth_versionedPath_returnsNotFound() = testApp { client ->
        val response = client.get("/api/v1/health")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }
}
