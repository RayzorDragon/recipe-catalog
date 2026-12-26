package io.github.rayzordragon.recipecatalog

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

class ApplicationTest {

    private fun testApp(block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application { module(FakeRecipeRepository(sampleRecipes), FakeUserRepository()) }
        block()
    }

    @Test
    fun getRoot_anyRequest_returnsHelloKtor() = testApp {
        val response = client.get("/")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("Hello, Ktor!", response.bodyAsText())
    }

    @Test
    fun getHealth_serverRunning_returnsOk() = testApp {
        val response = client.get("/health")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("OK", response.bodyAsText())
    }

    @Test
    fun getRecipes_sampleRecipesStored_returnsThemAsJson() = testApp {
        val jsonClient = createClient {
            install(ContentNegotiation) { json() }
        }

        val response = jsonClient.get("/api/v1/recipes")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.contentType()?.match(ContentType.Application.Json) == true)
        val recipes: List<Recipe> = response.body()
        assertEquals(3, recipes.size)
        assertEquals(sampleRecipes, recipes)
    }

    @Test
    fun getRecipes_anyRecipe_sendsAnEmptyBodyForOlderApps() = testApp {
        val response = client.get("/api/v1/recipes")

        val first = Json.parseToJsonElement(response.bodyAsText()).jsonArray.first().jsonObject
        assertEquals("", first.getValue("body").jsonPrimitive.content)
    }

    @Test
    fun getRecipes_tagParameter_returnsOnlyRecipesWithThatTag() = testApplication {
        val cake = Recipe("cake", "Cake", "", tags = listOf("dessert"))
        val soup = Recipe("soup", "Soup", "", tags = listOf("dinner"))
        application { module(FakeRecipeRepository(listOf(cake, soup)), FakeUserRepository()) }

        val response = client.get("/api/v1/recipes?tag=%20Dessert")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(listOf("cake"), Json.decodeFromString<List<Recipe>>(response.bodyAsText()).map { it.id })
    }

    @Test
    fun getRecipe_idExists_returnsThatRecipe() = testApp {
        val wanted = sampleRecipes[1]

        val response = client.get("/api/v1/recipes/${wanted.id}")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(wanted, Json.decodeFromString<Recipe>(response.bodyAsText()))
    }

    @Test
    fun getRecipe_unknownId_returnsNotFound() = testApp {
        val response = client.get("/api/v1/recipes/no-such-recipe")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun getRecipe_translatedRecipe_listsTheTranslationsLanguageCodes() = testApplication {
        val recipes = FakeRecipeRepository(sampleRecipes)
        val id = sampleRecipes.first().id
        val translation = RecipeTranslation(RecipeText("Panqueques"), machineTranslated = true, reviewed = false, recipeVersion = 1)
        recipes.saveTranslation(id, "es", translation)
        recipes.saveTranslation(id, "fil", translation)
        application { module(recipes, FakeUserRepository()) }

        val response = client.get("/api/v1/recipes/$id")

        val fields = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertEquals(listOf("es", "fil"), fields.getValue("translationLanguages").jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun getRecipes_blankTagParameter_returnsAllRecipes() = testApp {
        val response = client.get("/api/v1/recipes?tag=")

        assertEquals(sampleRecipes, Json.decodeFromString<List<Recipe>>(response.bodyAsText()))
    }

    @Test
    fun getRecipes_labelParameter_returnsOnlyRecipesWithThatLabel() = testApplication {
        val salad = Recipe("salad", "Salad", dietaryLabels = listOf("vegan"))
        val cake = Recipe("cake", "Cake", dietaryLabels = listOf("nut-free"))
        application { module(FakeRecipeRepository(listOf(salad, cake)), FakeUserRepository()) }

        val response = client.get("/api/v1/recipes?label=Vegan")

        assertEquals(listOf(salad), Json.decodeFromString<List<Recipe>>(response.bodyAsText()))
    }

    @Test
    fun getRecipes_unknownLabel_returnsNothing() = testApplication {
        application { module(FakeRecipeRepository(sampleRecipes), FakeUserRepository()) }

        val response = client.get("/api/v1/recipes?label=keto")

        assertEquals(emptyList(), Json.decodeFromString<List<Recipe>>(response.bodyAsText()))
    }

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
    fun getRecipes_recipeWithIngredients_returnsThemInOrderWithNameAndQuantity() = testApplication {
        val recipe = Recipe(
            id = "squash",
            title = "Roast Squash",
            body = "",
            ingredients = listOf(
                Ingredient("flour", quantity = 1.75, unit = "cup"),
                Ingredient("acorn squash", quantity = 2.0),
                Ingredient("salt", note = "to taste"),
            ),
        )
        application { module(FakeRecipeRepository(listOf(recipe)), FakeUserRepository()) }

        val response = client.get("/api/v1/recipes")

        val ingredients = Json.parseToJsonElement(response.bodyAsText())
            .jsonArray.single().jsonObject.getValue("ingredients").jsonArray.map { it.jsonObject }
        assertEquals(listOf("flour", "acorn squash", "salt"), ingredients.map { it.getValue("name").jsonPrimitive.content })
        assertEquals(listOf("1.75", "2.0", null), ingredients.map { it.getValue("quantity").jsonPrimitive.contentOrNull })
    }

    @Test
    fun getRecipe_linkedIngredientAndUsedIn_returnsTheLinkAndReferences() = testApplication {
        val applePie = Recipe(
            id = "apple-pie",
            title = "Apple Pie",
            body = "",
            ingredients = listOf(Ingredient("pie crust", quantity = 1.0, recipeId = "pie-crust"), Ingredient("apples", 6.0)),
            usedIn = listOf(RecipeReference("dessert-box", "Dessert Box")),
        )
        application { module(FakeRecipeRepository(listOf(applePie)), FakeUserRepository()) }

        val response = client.get("/api/v1/recipes/apple-pie")

        val fields = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        val links = fields.getValue("ingredients").jsonArray.map { it.jsonObject["recipeId"]?.jsonPrimitive?.contentOrNull }
        assertEquals(listOf("pie-crust", null), links)
        val usedIn = fields.getValue("usedIn").jsonArray.single().jsonObject
        assertEquals("dessert-box" to "Dessert Box", usedIn.getValue("id").jsonPrimitive.content to usedIn.getValue("title").jsonPrimitive.content)
    }

    @Test
    fun getRecipes_recipeWithSteps_returnsThemAsAnOrderedArrayOfStrings() = testApplication {
        val recipe = Recipe("soup", "Soup", "", steps = listOf("Chop.", "Simmer.", "Serve."))
        application { module(FakeRecipeRepository(listOf(recipe)), FakeUserRepository()) }

        val response = client.get("/api/v1/recipes")

        val steps = Json.parseToJsonElement(response.bodyAsText())
            .jsonArray.single().jsonObject.getValue("steps").jsonArray
        assertEquals(listOf("Chop.", "Simmer.", "Serve."), steps.map { it.jsonPrimitive.content })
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
    fun getRecipes_recipeWithoutNotesOrSource_sendsThemAsNullAndLanguageAsEn() = testApplication {
        application { module(FakeRecipeRepository(listOf(Recipe("a", "A", ""))), FakeUserRepository()) }

        val response = client.get("/api/v1/recipes")

        val fields = Json.parseToJsonElement(response.bodyAsText()).jsonArray.single().jsonObject
        assertEquals(JsonNull, fields["notes"])
        assertEquals(JsonNull, fields["source"])
        assertEquals("en", fields.getValue("language").jsonPrimitive.content)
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
            module(FakeRecipeRepository(), FakeUserRepository())
            routing {
                post("/validate") {
                    val recipe = call.receiveValidRecipe() ?: return@post
                    call.respond(recipe)
                }
            }
        }
        block()
    }

    @Test
    fun sampleRecipes_allEntries_haveUniqueIdsAndContent() {
        assertEquals(sampleRecipes.size, sampleRecipes.map { it.id }.toSet().size)
        sampleRecipes.forEach {
            assertTrue(it.title.isNotBlank(), "title of ${it.id}")
            assertTrue(it.steps.isNotEmpty(), "steps of ${it.id}")
        }
    }

    @Test
    fun portFrom_valueMissingOrBlank_returns8080() {
        assertEquals(8080, portFrom(null))
        assertEquals(8080, portFrom(""))
        assertEquals(8080, portFrom("  "))
    }

    @Test
    fun portFrom_validNumber_returnsItTrimmed() {
        assertEquals(9000, portFrom("9000"))
        assertEquals(9000, portFrom(" 9000 "))
    }

    @Test
    fun portFrom_invalidValue_throwsMessageNamingPort() {
        listOf("abc", "0", "70000", "-1").forEach { value ->
            val error = assertFailsWith<IllegalArgumentException> { portFrom(value) }
            assertTrue(error.message!!.contains("PORT"), "message for \"$value\"")
        }
    }
}
