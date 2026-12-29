package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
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
        application { module(recipes, FakeUserRepository(), FakeDeviceRepository(), auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)) }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun HttpClient.edit(
        recipe: Recipe,
        id: String = recipe.id,
        token: String? = keys.token(uid = "ada"),
        key: SaveKey? = null,
    ): HttpResponse =
        put("/api/v1/recipes/$id") {
            if (token != null) bearerAuth(token)
            if (key != null) {
                header(SaveKey.ID_HEADER, key.id)
                header(SaveKey.ATTEMPT_HEADER, key.attempt)
            }
            contentType(ContentType.Application.Json)
            setBody(recipe)
        }

    private suspend fun HttpClient.read(id: String, token: String?): Recipe =
        get("/api/v1/recipes/$id") { if (token != null) bearerAuth(token) }.body()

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
    fun putRecipe_relatedToTheRecipeInThePath_returns400() = testApp { json ->
        val itself = edited.copy(id = "", relatedRecipes = listOf(RecipeReference(soup.id, soup.title)))

        val response = json.edit(itself, id = soup.id)

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(listOf<String?>("RELATED_TO_ITSELF"), response.body<ApiError>().errors.map { it.code })
        assertEquals(soup.title, runBlocking { recipes.byId(soup.id) }?.title)
    }

    @Test
    fun getRecipe_withRelatedRecipes_returnsTheirIdsAndTitles() = testApp { json ->
        val related = sampleRecipes.take(2).map { RecipeReference(it.id, it.title) }
        json.edit(edited.copy(relatedRecipes = related))

        val recipe = json.read(soup.id, token = null)

        assertEquals(related, recipe.relatedRecipes)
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

        val response = json.get("/api/v1/recipes/${soup.id}") { bearerAuth(expired) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertFalse(response.body<Recipe>().canEdit)
    }

    @Test
    fun getRecipe_unownedRecipeSignedIn_saysCannotEdit() = testApp { json ->
        val recipe = json.read(sampleRecipes.first().id, token = keys.token(uid = "ada"))

        assertFalse(recipe.canEdit)
    }

    // Retries (RC-126): the app gave up on an edit that was stored.

    private val form = "7d0f4c3e-2f43-4f7a-9d3b-0f6a5a1c9e21"

    @Test
    fun putRecipe_retryAfterAStoredEdit_returns200WithTheLatestText() = testApp { json ->
        json.edit(edited, key = SaveKey(form, 1))

        val response = json.edit(edited.copy(title = "Smoky Tomato Soup"), key = SaveKey(form, 2))

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("Smoky Tomato Soup", response.body<Recipe>().title)
        assertEquals("Smoky Tomato Soup", runBlocking { recipes.byId(soup.id) }?.title)
    }

    @Test
    fun putRecipe_retryAfterAnEditElsewhere_returns409() = testApp { json ->
        json.edit(edited, key = SaveKey(form, 1))
        json.edit(soup.copy(title = "Edited on a tablet", version = 2), key = SaveKey("1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed", 1))

        val response = json.edit(edited, key = SaveKey(form, 2))

        assertEquals(HttpStatusCode.Conflict, response.status)
        assertEquals("Edited on a tablet", response.body<ApiError>().current?.title)
    }

    // Versions (RC-120).

    private suspend fun HttpClient.readVersion(version: String, token: String? = null): HttpResponse =
        get("/api/v1/recipes/${soup.id}?version=$version") { if (token != null) bearerAuth(token) }

    @Test
    fun getRecipe_versionBeforeAnEdit_returnsItUnchangedAndNotEditable() = testApp { json ->
        json.edit(edited)

        val old = json.readVersion("1", token = keys.token(uid = "ada")).body<Recipe>()

        assertEquals(soup.copy(newerVersion = 2), old)
    }

    @Test
    fun getRecipe_latestVersionByNumber_isTheSameAsWithoutIt() = testApp { json ->
        json.edit(edited)
        val token = keys.token(uid = "ada")

        val latest = json.readVersion("2", token).body<Recipe>()

        assertEquals(json.read(soup.id, token), latest)
        assertTrue(latest.canEdit)
    }

    @Test
    fun getRecipe_versionItNeverHad_returns404() = testApp { json ->
        val response = json.readVersion("2")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun getRecipe_versionNotANumber_returns400() = testApp { json ->
        val response = json.readVersion("first")

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals("INVALID_REQUEST", response.body<ApiError>().code)
    }

    @Test
    fun getRecipe_editedTwice_listsOlderVersionsForTheOwnerOnly() = testApp { json ->
        json.edit(edited)
        json.edit(edited.copy(version = 2))

        val own = json.read(soup.id, token = keys.token(uid = "ada"))
        val others = json.read(soup.id, token = keys.token(uid = "grace"))

        assertEquals(listOf(2, 1), own.olderVersions)
        assertEquals(emptyList(), others.olderVersions)
    }

    @Test
    fun putRecipe_linkToAVersion_keepsIt() = testApp { json ->
        val link = Ingredient("soup base", recipeId = sampleRecipes.first().id, recipeVersion = 1)

        val response = json.edit(edited.copy(ingredients = listOf(link)))

        assertEquals(link, response.body<Recipe>().ingredients.single())
    }

    @Test
    fun putRecipe_linkToAVersionThatDoesNotExist_returns400NamingTheIngredient() = testApp { json ->
        val link = Ingredient("soup base", recipeId = sampleRecipes.first().id, recipeVersion = 7)

        val response = json.edit(edited.copy(ingredients = listOf(link)))

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val errors = response.body<ApiError>().errors.map { it.field to it.code }
        assertEquals(listOf<Pair<String, String?>>("ingredients[0].recipeVersion" to "INVALID_LINKED_VERSION"), errors)
        assertEquals(soup.title, runBlocking { recipes.byId(soup.id) }?.title)
    }
}
