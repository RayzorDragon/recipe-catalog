package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.AdaptedFrom
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.io.IOException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.test.assertNull

class KtorRecipeRepositoryTest {

    private val key = SaveKey("7d0f4c3e-2f43-4f7a-9d3b-0f6a5a1c9e21", attempt = 2)

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private fun repositoryRespondingWith(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        baseUrl: String = "http://test-server",
        onRequestUrl: (String) -> Unit = {},
    ): KtorRecipeRepository {
        val engine = MockEngine { request ->
            onRequestUrl(request.url.toString())
            respond(body, status, jsonHeaders)
        }
        return KtorRecipeRepository(createHttpClient(engine), baseUrl, FakeAuthService())
    }

    @Test
    fun getRecipes_serverReturnsRecipes_returnsThemParsed() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Pancakes","body":"Mix and fry."},{"id":"b","title":"Soup","body":"Simmer."}]""",
        )

        val recipes = repository.getRecipes()

        assertEquals(listOf(Recipe("a", "Pancakes", "Mix and fry."), Recipe("b", "Soup", "Simmer.")), recipes)
    }

    @Test
    fun getRecipes_recipeHasIngredients_returnsThemInOrder() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Squash","body":"","ingredients":[""" +
                """{"name":"flour","quantity":1.75,"unit":"cup","note":null},""" +
                """{"name":"acorn squash","quantity":2},""" +
                """{"name":"salt","note":"to taste"}]}]""",
        )

        val recipes = repository.getRecipes()

        val expected = listOf(
            Ingredient("flour", quantity = 1.75, unit = "cup"),
            Ingredient("acorn squash", quantity = 2.0),
            Ingredient("salt", note = "to taste"),
        )
        assertEquals(expected, recipes.single().ingredients)
    }

    @Test
    fun getRecipes_recipeHasSteps_returnsThemInOrder() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Soup","body":"","steps":["Chop.","Simmer.","Serve."]}]""",
        )

        val recipes = repository.getRecipes()

        assertEquals(listOf("Chop.", "Simmer.", "Serve."), recipes.single().steps)
    }

    @Test
    fun getRecipes_recipeHasNotesLanguageAndSource_returnsThem() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Soup","body":"","notes":"Freezes well.","language":"fr",""" +
                """"source":{"name":"Le Livre","author":null,"url":"https://example.com/soupe"}}]""",
        )

        val recipe = repository.getRecipes().single()

        assertEquals("Freezes well.", recipe.notes)
        assertEquals("fr", recipe.language)
        assertEquals(RecipeSource(name = "Le Livre", url = "https://example.com/soupe"), recipe.source)
    }

    @Test
    fun getRecipes_recipeHasServingsAndYield_returnsThem() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"pie","title":"Apple Pie","body":"","servings":8,"yield":"1 pie"}]""",
        )

        val recipe = repository.getRecipes().single()

        assertEquals(8, recipe.servings)
        assertEquals("1 pie", recipe.yieldLabel)
    }

    @Test
    fun getRecipes_baseUrlEndsWithSlash_requestsTheRecipesPath() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith("[]", baseUrl = "http://test-server/", onRequestUrl = { urls += it })

        repository.getRecipes()

        assertEquals(listOf("http://test-server/api/v1/recipes"), urls)
    }

    @Test
    fun getRecipes_tag_sendsItAsTheTagParameter() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith("[]", onRequestUrl = { urls += it })

        repository.getRecipes(tag = "weeknight dinner")

        assertEquals(listOf("http://test-server/api/v1/recipes?tag=weeknight+dinner"), urls)
    }

    @Test
    fun getRecipes_dietaryLabel_sendsItAsTheLabelParameter() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith("[]", onRequestUrl = { urls += it })

        repository.getRecipes(dietaryLabel = "gluten-free")

        assertEquals(listOf("http://test-server/api/v1/recipes?label=gluten-free"), urls)
    }

    @Test
    fun getRecipes_recipeHasTags_returnsThem() = runTest {
        val repository = repositoryRespondingWith("""[{"id":"a","title":"A","body":"","tags":["dessert","quick"]}]""")

        val recipe = repository.getRecipes().single()

        assertEquals(listOf("dessert", "quick"), recipe.tags)
    }

    @Test
    fun getRecipes_responseHasUnknownFields_ignoresThem() = runTest {
        val repository = repositoryRespondingWith(
            """[{"id":"a","title":"Pancakes","body":"Mix and fry.","addedInAFutureVersion":true}]""",
        )

        val recipes = repository.getRecipes()

        assertEquals(listOf(Recipe("a", "Pancakes", "Mix and fry.")), recipes)
    }

    @Test
    fun getRecipe_serverReturnsRecipe_returnsItParsed() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith(
            """{"id":"a","title":"Pancakes","body":"Mix and fry."}""",
            baseUrl = "http://test-server/",
            onRequestUrl = { urls += it },
        )

        val recipe = repository.getRecipe("a")

        assertEquals(Recipe("a", "Pancakes", "Mix and fry."), recipe)
        assertEquals(listOf("http://test-server/api/v1/recipes/a"), urls)
    }

    @Test
    fun getRecipe_version_asksForThatVersion() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith("""{"id":"a","title":"Pancakes","version":2,"newerVersion":3}""", onRequestUrl = { urls += it })

        val recipe = repository.getRecipe("a", version = 2)

        assertEquals(Recipe("a", "Pancakes", version = 2, newerVersion = 3), recipe)
        assertEquals(listOf("http://test-server/api/v1/recipes/a?version=2"), urls)
    }

    @Test
    fun getRecipe_idWithSlashAndSpace_requestsItAsOneEncodedSegment() = runTest {
        val urls = mutableListOf<String>()
        val repository = repositoryRespondingWith(
            """{"id":"a/b c","title":"Odd","body":""}""",
            onRequestUrl = { urls += it },
        )

        repository.getRecipe("a/b c")

        assertEquals(listOf("http://test-server/api/v1/recipes/a%2Fb%20c"), urls)
    }

    @Test
    fun getRecipe_serverReturns404_failsWithNotFound() = runTest {
        val repository = repositoryRespondingWith("", status = HttpStatusCode.NotFound)

        val error = assertFailsWith<DataException> { repository.getRecipe("gone") }.error

        assertEquals(DataError.NotFound, error)
    }

    private suspend fun errorOf(repository: KtorRecipeRepository): DataError =
        assertFailsWith<DataException> { repository.getRecipes() }.error

    @Test
    fun getRecipes_serverReturns500_failsWithServer() = runTest {
        val repository = repositoryRespondingWith("oops", status = HttpStatusCode.InternalServerError)

        val error = errorOf(repository)

        assertEquals(DataError.Server, error)
    }

    @Test
    fun getRecipes_serverReturns429_failsWithTooManyRequests() = runTest {
        val repository = repositoryRespondingWith("", status = HttpStatusCode.TooManyRequests)

        val error = errorOf(repository)

        assertEquals(DataError.TooManyRequests, error)
    }

    @Test
    fun getRecipes_serverReturns429_asksOnlyOnce() = runTest {
        var requests = 0
        val repository = repositoryRespondingWith("", status = HttpStatusCode.TooManyRequests, onRequestUrl = { requests++ })

        errorOf(repository)

        assertEquals(1, requests, "the app shouldn't retry on its own")
    }

    @Test
    fun getRecipes_serverReturns401_failsWithUnauthorized() = runTest {
        val repository = repositoryRespondingWith("", status = HttpStatusCode.Unauthorized)

        val error = errorOf(repository)

        assertEquals(DataError.Unauthorized, error)
    }

    @Test
    fun getRecipes_serverReturns404_failsWithNotFound() = runTest {
        val repository = repositoryRespondingWith("", status = HttpStatusCode.NotFound)

        val error = errorOf(repository)

        assertEquals(DataError.NotFound, error)
    }

    @Test
    fun getRecipes_bodyIsNotRecipes_failsWithServer() = runTest {
        val repository = repositoryRespondingWith("""{"not":"a list"}""")

        val error = errorOf(repository)

        assertEquals(DataError.Server, error)
    }

    @Test
    fun getRecipes_serverUnreachable_failsWithNetwork() = runTest {
        val engine = MockEngine { throw IOException("Connection refused") }
        val repository = KtorRecipeRepository(createHttpClient(engine), "http://test-server", FakeAuthService())

        val error = errorOf(repository)

        assertEquals(DataError.Network, error)
    }

    private val soup = Recipe(
        "",
        "Tomato Soup",
        ingredients = listOf(Ingredient("tomatoes")),
        steps = listOf("Simmer."),
        servings = 4,
        language = "es",
    )

    private val signedIn = FakeAuthService(user = AuthUser("ada", "Ada", null))

    /** Answers every request with [respondWith] and remembers the requests. */
    private class Server(val respondWith: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) {
        val requests = mutableListOf<HttpRequestData>()
        val engine = MockEngine { request ->
            requests += request
            respondWith(request)
        }
    }

    private fun createdSoup(): String = """{"id":"new-id","title":"Tomato Soup","ingredients":[{"name":"tomatoes"}],"steps":["Simmer."],"servings":4,"language":"es"}"""

    @Test
    fun createRecipe_signedIn_postsTheRecipeWithTheIdToken() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.Created, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server/", signedIn)

        repository.createRecipe(soup, key)

        val request = server.requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("http://test-server/api/v1/recipes", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
        val sent = Json.decodeFromString<Recipe>((request.body as TextContent).text)
        assertEquals(soup, sent)
    }

    @Test
    fun createRecipe_serverReturns201_returnsTheStoredRecipe() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.Created, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val created = repository.createRecipe(soup, key)

        assertEquals(soup.copy(id = "new-id"), created)
    }

    @Test
    fun createRecipe_serverReturns201_announcesTheChange() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.Created, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)
        val changes = async(start = CoroutineStart.UNDISPATCHED) { repository.changes.first() }

        repository.createRecipe(soup, key)

        assertEquals(Unit, changes.await())
    }

    @Test
    fun createRecipe_serverReturns400_failsWithTheInvalidFields() = runTest {
        val body = """{"errors":[{"field":"servings","message":"Servings is required."}]}"""
        val server = Server { respond(body, HttpStatusCode.BadRequest, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.createRecipe(soup, key) }.error

        assertEquals(DataError.Invalid(listOf(FieldError("servings", "Servings is required."))), error)
    }

    @Test
    fun createRecipe_serverReturns401_failsWithUnauthorized() = runTest {
        val server = Server { respond("", HttpStatusCode.Unauthorized) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.createRecipe(soup, key) }.error

        assertEquals(DataError.Unauthorized, error)
    }

    @Test
    fun copyRecipe_signedIn_postsTheKeyAndReturnsTheCopy() = runTest {
        val body = """{"id":"mine","title":"Soup","adaptedFrom":{"title":"Soup","recipeId":"a/b","author":"Chef Ana"}}"""
        val server = Server { respond(body, HttpStatusCode.Created, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)
        val changes = async(start = CoroutineStart.UNDISPATCHED) { repository.changes.first() }

        val copy = repository.copyRecipe("a/b", key)

        val request = server.requests.single()
        assertEquals(Recipe("mine", "Soup", adaptedFrom = AdaptedFrom("Soup", "a/b", "Chef Ana")), copy)
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("http://test-server/api/v1/recipes/a%2Fb/copy", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
        assertEquals(key.id, request.headers[SaveKey.ID_HEADER])
        assertEquals(Unit, changes.await())
    }

    @Test
    fun copyRecipe_signedOut_failsWithUnauthorizedWithoutAsking() = runTest {
        val server = Server { respond("", HttpStatusCode.Created) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", FakeAuthService())

        val error = assertFailsWith<DataException> { repository.copyRecipe("a", key) }.error

        assertEquals(DataError.Unauthorized, error)
        assertEquals(0, server.requests.size)
    }

    @Test
    fun getRemovalNotices_signedIn_returnsThem() = runTest {
        val body = """[{"recipe":{"id":"cream","title":"Cream"},"removalDate":"2027-01-31","usedBy":[{"id":"tart","title":"Tart"}]}]"""
        val server = Server { respond(body, HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val notices = repository.getRemovalNotices()

        val request = server.requests.single()
        assertEquals(listOf(RemovalNotice(RecipeReference("cream", "Cream"), "2027-01-31", listOf(RecipeReference("tart", "Tart")))), notices)
        assertEquals("http://test-server/api/v1/me/removal-notices", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun saveLinkedCopy_signedIn_postsAndReturnsTheChangedRecipe() = runTest {
        val server = Server { respond("""{"id":"a/b","title":"Tart","version":2}""", HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)
        val changes = async(start = CoroutineStart.UNDISPATCHED) { repository.changes.first() }

        val changed = repository.saveLinkedCopy("a/b", "c/d")

        val request = server.requests.single()
        assertEquals(Recipe("a/b", "Tart", version = 2), changed)
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("http://test-server/api/v1/recipes/a%2Fb/links/c%2Fd/copy", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
        assertEquals(Unit, changes.await())
    }

    @Test
    fun addPhoto_signedIn_postsThePhotoWithItsTextAndKey() = runTest {
        val server = Server { respond("""{"id":"img","altText":"Red soup"}""", HttpStatusCode.Created, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val image = repository.addPhoto("a/b", "JPEG".encodeToByteArray(), "Red soup", key = "key-1")

        val request = server.requests.single()
        val sent = request.body.toByteArray().decodeToString()
        assertEquals(RecipeImage("img", "Red soup"), image)
        assertEquals("http://test-server/api/v1/recipes/a%2Fb/images", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
        listOf("name=key", "key-1", "name=altText", "Red soup", "name=image", "filename=\"photo.jpg\"", "image/jpeg", "JPEG")
            .forEach { assertTrue(it in sent.replace("name=\"key\"", "name=key").replace("name=\"altText\"", "name=altText").replace("name=\"image\"", "name=image"), "$it is missing from $sent") }
    }

    @Test
    fun addPhoto_serverReturns503_fails() = runTest {
        val server = Server { respond("", HttpStatusCode.ServiceUnavailable) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.addPhoto("soup", byteArrayOf(1), null, "key-1") }.error

        assertEquals(DataError.Server, error)
    }

    @Test
    fun arrangePhotos_signedIn_putsTheArrangementAndAnnouncesTheChange() = runTest {
        val server = Server { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)
        val changes = async(start = CoroutineStart.UNDISPATCHED) { repository.changes.first() }
        val arrangement = RecipeImageArrangement(listOf(RecipeImage("b", "Bowl"), RecipeImage("a")), removed = listOf("c"))

        repository.arrangePhotos("soup", arrangement)

        val request = server.requests.single()
        assertEquals(HttpMethod.Put, request.method)
        assertEquals("http://test-server/api/v1/recipes/soup/images", request.url.toString())
        assertEquals(arrangement, Json.decodeFromString<RecipeImageArrangement>((request.body as TextContent).text))
        assertEquals(Unit, changes.await())
    }

    @Test
    fun arrangePhotos_signedOut_failsWithUnauthorizedWithoutAsking() = runTest {
        val server = Server { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", FakeAuthService())

        val error = assertFailsWith<DataException> { repository.arrangePhotos("soup", RecipeImageArrangement(emptyList())) }.error

        assertEquals(DataError.Unauthorized, error)
        assertEquals(emptyList(), server.requests)
    }

    @Test
    fun createRecipe_signedOut_failsWithUnauthorizedWithoutAsking() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.Created, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", FakeAuthService())

        val error = assertFailsWith<DataException> { repository.createRecipe(soup, key) }.error

        assertEquals(DataError.Unauthorized, error)
        assertEquals(emptyList(), server.requests)
    }
    @Test
    fun getRecipe_signedIn_sendsTheIdToken() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        repository.getRecipe("new-id")

        assertEquals("Bearer fake-id-token", server.requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun getRecipe_signedOut_sendsNoToken() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", FakeAuthService())

        repository.getRecipe("new-id")

        assertNull(server.requests.single().headers[HttpHeaders.Authorization])
    }

    private val storedSoup = soup.copy(id = "a/b", version = 3)

    @Test
    fun updateRecipe_signedIn_putsTheRecipeWithTheIdToken() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        repository.updateRecipe(storedSoup, key)

        val request = server.requests.single()
        assertEquals(HttpMethod.Put, request.method)
        assertEquals("http://test-server/api/v1/recipes/a%2Fb", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
        assertEquals(storedSoup, Json.decodeFromString<Recipe>((request.body as TextContent).text))
    }

    @Test
    fun updateRecipe_serverReturns200_returnsTheStoredRecipeAndAnnouncesTheChange() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)
        val changes = async(start = CoroutineStart.UNDISPATCHED) { repository.changes.first() }

        val saved = repository.updateRecipe(storedSoup, key)

        assertEquals(soup.copy(id = "new-id"), saved)
        assertEquals(Unit, changes.await())
    }

    @Test
    fun updateRecipe_serverReturns409_failsWithConflictHoldingTheStoredRecipe() = runTest {
        val stored = """{"id":"a/b","title":"Soup edited elsewhere","steps":["Simmer."],"servings":4,"version":4,"canEdit":true}"""
        val body = """{"code":"EDIT_CONFLICT","message":"Saved somewhere else.","current":$stored}"""
        val server = Server { respond(body, HttpStatusCode.Conflict, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.updateRecipe(storedSoup, key) }.error

        val expected = Recipe("a/b", "Soup edited elsewhere", steps = listOf("Simmer."), servings = 4, version = 4, canEdit = true)
        assertEquals(DataError.Conflict(expected), error)
    }

    @Test
    fun updateRecipe_serverReturns400_failsWithTheInvalidFields() = runTest {
        val body = """{"errors":[{"field":"title","message":"Title is required."}]}"""
        val server = Server { respond(body, HttpStatusCode.BadRequest, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.updateRecipe(storedSoup, key) }.error

        assertEquals(DataError.Invalid(listOf(FieldError("title", "Title is required."))), error)
    }

    @Test
    fun updateRecipe_serverReturns403_failsWithUnauthorized() = runTest {
        val server = Server { respond("", HttpStatusCode.Forbidden) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.updateRecipe(storedSoup, key) }.error

        assertEquals(DataError.Unauthorized, error)
    }

    @Test
    fun updateRecipe_signedOut_failsWithUnauthorizedWithoutAsking() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", FakeAuthService())

        val error = assertFailsWith<DataException> { repository.updateRecipe(storedSoup, key) }.error

        assertEquals(DataError.Unauthorized, error)
        assertEquals(emptyList(), server.requests)
    }

    @Test
    fun createRecipe_fieldErrorHasACode_keepsIt() = runTest {
        val body = """{"code":"INVALID_RECIPE","message":"Invalid.","errors":[""" +
            """{"field":"servings","message":"Servings is required.","code":"SERVINGS_REQUIRED"}]}"""
        val server = Server { respond(body, HttpStatusCode.BadRequest, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.createRecipe(soup, key) }.error

        val expected = FieldError("servings", FieldErrorCode.SERVINGS_REQUIRED, "Servings is required.")
        assertEquals(DataError.Invalid(listOf(expected)), error)
    }

    @Test
    fun createRecipe_serverCouldNotReadTheRequest_failsWithServer() = runTest {
        val body = """{"code":"INVALID_REQUEST","message":"The request couldn't be read."}"""
        val server = Server { respond(body, HttpStatusCode.BadRequest, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.createRecipe(soup, key) }.error

        assertEquals(DataError.Server, error)
    }

    @Test
    fun getRecipes_tooManyRequestsCode_failsWithTooManyRequests() = runTest {
        val body = """{"code":"TOO_MANY_REQUESTS","message":"Too many requests."}"""
        val repository = repositoryRespondingWith(body, status = HttpStatusCode.TooManyRequests)

        val error = errorOf(repository)

        assertEquals(DataError.TooManyRequests, error)
    }

    @Test
    fun getRecipes_codeTheAppDoesNotKnow_failsWithTheServersText() = runTest {
        val body = """{"code":"DAILY_LIMIT","message":"You've reached today's limit."}"""
        val repository = repositoryRespondingWith(body, status = HttpStatusCode.TooManyRequests)

        val error = errorOf(repository)

        assertEquals(DataError.Rejected("You've reached today's limit."), error)
    }

    @Test
    fun createRecipe_withAKey_sendsItAndTheAttempt() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.Created, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        repository.createRecipe(soup, key)

        val headers = server.requests.single().headers
        assertEquals(key.id to "2", headers[SaveKey.ID_HEADER] to headers[SaveKey.ATTEMPT_HEADER])
    }

    @Test
    fun updateRecipe_withAKey_sendsItAndTheAttempt() = runTest {
        val server = Server { respond(createdSoup(), HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        repository.updateRecipe(storedSoup, key)

        val headers = server.requests.single().headers
        assertEquals(key.id to "2", headers[SaveKey.ID_HEADER] to headers[SaveKey.ATTEMPT_HEADER])
    }

    private val translationJson = """{"language":"es","recipeVersion":2,"machineTranslated":true,"title":"Sopa","steps":["Hierve."]}"""
    private val sopa = TranslatedRecipe("es", recipeVersion = 2, machineTranslated = true, title = "Sopa", steps = listOf("Hierve."))

    /** Has no translation stored, and makes one when asked. */
    private fun translatingServer(status: HttpStatusCode = HttpStatusCode.OK) = Server { request ->
        if (request.method == HttpMethod.Get) respond("", HttpStatusCode.NotFound) else respond(translationJson, status, jsonHeaders)
    }

    @Test
    fun getTranslation_serverHasIt_returnsItWithoutASignIn() = runTest {
        val server = Server { respond(translationJson, HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", FakeAuthService())

        val translation = repository.getTranslation("a/b", "es")

        assertEquals(sopa, translation)
        assertEquals(listOf("http://test-server/api/v1/recipes/a%2Fb/translations/es"), server.requests.map { it.url.toString() })
    }

    @Test
    fun getTranslation_noneYetAndSignedIn_asksTheServerToMakeIt() = runTest {
        val server = translatingServer()
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val translation = repository.getTranslation("a", "es")

        assertEquals(sopa, translation)
        assertEquals(listOf(HttpMethod.Get, HttpMethod.Post), server.requests.map { it.method })
        assertEquals("Bearer fake-id-token", server.requests.last().headers[HttpHeaders.Authorization])
    }

    @Test
    fun getTranslation_noneYetAndSignedOut_failsWithoutAskingForOne() = runTest {
        val server = translatingServer()
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", FakeAuthService())

        val error = assertFailsWith<DataException> { repository.getTranslation("a", "es") }.error

        assertEquals(DataError.Unauthorized, error)
        assertEquals(listOf(HttpMethod.Get), server.requests.map { it.method })
    }

    @Test
    fun getTranslation_serverCannotTranslate_failsWithServer() = runTest {
        val server = translatingServer(status = HttpStatusCode.ServiceUnavailable)
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.getTranslation("a", "es") }.error

        assertEquals(DataError.Server, error)
    }

    @Test
    fun getTranslation_limitReached_failsWithWhichOne() = runTest {
        val answers = listOf(
            HttpStatusCode.TooManyRequests to """{"code":"DAILY_TRANSLATION_LIMIT","message":"Tomorrow."}""",
            HttpStatusCode.ServiceUnavailable to """{"code":"TRANSLATIONS_PAUSED","message":"Next month."}""",
        )

        val errors = answers.map { (status, body) ->
            val server = Server { request ->
                if (request.method == HttpMethod.Get) respond("", HttpStatusCode.NotFound) else respond(body, status, jsonHeaders)
            }
            val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)
            assertFailsWith<DataException> { repository.getTranslation("a", "es") }.error
        }

        assertEquals(listOf(DataError.DailyTranslationLimit, DataError.TranslationsPaused), errors)
    }

    @Test
    fun getTranslation_lookingItUpFails_doesNotAskForANewOne() = runTest {
        val server = Server { respond("", HttpStatusCode.TooManyRequests) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val error = assertFailsWith<DataException> { repository.getTranslation("a", "es") }.error

        assertEquals(DataError.TooManyRequests, error)
        assertEquals(1, server.requests.size)
    }

    // Deleting one's own recipe (RC-54).

    @Test
    fun getRecipes_signedInOrOut_sendsTheTokenOnlyWhenSignedIn() = runTest {
        val server = Server { respond("[]", HttpStatusCode.OK, jsonHeaders) }

        listOf(signedIn, FakeAuthService()).forEach {
            KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", it).getRecipes()
        }

        assertEquals(listOf("Bearer fake-id-token", null), server.requests.map { it.headers[HttpHeaders.Authorization] })
    }

    @Test
    fun deleteRecipe_deletedNowOrBefore_returnsNull() = runTest {
        val answers = mutableListOf(HttpStatusCode.NoContent, HttpStatusCode.NotFound)
        val server = Server { respond("", answers.removeAt(0)) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)
        val changes = async(start = CoroutineStart.UNDISPATCHED) { repository.changes.first() }

        val left = List(2) { repository.deleteRecipe("a/b", withNotice = false) }

        val request = server.requests.first()
        assertEquals(listOf<Recipe?>(null, null), left)
        assertEquals(HttpMethod.Delete, request.method)
        assertEquals("http://test-server/api/v1/recipes/a%2Fb", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
        assertEquals(Unit, changes.await())
    }

    @Test
    fun deleteRecipe_withNotice_asksForItAndReturnsTheDate() = runTest {
        val server = Server { respond("""{"id":"a","title":"Soup","removalDate":"2027-01-31"}""", HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val pending = repository.deleteRecipe("a", withNotice = true)

        assertEquals("2027-01-31", pending?.removalDate)
        assertEquals("http://test-server/api/v1/recipes/a?notice=true", server.requests.single().url.toString())
    }

    @Test
    fun deleteRecipe_refused_failsWithTheReason() = runTest {
        val answers = mutableListOf(HttpStatusCode.Forbidden, HttpStatusCode.InternalServerError)
        val server = Server { respond("", answers.removeAt(0)) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)

        val errors = List(2) { assertFailsWith<DataException> { repository.deleteRecipe("a", withNotice = false) }.error }

        assertEquals(listOf(DataError.Unauthorized, DataError.Server), errors)
    }

    @Test
    fun keepRecipe_signedIn_cancelsTheRemovalAndReturnsTheRecipe() = runTest {
        val server = Server { respond("""{"id":"a/b","title":"Soup"}""", HttpStatusCode.OK, jsonHeaders) }
        val repository = KtorRecipeRepository(createHttpClient(server.engine), "http://test-server", signedIn)
        val changes = async(start = CoroutineStart.UNDISPATCHED) { repository.changes.first() }

        val kept = repository.keepRecipe("a/b")

        val request = server.requests.single()
        assertEquals(Recipe("a/b", "Soup"), kept)
        assertEquals(HttpMethod.Delete, request.method)
        assertEquals("http://test-server/api/v1/recipes/a%2Fb/removal", request.url.toString())
        assertEquals(Unit, changes.await())
    }
}
