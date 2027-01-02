package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.HttpClient
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlin.test.*

/** What people can do about recipes that are going away (RC-40). */
class RemovalRoutesTest {

    private val keys = FakeFirebaseKeys()
    private val recipes = FakeRecipeRepository()
    private val tart = Recipe("tart", "Fruit Tart", ingredients = listOf(Ingredient("cream", recipeId = "cream")), steps = listOf("Fill."), servings = 8)

    /** Ada's cream is going away; Grace's tart uses it. */
    private fun testApp(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        recipes.save(Recipe("cream", "Pastry Cream", steps = listOf("Whisk.")), ownerId = "ada")
        recipes.save(tart, ownerId = "grace")
        recipes.remove("cream")
        application { module(recipes, FakeUserRepository(), FakeDeviceRepository(), auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)) }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    @Test
    fun getRemovalNotices_ownRecipeUsesOne_returnsItWithTheDate() = testApp { json ->
        val response = json.get("/api/v1/me/removal-notices") { bearerAuth(keys.token(uid = "grace")) }

        val expected = RemovalNotice(RecipeReference("cream", "Pastry Cream"), "2027-01-31", listOf(RecipeReference("tart", "Fruit Tart")))
        assertEquals(listOf(expected), response.body<List<RemovalNotice>>())
    }

    @Test
    fun getRemovalNotices_signedOut_returns401() = testApp { json ->
        val response = json.get("/api/v1/me/removal-notices")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun postLinkedCopy_ownRecipe_returnsItLinkedToTheCopy() = testApp { json ->
        val response = json.post("/api/v1/recipes/tart/links/cream/copy") { bearerAuth(keys.token(uid = "grace")) }

        assertEquals(HttpStatusCode.OK, response.status)
        val changed: Recipe = response.body()
        assertTrue(changed.canEdit)
        val line = changed.ingredients.single()
        assertNull(line.linkedRemovalDate)
        assertEquals("cream", recipes.byId(line.recipeId!!)?.adaptedFrom?.recipeId)
    }

    @Test
    fun postLinkedCopy_notTheOwner_changesNothing() = testApp { json ->
        val statuses = listOf("tart" to "ada", "no-such-recipe" to "grace").map { (id, user) ->
            json.post("/api/v1/recipes/$id/links/cream/copy") { bearerAuth(keys.token(uid = user)) }.status
        } + json.post("/api/v1/recipes/tart/links/cream/copy").status

        assertEquals(listOf(HttpStatusCode.Forbidden, HttpStatusCode.NotFound, HttpStatusCode.Unauthorized), statuses)
        assertEquals(2, recipes.all().size)
    }

    @Test
    fun putRecipe_linkedRecipeWasDeleted_returns400NamingTheLink() = testApp { json ->
        val response = json.put("/api/v1/recipes/tart") {
            bearerAuth(keys.token(uid = "grace"))
            contentType(ContentType.Application.Json)
            setBody(tart.copy(ingredients = listOf(Ingredient("custard", recipeId = "deleted"))))
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(listOf("ingredients[0].recipeId" to "LINKED_RECIPE_MISSING"), response.body<ApiError>().errors.map { it.field to it.code })
    }
}
