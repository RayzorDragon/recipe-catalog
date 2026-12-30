package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.AdaptedFrom
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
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
import kotlin.test.*

/** `POST /recipes/{id}/copy` (RC-43), and what later saves do to the credit. */
class CopyRecipeTest {

    private val keys = FakeFirebaseKeys()
    private val original = sampleRecipes.first()
    private val recipes = FakeRecipeRepository(sampleRecipes)

    private fun testApp(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application { module(recipes, FakeUserRepository(), FakeDeviceRepository(), auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)) }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun HttpClient.copyOf(id: String, token: String? = keys.token(uid = "ada"), key: SaveKey? = null): HttpResponse =
        post("/api/v1/recipes/$id/copy") {
            if (token != null) bearerAuth(token)
            if (key != null) {
                header(SaveKey.ID_HEADER, key.id)
                header(SaveKey.ATTEMPT_HEADER, key.attempt)
            }
        }

    @Test
    fun postCopy_anothersRecipe_returns201WithTheUsersOwnCopy() = testApp { json ->
        val response = json.copyOf(original.id)

        assertEquals(HttpStatusCode.Created, response.status)
        val copy: Recipe = response.body()
        assertEquals(original.copy(id = copy.id, canEdit = true, adaptedFrom = AdaptedFrom(original.title, original.id)), copy)
        assertNotEquals(original.id, copy.id)
        assertEquals(RecipeOwnership("ada"), runBlocking { recipes.ownership(copy.id) })
        assertEquals(original, runBlocking { recipes.byId(original.id) })
    }

    @Test
    fun postCopy_recipeWithPhotos_copiesNone() = testApp { json ->
        recipes.addImage(original.id, RecipeImage("photo"))

        val response = json.copyOf(original.id)

        assertEquals(emptyList(), response.body<Recipe>().images)
    }

    @Test
    fun postCopy_signedOut_returns401AndSavesNothing() = testApp { json ->
        val response = json.copyOf(original.id, token = null)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(sampleRecipes.size, recipes.all().size)
    }

    @Test
    fun postCopy_unknownRecipe_returns404() = testApp { json ->
        val response = json.copyOf("no-such-recipe")

        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals(sampleRecipes.size, recipes.all().size)
    }

    @Test
    fun postCopy_sameKeyAgain_returnsTheFirstCopy() = testApp { json ->
        val key = SaveKey("7d0d4a5e-94b2-4c5b-9f0e-1f1d1c3b2a10", 1)
        val first: Recipe = json.copyOf(original.id, key = key).body()

        val second: Recipe = json.copyOf(original.id, key = key).body()

        assertEquals(first, second)
        assertEquals(sampleRecipes.size + 1, recipes.all().size)
    }

    @Test
    fun putRecipe_copyWithoutItsCredit_keepsTheCredit() = testApp { json ->
        val copy: Recipe = json.copyOf(original.id).body()

        val response = json.put("/api/v1/recipes/${copy.id}") {
            bearerAuth(keys.token(uid = "ada"))
            contentType(ContentType.Application.Json)
            setBody(copy.copy(title = "Ada's Pancakes", adaptedFrom = null))
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val edited: Recipe = response.body()
        assertEquals("Ada's Pancakes", edited.title)
        assertEquals(AdaptedFrom(original.title, original.id), edited.adaptedFrom)
    }

    @Test
    fun postRecipes_creditSentByTheApp_isIgnored() = testApp { json ->
        val response = json.post("/api/v1/recipes") {
            bearerAuth(keys.token(uid = "ada"))
            contentType(ContentType.Application.Json)
            setBody(original.copy(adaptedFrom = AdaptedFrom("Made up", original.id, author = "Somebody")))
        }

        assertEquals(HttpStatusCode.Created, response.status)
        assertNull(response.body<Recipe>().adaptedFrom)
    }
}
