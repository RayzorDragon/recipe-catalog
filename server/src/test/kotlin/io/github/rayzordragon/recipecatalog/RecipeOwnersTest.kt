package io.github.rayzordragon.recipecatalog

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlin.test.*

class RecipeOwnersTest {

    private val keys = FakeFirebaseKeys()
    private val adaRecipe = sampleRecipes.first().copy(id = "ada-pancakes")
    private val unownedRecipe = sampleRecipes.last()

    /**
     * The app with stand-in edit and delete routes guarded like the real ones
     * will be (RC-46, RC-54), and one recipe owned by "ada".
     */
    private fun testApp(block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        val recipes = FakeRecipeRepository(sampleRecipes)
        recipes.save(adaRecipe, ownerId = "ada")
        application {
            module(recipes, auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys))
            routing {
                requireSignIn {
                    put("/recipes/{id}") {
                        if (!call.requireOwner(recipes, call.parameters["id"]!!)) return@put
                        call.respondText("updated")
                    }
                    delete("/recipes/{id}") {
                        if (!call.requireOwner(recipes, call.parameters["id"]!!)) return@delete
                        call.respondText("deleted")
                    }
                }
            }
        }
        block()
    }

    private suspend fun ApplicationTestBuilder.put(id: String, uid: String?): HttpResponse =
        client.put("/recipes/$id") { if (uid != null) bearerAuth(keys.token(uid = uid)) }

    @Test
    fun putRecipe_owner_letsThrough() = testApp {
        val response = put(adaRecipe.id, uid = "ada")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("updated", response.bodyAsText())
    }

    @Test
    fun putRecipe_someoneElse_returnsForbidden() = testApp {
        val response = put(adaRecipe.id, uid = "grace")

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun deleteRecipe_someoneElse_returnsForbidden() = testApp {
        val response = client.delete("/recipes/${adaRecipe.id}") { bearerAuth(keys.token(uid = "grace")) }

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun deleteRecipe_owner_letsThrough() = testApp {
        val response = client.delete("/recipes/${adaRecipe.id}") { bearerAuth(keys.token(uid = "ada")) }

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun putRecipe_recipeWithoutOwner_returnsForbidden() = testApp {
        val response = put(unownedRecipe.id, uid = "ada")

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun putRecipe_noSuchRecipe_returnsNotFound() = testApp {
        val response = put("no-such-recipe", uid = "ada")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun putRecipe_noToken_returnsUnauthorized() = testApp {
        val response = put(adaRecipe.id, uid = null)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun getRecipe_ownedRecipeNoToken_returnsOkWithoutOwner() = testApp {
        val response = client.get("/recipes/${adaRecipe.id}")

        assertEquals(HttpStatusCode.OK, response.status)
        assertFalse("owner" in response.bodyAsText(), "The owner isn't part of the public API yet")
    }
}
