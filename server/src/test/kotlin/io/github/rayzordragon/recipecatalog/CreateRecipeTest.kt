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
import java.util.UUID
import kotlin.test.*

/** `POST /recipes` (RC-45). */
class CreateRecipeTest {

    private val keys = FakeFirebaseKeys()
    private val recipes = FakeRecipeRepository(sampleRecipes)
    private val soup = Recipe(
        id = "chosen-by-the-app",
        title = "Tomato Soup",
        ingredients = listOf(Ingredient("tomatoes", quantity = 800.0, unit = "g")),
        steps = listOf("Simmer.", "Blend."),
        servings = 4,
        language = "es",
    )

    private fun testApp(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application { module(recipes, auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)) }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun HttpClient.create(recipe: Recipe, token: String? = keys.token(uid = "ada")): HttpResponse =
        post("/recipes") {
            if (token != null) bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(recipe)
        }

    @Test
    fun postRecipes_signedInWithAValidRecipe_returns201WithTheStoredRecipe() = testApp { json ->
        val response = json.create(soup)

        assertEquals(HttpStatusCode.Created, response.status)
        val created: Recipe = response.body()
        assertEquals(soup.copy(id = created.id, canEdit = true), created)
        assertEquals(created.copy(canEdit = false), runBlocking { recipes.byId(created.id) })
    }

    @Test
    fun postRecipes_appSendsAnId_serverGivesANewUuid() = testApp { json ->
        val response = json.create(soup)

        val id = response.body<Recipe>().id
        assertNotEquals("chosen-by-the-app", id)
        assertEquals(id, UUID.fromString(id).toString())
    }

    @Test
    fun postRecipes_signedIn_makesTheUserTheOwner() = testApp { json ->
        val response = json.create(soup)

        val id = response.body<Recipe>().id
        assertEquals(RecipeOwnership("ada"), runBlocking { recipes.ownership(id) })
    }

    @Test
    fun postRecipes_signedOut_returns401AndSavesNothing() = testApp { json ->
        val response = json.create(soup, token = null)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(sampleRecipes.size, runBlocking { recipes.all() }.size)
    }

    @Test
    fun postRecipes_missingServingsAndSteps_returns400NamingEachField() = testApp { json ->
        val response = json.create(soup.copy(servings = null, steps = emptyList()))

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val error = response.body<ApiError>()
        assertEquals("INVALID_RECIPE", error.code)
        assertEquals(listOf("steps", "servings"), error.errors.map { it.field })
        assertEquals(listOf<String?>("STEP_REQUIRED", "SERVINGS_REQUIRED"), error.errors.map { it.code })
        assertEquals(sampleRecipes.size, runBlocking { recipes.all() }.size)
    }

    @Test
    fun postRecipes_ingredientLinksToAnExistingRecipe_savesTheLink() = testApp { json ->
        val linked = soup.copy(ingredients = listOf(Ingredient("pancake batter", recipeId = sampleRecipes.first().id)))

        val response = json.create(linked)

        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals(sampleRecipes.first().id, response.body<Recipe>().ingredients.single().recipeId)
    }
}
