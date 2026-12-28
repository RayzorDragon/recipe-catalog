package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.data.sampleRecipes
import io.github.rayzordragon.recipecatalog.module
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
     * The app with a stand-in route guarded like the real edit route (RC-46)
     * and the delete route (RC-54), and one recipe owned by "ada".
     */
    private fun testApp(block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        val recipes = FakeRecipeRepository(sampleRecipes)
        recipes.save(adaRecipe, ownerId = "ada")
        application {
            module(recipes, FakeUserRepository(), FakeDeviceRepository(), auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys))
            routing {
                requireSignIn {
                    post("/owner-only/{id}") {
                        if (!call.requireOwner(recipes, call.parameters["id"]!!)) return@post
                        call.respondText("let through")
                    }
                }
            }
        }
        block()
    }

    private suspend fun ApplicationTestBuilder.ownerOnly(id: String, uid: String?): HttpResponse =
        client.post("/owner-only/$id") { if (uid != null) bearerAuth(keys.token(uid = uid)) }

    @Test
    fun requireOwner_owner_letsThrough() = testApp {
        val response = ownerOnly(adaRecipe.id, uid = "ada")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("let through", response.bodyAsText())
    }

    @Test
    fun requireOwner_someoneElse_returnsForbidden() = testApp {
        val response = ownerOnly(adaRecipe.id, uid = "grace")

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun requireOwner_recipeWithoutOwner_returnsForbidden() = testApp {
        val response = ownerOnly(unownedRecipe.id, uid = "ada")

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun requireOwner_noSuchRecipe_returnsNotFound() = testApp {
        val response = ownerOnly("no-such-recipe", uid = "ada")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun requireOwner_noToken_returnsUnauthorized() = testApp {
        val response = ownerOnly(adaRecipe.id, uid = null)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun getRecipe_ownedRecipeNoToken_returnsOkWithoutOwner() = testApp {
        val response = client.get("/api/v1/recipes/${adaRecipe.id}")

        assertEquals(HttpStatusCode.OK, response.status)
        val text = response.bodyAsText()
        assertFalse("ownerId" in text || "\"ada\"" in text, "The owner's id must never leave the server")
    }
}
