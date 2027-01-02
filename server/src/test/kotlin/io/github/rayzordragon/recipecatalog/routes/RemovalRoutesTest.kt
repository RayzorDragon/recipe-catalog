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

/** Deleting one's own recipe (RC-54), and what people can do about recipes that are going away (RC-40). */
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
        assertEquals(2, recipes.all(viewerId = "ada").size)
    }

    @Test
    fun deleteRecipe_nobodyElseLinksToIt_returns204AndItsGone() = testApp { json ->
        val response = json.delete("/api/v1/recipes/tart") { bearerAuth(keys.token(uid = "grace")) }

        assertEquals(HttpStatusCode.NoContent, response.status)
        assertEquals(HttpStatusCode.NotFound, json.get("/api/v1/recipes/tart").status)
        assertEquals(emptyList(), json.get("/api/v1/recipes").body<List<Recipe>>())
    }

    @Test
    fun deleteRecipe_someoneElseLinksToIt_returnsItWithItsDate() = testApp { json ->
        recipes.keep("cream")

        val response = json.delete("/api/v1/recipes/cream") { bearerAuth(keys.token(uid = "ada")) }

        assertEquals(HttpStatusCode.OK, response.status)
        val pending: Recipe = response.body()
        assertEquals("2027-01-31" to true, pending.removalDate to pending.canEdit)
    }

    @Test
    fun deleteRecipe_noticePromised_givesItThoughNobodyLinksToIt() = testApp { json ->
        val response = json.delete("/api/v1/recipes/tart?notice=true") { bearerAuth(keys.token(uid = "grace")) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertNotNull(recipes.byId("tart")?.removalDate)
    }

    @Test
    fun deleteRecipe_notTheOwner_changesNothing() = testApp { json ->
        val statuses = listOf("/recipes/tart", "/recipes/cream/removal").flatMap { path ->
            listOf(
                json.delete("/api/v1$path") { bearerAuth(keys.token(uid = "linus")) }.status,
                json.delete("/api/v1$path").status,
            )
        } + json.delete("/api/v1/recipes/no-such-recipe") { bearerAuth(keys.token(uid = "grace")) }.status

        val refused = listOf(HttpStatusCode.Forbidden, HttpStatusCode.Unauthorized)
        assertEquals(refused + refused + HttpStatusCode.NotFound, statuses)
        assertNotNull(recipes.byId("tart"))
        assertNotNull(recipes.byId("cream")?.removalDate)
    }

    @Test
    fun deleteRemoval_ownRecipe_keepsItAndClearsTheNotices() = testApp { json ->
        val response = json.delete("/api/v1/recipes/cream/removal") { bearerAuth(keys.token(uid = "ada")) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertNull(response.body<Recipe>().removalDate)
        assertEquals(listOf("cream", "tart"), json.get("/api/v1/recipes").body<List<Recipe>>().map { it.id })
        assertEquals(emptyList(), json.get("/api/v1/me/removal-notices") { bearerAuth(keys.token(uid = "grace")) }.body<List<RemovalNotice>>())
    }

    @Test
    fun getRecipes_oneGoingAway_listsItOnlyForItsOwner() = testApp { json ->
        val listed = listOf("ada", "grace").map { user ->
            json.get("/api/v1/recipes") { bearerAuth(keys.token(uid = user)) }.body<List<Recipe>>().map { it.id }
        } + listOf(json.get("/api/v1/recipes").body<List<Recipe>>().map { it.id })

        assertEquals(listOf(listOf("cream", "tart"), listOf("tart"), listOf("tart")), listed)
    }

    @Test
    fun getRecipe_goingAway_stillOpensForEveryone() = testApp { json ->
        val statuses = listOf("/api/v1/recipes/cream", "/r/cream").map { json.get(it).status }

        assertEquals(listOf(HttpStatusCode.OK, HttpStatusCode.OK), statuses)
    }

    @Test
    fun getRecipe_othersLinkToIt_saysSoToItsOwnerOnly() = testApp { json ->
        val usedByOthers = listOf("cream" to "ada", "cream" to "grace", "tart" to "grace").map { (id, user) ->
            json.get("/api/v1/recipes/$id") { bearerAuth(keys.token(uid = user)) }.body<Recipe>().usedByOthers
        }

        assertEquals(listOf(true, false, false), usedByOthers)
    }

    @Test
    fun putRecipe_linksToOneGoingAway_allowsOnlyTheLinkItHad() = testApp { json ->
        recipes.save(Recipe("cake", "Cake", ingredients = listOf(Ingredient("flour")), steps = listOf("Bake."), servings = 8), ownerId = "grace")

        val responses = listOf("tart", "cake").map { id ->
            json.put("/api/v1/recipes/$id") {
                bearerAuth(keys.token(uid = "grace"))
                contentType(ContentType.Application.Json)
                setBody(tart.copy(id = id, title = "Changed"))
            }
        }

        assertEquals(listOf(HttpStatusCode.OK, HttpStatusCode.BadRequest), responses.map { it.status })
        assertEquals(listOf("LINKED_RECIPE_GOING_AWAY"), responses.last().body<ApiError>().errors.map { it.code })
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
