package io.github.rayzordragon.recipecatalog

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

/** `PUT /recipes/{id}` and `canEdit` on `GET /recipes/{id}` (RC-46). */
class EditRecipeTest {

    private val keys = FakeFirebaseKeys()
    private val recipes = FakeRecipeRepository(sampleRecipes)
    private val soup = Recipe(
        id = "ada-soup",
        title = "Tomato Soup",
        ingredients = listOf(Ingredient("tomatoes", quantity = 800.0, unit = "g")),
        steps = listOf("Simmer.", "Blend."),
        servings = 4,
    )
    private val edited = soup.copy(title = "Roasted Tomato Soup", steps = listOf("Roast.", "Simmer.", "Blend."))

    init {
        runBlocking { recipes.save(soup, ownerId = "ada") }
    }

    private fun testApp(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application { module(recipes, auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)) }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun HttpClient.edit(
        recipe: Recipe,
        id: String = recipe.id,
        token: String? = keys.token(uid = "ada"),
    ): HttpResponse =
        put("/recipes/$id") {
            if (token != null) bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(recipe)
        }

    private suspend fun HttpClient.read(id: String, token: String?): Recipe =
        get("/recipes/$id") { if (token != null) bearerAuth(token) }.body()

    @Test
    fun putRecipe_ownerWithCurrentVersion_returns200WithTheNextVersion() = testApp { json ->
        val response = json.edit(edited)

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(edited.copy(version = 2, canEdit = true), response.body<Recipe>())
        assertEquals(edited.copy(version = 2), runBlocking { recipes.byId(soup.id) })
    }

    @Test
    fun putRecipe_olderVersion_returns409WithTheStoredRecipeAndSavesNothing() = testApp { json ->
        json.edit(soup.copy(title = "Edited on a phone"))

        val response = json.edit(edited)

        assertEquals(HttpStatusCode.Conflict, response.status)
        val stored = soup.copy(title = "Edited on a phone", version = 2, canEdit = true)
        assertEquals(ApiError(ApiErrorCode.EDIT_CONFLICT, current = stored), response.body<ApiError>())
        assertEquals("Edited on a phone", runBlocking { recipes.byId(soup.id) }?.title)
    }

    @Test
    fun putRecipe_idInBodyDiffers_editsTheRecipeInThePath() = testApp { json ->
        val response = json.edit(edited.copy(id = sampleRecipes.first().id), id = soup.id)

        assertEquals(soup.id, response.body<Recipe>().id)
        assertEquals(sampleRecipes.first(), runBlocking { recipes.byId(sampleRecipes.first().id) })
    }

    @Test
    fun putRecipe_someoneElse_returns403AndSavesNothing() = testApp { json ->
        val response = json.edit(edited, token = keys.token(uid = "grace"))

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertEquals(soup.title, runBlocking { recipes.byId(soup.id) }?.title)
    }

    @Test
    fun putRecipe_signedOut_returns401() = testApp { json ->
        val response = json.edit(edited, token = null)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun putRecipe_noSuchRecipe_returns404() = testApp { json ->
        val response = json.edit(edited.copy(id = "no-such-recipe"))

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun putRecipe_missingSteps_returns400NamingTheField() = testApp { json ->
        val response = json.edit(edited.copy(steps = emptyList()))

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(listOf("steps"), response.body<ApiError>().errors.map { it.field })
    }

    @Test
    fun putRecipe_ingredientLinksToItself_returns400() = testApp { json ->
        val loop = edited.copy(ingredients = listOf(Ingredient("more soup", recipeId = soup.id)))

        val response = json.edit(loop)

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(listOf<String?>("LINK_LOOP"), response.body<ApiError>().errors.map { it.code })
        assertEquals(soup.title, runBlocking { recipes.byId(soup.id) }?.title)
    }

    @Test
    fun getRecipe_ownerSignedIn_saysCanEdit() = testApp { json ->
        val recipe = json.read(soup.id, token = keys.token(uid = "ada"))

        assertTrue(recipe.canEdit)
    }

    @Test
    fun getRecipe_someoneElseSignedIn_saysCannotEdit() = testApp { json ->
        val recipe = json.read(soup.id, token = keys.token(uid = "grace"))

        assertFalse(recipe.canEdit)
    }

    @Test
    fun getRecipe_signedOut_saysCannotEdit() = testApp { json ->
        val recipe = json.read(soup.id, token = null)

        assertFalse(recipe.canEdit)
    }

    @Test
    fun getRecipe_expiredToken_stillReadsWithoutCanEdit() = testApp { json ->
        val expired = keys.token(uid = "ada", expiresAt = java.time.Instant.now().minusSeconds(3600))

        val response = json.get("/recipes/${soup.id}") { bearerAuth(expired) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertFalse(response.body<Recipe>().canEdit)
    }

    @Test
    fun getRecipe_unownedRecipeSignedIn_saysCannotEdit() = testApp { json ->
        val recipe = json.read(sampleRecipes.first().id, token = keys.token(uid = "ada"))

        assertFalse(recipe.canEdit)
    }
}
