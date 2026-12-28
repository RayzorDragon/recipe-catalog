package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.MAX_ALT_TEXT_LENGTH
import io.github.rayzordragon.recipecatalog.MAX_IMAGE_BYTES
import io.github.rayzordragon.recipecatalog.MAX_RECIPE_IMAGES
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.MAX_UPLOAD_KEY_LENGTH
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.data.FakeImageStore
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.data.ImageStore
import io.github.rayzordragon.recipecatalog.data.sampleRecipes
import io.github.rayzordragon.recipecatalog.data.testPhoto
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.HttpClient
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** `POST /recipes/{id}/images` and `GET /images/{id}` (RC-29), and `PUT /recipes/{id}/images` (RC-50). */
class ImageRoutesTest {

    private val keys = FakeFirebaseKeys()
    private val recipes = FakeRecipeRepository(sampleRecipes)
    private val images = FakeImageStore()
    private val soup = Recipe(id = "ada-soup", title = "Tomato Soup", steps = listOf("Simmer."), servings = 4)

    init {
        runBlocking { recipes.save(soup, ownerId = "ada") }
    }

    private fun testApp(store: ImageStore? = images, block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application {
            module(recipes, FakeUserRepository(), FakeDeviceRepository(), auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys), images = store)
        }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun HttpClient.upload(
        file: ByteArray?,
        altText: String? = null,
        id: String = soup.id,
        token: String? = keys.token(uid = "ada"),
        key: String? = null,
    ): HttpResponse = post("/api/v1/recipes/$id/images") {
        if (token != null) bearerAuth(token)
        setBody(
            MultiPartFormDataContent(
                formData {
                    if (altText != null) append("altText", altText)
                    if (key != null) append("key", key)
                    if (file != null) {
                        append("image", file, Headers.build { append(HttpHeaders.ContentDisposition, "filename=\"photo.jpg\"") })
                    }
                },
            ),
        )
    }

    private suspend fun HttpClient.arrange(
        arrangement: RecipeImageArrangement,
        id: String = soup.id,
        token: String? = keys.token(uid = "ada"),
    ): HttpResponse = put("/api/v1/recipes/$id/images") {
        if (token != null) bearerAuth(token)
        contentType(ContentType.Application.Json)
        setBody(arrangement)
    }

    private fun storedImages() = runBlocking { recipes.byId(soup.id) }?.images

    @Test
    fun postImage_owner_returns201AndAddsItToTheRecipe() = testApp { json ->
        val response = json.upload(testPhoto(), altText = " A bowl of soup ")

        val image = response.body<RecipeImage>()
        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals("A bowl of soup", image.altText)
        assertEquals(listOf(image), storedImages())
        assertEquals(setOf(image.id), images.photos.keys)
    }

    @Test
    fun postImage_second_goesAfterTheCover() = testApp { json ->
        val cover = json.upload(testPhoto()).body<RecipeImage>()

        val second = json.upload(testPhoto()).body<RecipeImage>()

        assertEquals(listOf(cover, second), storedImages())
    }

    @Test
    fun postImage_over10Mb_returns413WithACode() = testApp { json ->
        // One just over the limit, so its size alone in the request doesn't give it away, and one far over.
        val responses = listOf(MAX_IMAGE_BYTES + 1, MAX_IMAGE_BYTES + 1024 * 1024).map { json.upload(ByteArray(it)) }

        responses.forEach {
            assertEquals(HttpStatusCode.PayloadTooLarge, it.status)
            assertEquals("IMAGE_TOO_LARGE", it.body<ApiError>().code)
        }
        assertEquals(emptyList(), storedImages())
    }

    @Test
    fun postImage_exactly10Mb_isAccepted() = testApp { json ->
        // Whatever follows a JPEG's end is ignored, so this is a valid photo of exactly the limit.
        val response = json.upload(testPhoto().copyOf(MAX_IMAGE_BYTES))

        assertEquals(HttpStatusCode.Created, response.status)
    }

    @Test
    fun postImage_unsupportedFormat_returns415WithACode() = testApp { json ->
        val response = json.upload(testPhoto(format = "gif"))

        assertEquals(HttpStatusCode.UnsupportedMediaType, response.status)
        assertEquals("UNSUPPORTED_IMAGE", response.body<ApiError>().code)
        assertEquals(emptyList(), storedImages())
    }

    @Test
    fun postImage_recipeIsFull_returns400AndKeepsNoFile() = testApp { json ->
        runBlocking { repeat(MAX_RECIPE_IMAGES) { recipes.addImage(soup.id, RecipeImage("image-$it")) } }

        val response = json.upload(testPhoto())

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals("TOO_MANY_IMAGES", response.body<ApiError>().code)
        assertEquals(emptySet(), images.photos.keys)
    }

    @Test
    fun postImage_noFileOrAltTextTooLong_returns400() = testApp { json ->
        val responses = listOf(json.upload(file = null), json.upload(testPhoto(), altText = "a".repeat(MAX_ALT_TEXT_LENGTH + 1)))

        assertEquals(List(2) { HttpStatusCode.BadRequest }, responses.map { it.status })
        assertEquals(emptyList(), storedImages())
    }

    @Test
    fun postImage_notTheOwner_isRefused() = testApp { json ->
        val statuses = listOf(
            json.upload(testPhoto(), token = null),
            json.upload(testPhoto(), token = keys.token(uid = "grace")),
            json.upload(testPhoto(), id = "no-such-recipe"),
        ).map { it.status }

        assertEquals(listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden, HttpStatusCode.NotFound), statuses)
        assertEquals(emptySet(), images.photos.keys)
    }

    @Test
    fun postImage_serverWithoutAFolder_returns503() = testApp(store = null) { json ->
        val response = json.upload(testPhoto())

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
    }

    @Test
    fun getImage_storedPhoto_servesEachSizeToKeep() = testApp { json ->
        val id = json.upload(testPhoto(1000, 500)).body<RecipeImage>().id

        val (full, thumbnail) = listOf("/api/v1/images/$id", "/api/v1/images/$id/thumbnail").map { client.get(it) }

        assertContentEquals(images.photos.getValue(id).full, full.bodyAsBytes())
        assertContentEquals(images.photos.getValue(id).thumbnail, thumbnail.bodyAsBytes())
        assertEquals(ContentType.Image.JPEG, thumbnail.contentType())
        assertEquals("public, max-age=31536000, immutable", thumbnail.headers[HttpHeaders.CacheControl])
    }

    @Test
    fun getImage_unknownIdOrNoFolder_returns404() {
        val statuses = mutableListOf<HttpStatusCode>()

        testApp { statuses += client.get("/api/v1/images/nope").status }
        testApp(store = null) { statuses += client.get("/api/v1/images/nope/thumbnail").status }

        assertEquals(List(2) { HttpStatusCode.NotFound }, statuses)
    }

    @Test
    fun postImage_sameKeyAgain_answersWithTheSamePhoto() = testApp { json ->
        val first = json.upload(testPhoto(), key = "photo-1")

        val retry = json.upload(testPhoto(), key = "photo-1")

        assertEquals(HttpStatusCode.Created, retry.status)
        assertEquals(first.body<RecipeImage>(), retry.body<RecipeImage>())
        assertEquals(1, storedImages()?.size)
        assertEquals(1, images.photos.size)
    }

    @Test
    fun postImage_keyTooLong_returns400() = testApp { json ->
        val response = json.upload(testPhoto(), key = "k".repeat(MAX_UPLOAD_KEY_LENGTH + 1))

        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun putImages_newOrderTextAndRemoval_answersWithThemAndDeletesTheFile() = testApp { json ->
        val (a, b, c) = List(3) { json.upload(testPhoto()).body<RecipeImage>() }

        val response = json.arrange(RecipeImageArrangement(listOf(c.copy(altText = " Soup "), a.copy(altText = " ")), removed = listOf(b.id)))

        val expected = listOf(c.copy(altText = "Soup"), a)
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(expected, response.body<List<RecipeImage>>())
        assertEquals(expected, storedImages())
        assertEquals(setOf(a.id, c.id), images.photos.keys)
    }

    @Test
    fun putImages_anotherRecipesPhoto_leavesItAlone() = testApp { json ->
        runBlocking { recipes.save(soup.copy(id = "grace-soup"), ownerId = "grace") }
        val other = json.upload(testPhoto(), id = "grace-soup", token = keys.token(uid = "grace")).body<RecipeImage>()

        val response = json.arrange(RecipeImageArrangement(listOf(other), removed = listOf(other.id)))

        assertEquals(emptyList(), response.body<List<RecipeImage>>())
        assertEquals(setOf(other.id), images.photos.keys)
    }

    @Test
    fun putImages_altTextTooLong_returns400() = testApp { json ->
        val image = json.upload(testPhoto()).body<RecipeImage>()

        val response = json.arrange(RecipeImageArrangement(listOf(image.copy(altText = "a".repeat(MAX_ALT_TEXT_LENGTH + 1)))))

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(listOf(image), storedImages())
    }

    @Test
    fun putImages_notTheOwner_isRefused() = testApp { json ->
        val nothing = RecipeImageArrangement(emptyList())

        val statuses = listOf(
            json.arrange(nothing, token = null),
            json.arrange(nothing, token = keys.token(uid = "grace")),
            json.arrange(nothing, id = "no-such-recipe"),
        ).map { it.status }

        assertEquals(listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden, HttpStatusCode.NotFound), statuses)
    }
}
