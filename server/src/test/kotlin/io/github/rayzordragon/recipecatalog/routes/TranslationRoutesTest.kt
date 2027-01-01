package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.TranslatedIngredient
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.data.FakeAiUsageRepository
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.data.IngredientText
import io.github.rayzordragon.recipecatalog.data.RecipeText
import io.github.rayzordragon.recipecatalog.data.RecipeTranslation
import io.github.rayzordragon.recipecatalog.data.UsageDecision
import io.github.rayzordragon.recipecatalog.module
import io.github.rayzordragon.recipecatalog.service.FakeRecipeTranslator
import io.github.rayzordragon.recipecatalog.service.RecipeTranslator
import io.github.rayzordragon.recipecatalog.service.TranslatorAnswer
import io.github.rayzordragon.recipecatalog.showIn
import io.ktor.client.HttpClient
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlin.test.*

/** `/recipes/{id}/translations/{language}` (RC-76). */
class TranslationRoutesTest {

    private val keys = FakeFirebaseKeys()
    private val recipes = FakeRecipeRepository(
        listOf(Recipe("beans", "Beans", ingredients = listOf(Ingredient("beans", 2.0, "cup", note = "soaked")), steps = listOf("Boil."), version = 2)),
    )
    private val text = RecipeText("Habichuelas", listOf(IngredientText("habichuelas", "remojadas")), listOf("Hierve."))
    private val expected = TranslatedRecipe(
        language = "es",
        recipeVersion = 2,
        machineTranslated = true,
        title = "Habichuelas",
        ingredients = listOf(TranslatedIngredient("habichuelas", "remojadas")),
        steps = listOf("Hierve."),
    )

    private val usage = FakeAiUsageRepository()

    private fun testApp(translator: RecipeTranslator? = FakeRecipeTranslator(), block: suspend (HttpClient) -> Unit) = testApplication {
        application {
            module(
                recipes,
                FakeUserRepository(),
                FakeDeviceRepository(),
                auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys),
                translator = translator,
                aiUsage = usage,
            )
        }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun store(recipeVersion: Int) =
        recipes.saveTranslation("beans", "es", RecipeTranslation(text, machineTranslated = true, reviewed = false, recipeVersion))

    private suspend fun HttpClient.postSignedIn(path: String) = post(path) { bearerAuth(keys.token(uid = "ada")) }

    @Test
    fun getTranslation_storedForThisVersion_returnsItWithoutASignIn() = testApp { client ->
        store(recipeVersion = 2)

        val response = client.get(SPANISH)

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(expected, response.body<TranslatedRecipe>())
    }

    @Test
    fun getTranslation_noneOrOutdated_returns404() = testApp { client ->
        val none = client.get(SPANISH)
        store(recipeVersion = 1)

        val outdated = client.get(SPANISH)

        assertEquals(listOf(HttpStatusCode.NotFound, HttpStatusCode.NotFound), listOf(none.status, outdated.status))
    }

    @Test
    fun getTranslation_onlyAmountsEditedSince_fitsTheNewVersionInTheApp() = testApp { client ->
        store(recipeVersion = 2)
        recipes.save(recipes.byId("beans")!!.let { it.copy(ingredients = listOf(it.ingredients.single().copy(quantity = 3.0)), servings = 6) })

        val translation = client.get(SPANISH).body<TranslatedRecipe>()

        assertEquals(expected.copy(recipeVersion = 3), translation)
        val shown = translation.showIn(client.get("/api/v1/recipes/beans").body<Recipe>())
        assertEquals(Ingredient("habichuelas", 3.0, "cup", note = "remojadas") to 6, shown?.let { it.ingredients.single() to it.servings })
    }

    @Test
    fun postTranslation_signedIn_translatesAndSaves() = testApp(FakeRecipeTranslator(TranslatorAnswer.Translated(text))) { client ->
        val response = client.postSignedIn(SPANISH)

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(expected, response.body<TranslatedRecipe>())
        assertEquals(setOf("es"), recipes.translations("beans").keys)
    }

    @Test
    fun postTranslation_signedOut_returns401WithoutTranslating() {
        val translator = FakeRecipeTranslator()
        testApp(translator) { client ->
            val response = client.post(SPANISH)

            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals(emptyList(), translator.requests)
        }
    }

    @Test
    fun postTranslation_translatorUnavailable_returns503() = testApp(FakeRecipeTranslator(TranslatorAnswer.Unavailable())) { client ->
        val response = client.postSignedIn(SPANISH)

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
    }

    @Test
    fun postTranslation_translatorBreaks_laterOnesStillWork() {
        var broken = true
        testApp({ _, _, _ -> if (broken) error("Broken") else TranslatorAnswer.Translated(text) }) { client ->
            val first = client.postSignedIn(SPANISH)
            broken = false

            val second = client.postSignedIn(SPANISH)

            assertEquals(listOf(HttpStatusCode.InternalServerError, HttpStatusCode.OK), listOf(first.status, second.status))
        }
    }

    @Test
    fun postTranslation_signedIn_countsForThatUser() = testApp(FakeRecipeTranslator(TranslatorAnswer.Translated(text, 400))) { client ->
        client.postSignedIn(SPANISH)

        assertEquals(listOf(FakeAiUsageRepository.Use("ada", 400, credits = 1)), usage.uses.values.toList())
    }

    @Test
    fun postTranslation_dailyLimitReached_returns429WithItsOwnCode() = testApp { client ->
        usage.refusal = { UsageDecision.DailyLimitReached }

        val response = client.postSignedIn(SPANISH)

        assertEquals(HttpStatusCode.TooManyRequests, response.status)
        assertEquals(ApiError(ApiErrorCode.DAILY_TRANSLATION_LIMIT), response.body<ApiError>())
    }

    @Test
    fun postTranslation_monthlyLimitReached_returns503WithItsCode() = testApp { client ->
        usage.refusal = { UsageDecision.MonthlyLimitReached }

        val response = client.postSignedIn(SPANISH)

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
        assertEquals(ApiError(ApiErrorCode.TRANSLATIONS_PAUSED), response.body<ApiError>())
    }

    @Test
    fun getTranslation_monthlyLimitReached_stillReturnsAStoredOne() = testApp { client ->
        store(recipeVersion = 2)
        usage.refusal = { UsageDecision.MonthlyLimitReached }

        val response = client.get(SPANISH)

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun postTranslation_noTranslator_returns503() = testApp(translator = null) { client ->
        val response = client.postSignedIn(SPANISH)

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
    }

    @Test
    fun postTranslation_badLanguageOrRecipe_returnsWhy() = testApp { client ->
        val paths = listOf("/api/v1/recipes/beans/translations/en", "/api/v1/recipes/beans/translations/tlh", "/api/v1/recipes/nope/translations/es")

        val statuses = paths.map { client.postSignedIn(it).status }

        assertEquals(listOf(HttpStatusCode.BadRequest, HttpStatusCode.BadRequest, HttpStatusCode.NotFound), statuses)
    }

    @Test
    fun getRecipe_serverHasTranslator_saysItCanTranslate() = testApp { client ->
        val recipe = client.get("/api/v1/recipes/beans").body<Recipe>()

        assertTrue(recipe.canTranslate)
    }

    @Test
    fun getRecipe_serverHasNoTranslator_saysItCannotTranslate() = testApp(translator = null) { client ->
        val recipe = client.get("/api/v1/recipes/beans").body<Recipe>()

        assertFalse(recipe.canTranslate)
    }

    private companion object {
        const val SPANISH = "/api/v1/recipes/beans/translations/es"
    }
}
