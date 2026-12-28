package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import kotlin.test.*

class RecipeRequestsTest {

    @Test
    fun receiveValidRecipe_unknownAllergen_returns400NamingTheIngredient() = testValidation {
        val body = """{"id":"a","title":"A","ingredients":[{"name":"bread","allergens":["gluten"]}],"steps":["Bake."],"servings":4}"""

        val response = client.post("/validate") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val error = Json.decodeFromString<ApiError>(response.bodyAsText()).errors.single()
        assertEquals("ingredients[0].allergens" to "INVALID_ALLERGEN", error.field to error.code)
    }

    @Test
    fun receiveValidRecipe_tagsInMixedCase_passesThemNormalized() = testValidation {
        val body = """{"id":"a","title":"A","body":"","ingredients":[{"name":"milk"}],"steps":["Bake."],"servings":4,"tags":["Dessert","dessert "]}"""

        val response = client.post("/validate") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(listOf("dessert"), Json.decodeFromString<Recipe>(response.bodyAsText()).tags)
    }

    @Test
    fun receiveValidRecipe_blankStep_responds400NamingTheStep() = testValidation {
        val body = """{"id":"a","title":"A","body":"","ingredients":[{"name":"milk"}],"steps":["Pour.","   "],"servings":2}"""

        val response = client.post("/validate") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val errors = Json.decodeFromString<ApiError>(response.bodyAsText()).errors
        assertEquals(listOf("steps[1]"), errors.map { it.field })
    }

    @Test
    fun receiveValidRecipe_servingsZeroOrNegative_responds400NamingTheField() = testValidation {
        val statuses = listOf(0, -3).map { servings ->
            val body = """{"id":"a","title":"A","body":"","ingredients":[{"name":"milk"}],"steps":["Pour."],"servings":$servings}"""
            client.post("/validate") {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }

        assertEquals(listOf(HttpStatusCode.BadRequest, HttpStatusCode.BadRequest), statuses.map { it.status })
        val fields = statuses.map { Json.decodeFromString<ApiError>(it.bodyAsText()).errors.map(FieldError::field) }
        assertEquals(listOf(listOf("servings"), listOf("servings")), fields)
    }

    @Test
    fun receiveValidRecipe_servingsNotAWholeNumber_responds400WithACode() = testValidation {
        val body = """{"id":"a","title":"A","body":"","ingredients":[{"name":"milk"}],"steps":["Pour."],"servings":2.5}"""

        val response = client.post("/validate") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(ApiError(ApiErrorCode.INVALID_REQUEST), Json.decodeFromString<ApiError>(response.bodyAsText()))
    }

    @Test
    fun receiveValidRecipe_invalidLanguage_responds400NamingTheField() = testValidation {
        val body = """{"id":"a","title":"A","body":"","ingredients":[{"name":"milk"}],"steps":["Pour."],"servings":2,"language":"english"}"""

        val response = client.post("/validate") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val errors = Json.decodeFromString<ApiError>(response.bodyAsText()).errors
        assertEquals(listOf("language"), errors.map { it.field })
    }

    @Test
    fun receiveValidRecipe_unitNotOnTheList_responds400NamingTheField() = testValidation {
        val body = """{"id":"a","title":"A","body":"","ingredients":[{"name":"milk","quantity":2,"unit":"cups"}],"steps":["Pour."],"servings":2}"""

        val response = client.post("/validate") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val errors = Json.decodeFromString<ApiError>(response.bodyAsText()).errors
        assertEquals(listOf("ingredients[0].unit"), errors.map { it.field })
        assertEquals(listOf<String?>("INVALID_UNIT"), errors.map { it.code })
    }

    @Test
    fun receiveValidRecipe_validRecipe_passesItOn() = testValidation {
        val body = """{"id":"a","title":"A","body":"","ingredients":[{"name":"milk","quantity":2,"unit":"cup"}],"steps":["Pour."],"servings":2}"""

        val response = client.post("/validate") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("milk", Json.decodeFromString<Recipe>(response.bodyAsText()).ingredients.single().name)
    }

    @Test
    fun receiveValidRecipe_duplicateEquipment_passesEachItemOnce() = testValidation {
        val body = """{"id":"a","title":"A","body":"","ingredients":[{"name":"milk"}],"steps":["Bake."],"servings":8,"equipment":["Stand mixer","stand mixer ","springform pan"]}"""

        val response = client.post("/validate") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(listOf("Stand mixer", "springform pan"), Json.decodeFromString<Recipe>(response.bodyAsText()).equipment)
    }

    @Test
    fun receiveValidRecipe_totalLessThanPrepPlusCook_responds400NamingTheTotal() = testValidation {
        val body = """{"id":"a","title":"A","body":"","ingredients":[{"name":"milk"}],"steps":["Bake."],"servings":4,"prepMinutes":15,"cookMinutes":45,"totalMinutes":30}"""

        val response = client.post("/validate") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(listOf("totalMinutes"), Json.decodeFromString<ApiError>(response.bodyAsText()).errors.map { it.field })
    }

    /** The app plus a stand-in route that only calls [receiveValidRecipe], as `POST /recipes` does. */
    private fun testValidation(block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application {
            module(FakeRecipeRepository(), FakeUserRepository(), FakeDeviceRepository())
            routing {
                post("/validate") {
                    val recipe = call.receiveValidRecipe(id = "a") ?: return@post
                    call.respond(recipe)
                }
            }
        }
        block()
    }
}
