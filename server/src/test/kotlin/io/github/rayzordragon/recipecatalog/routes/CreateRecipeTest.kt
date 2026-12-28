package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.data.RecipeOwnership
import io.github.rayzordragon.recipecatalog.data.sampleRecipes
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
        application { module(recipes, FakeUserRepository(), FakeDeviceRepository(), auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)) }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun HttpClient.create(
        recipe: Recipe,
        token: String? = keys.token(uid = "ada"),
        key: SaveKey? = null,
    ): HttpResponse =
        post("/api/v1/recipes") {
            if (token != null) bearerAuth(token)
            if (key != null) {
                header(SaveKey.ID_HEADER, key.id)
                header(SaveKey.ATTEMPT_HEADER, key.attempt)
            }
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

    // Retries (RC-126): the app gave up on a save that was stored.

    private val form = "7d0f4c3e-2f43-4f7a-9d3b-0f6a5a1c9e21"

    private fun addedRecipes() = runBlocking { recipes.all() }.drop(sampleRecipes.size)

    @Test
    fun postRecipes_retryAfterAStoredSave_returns201WithTheSameRecipe() = testApp { json ->
        val first: Recipe = json.create(soup, key = SaveKey(form, 1)).body()

        val response = json.create(soup, key = SaveKey(form, 2))

        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals(first.id, response.body<Recipe>().id)
        assertEquals(listOf(first.id), addedRecipes().map { it.id })
    }

    @Test
    fun postRecipes_retryAfterARejectedSave_addsOneRecipe() = testApp { json ->
        json.create(soup.copy(steps = emptyList()), key = SaveKey(form, 1))

        val response = json.create(soup, key = SaveKey(form, 2))

        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals(listOf(soup.title), addedRecipes().map { it.title })
    }

    @Test
    fun postRecipes_retryWithChanges_keepsOneRecipeWithTheLatestText() = testApp { json ->
        json.create(soup, key = SaveKey(form, 1))

        json.create(soup.copy(title = "Spicy Tomato Soup"), key = SaveKey(form, 2))

        assertEquals(listOf("Spicy Tomato Soup"), addedRecipes().map { it.title })
    }

    @Test
    fun postRecipes_retryAfterAnEditElsewhere_returns409WithThatRecipe() = testApp { json ->
        val first: Recipe = json.create(soup, key = SaveKey(form, 1)).body()
        runBlocking { recipes.update(first.copy(title = "Edited on a tablet")) }

        val response = json.create(soup, key = SaveKey(form, 2))

        assertEquals(HttpStatusCode.Conflict, response.status)
        assertEquals("Edited on a tablet", response.body<ApiError>().current?.title)
        assertEquals(listOf("Edited on a tablet"), addedRecipes().map { it.title })
    }

    @Test
    fun postRecipes_retryLinksBackToItself_returns400() = testApp { json ->
        val first: Recipe = json.create(soup, key = SaveKey(form, 1)).body()
        val looped = soup.copy(ingredients = listOf(Ingredient("soup", recipeId = first.id)))

        val response = json.create(looped, key = SaveKey(form, 2))

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(listOf(soup.ingredients), addedRecipes().map { it.ingredients })
    }

    @Test
    fun postRecipes_sameRecipeFromTwoForms_keepsBoth() = testApp { json ->
        json.create(soup, key = SaveKey(form, 1))

        json.create(soup, key = SaveKey("1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed", 1))

        assertEquals(listOf(soup.title, soup.title), addedRecipes().map { it.title })
    }

    @Test
    fun postRecipes_anotherUserSendsTheSameKey_addsTheirOwnRecipe() = testApp { json ->
        val adas: Recipe = json.create(soup, key = SaveKey(form, 1)).body()

        val graces: Recipe = json.create(soup.copy(title = "Grace's Soup"), keys.token(uid = "grace"), SaveKey(form, 2)).body()

        assertNotEquals(adas.id, graces.id)
        assertEquals("Grace's Soup", graces.title)
        assertEquals(soup.title, runBlocking { recipes.byId(adas.id) }?.title)
    }

    @Test
    fun postRecipes_keyIsNotAUuid_savesAsWithoutAKey() = testApp { json ->
        json.create(soup, key = SaveKey("not-a-uuid", 1))

        val response = json.create(soup, key = SaveKey("not-a-uuid", 2))

        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals(2, addedRecipes().size)
    }
}
