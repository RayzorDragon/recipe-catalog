package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.API_V1_PATH
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.appendEncodedPathSegments
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.headersOf
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Source of recipes for the app. */
interface RecipeRepository {
    /**
     * Fetches all recipes, or with a [tag] only those that have it, or with a
     * [dietaryLabel] (a `DietaryLabel.code`, RC-31) only those labeled with it.
     * The server filters. When signed in, it sends the sign-in token, so the
     * user's own recipes that are going away are listed too (RC-54).
     *
     * @throws DataException if the server can't be reached or answers with an error.
     */
    suspend fun getRecipes(tag: String? = null, dietaryLabel: String? = null): List<Recipe>

    /**
     * Fetches the recipe with [id]. When signed in, it sends the sign-in token,
     * so [Recipe.canEdit] says whether this user may edit it (RC-46). With a
     * [version], that version of it, which can be an older one (RC-120).
     *
     * @throws DataException with [DataError.NotFound] if there's no such recipe or version,
     *   or another [DataError] if the server can't be reached or answers with an error.
     */
    suspend fun getRecipe(id: String, version: Int? = null): Recipe

    /**
     * Adds [recipe] as the signed-in user's (RC-45). The server picks its id,
     * so the one in [recipe] is ignored. Returns the recipe as stored.
     *
     * [key] is the form's (RC-126): calling again with its next attempt, after
     * a failure that may have come too late to stop the save, goes over the
     * recipe that was added instead of adding another.
     *
     * @throws DataException with [DataError.Conflict] holding the stored recipe
     *   when an earlier attempt added it and it was changed elsewhere since,
     *   [DataError.Invalid] naming the fields the
     *   server rejected, [DataError.Unauthorized] when signed out, or another
     *   [DataError] if the server can't be reached or fails.
     */
    suspend fun createRecipe(recipe: Recipe, key: SaveKey): Recipe

    /**
     * Saves [recipe] over the stored one with its id (RC-46). [Recipe.version]
     * must be the version the edit started from. [key] is the form's: an attempt
     * after one that was stored after all isn't a conflict (RC-126). Returns
     * the recipe as stored, with its new version.
     *
     * @throws DataException with [DataError.Conflict] holding the stored recipe
     *   when it was saved since that version, [DataError.Invalid] naming the
     *   fields the server rejected, [DataError.Unauthorized] when signed out or
     *   not the owner, or another [DataError] if the server can't be reached or fails.
     */
    suspend fun updateRecipe(recipe: Recipe, key: SaveKey): Recipe

    /**
     * Adds a copy of recipe [id], as it is on the server now, as the signed-in
     * user's own (RC-43). The copy credits the original ([Recipe.adaptedFrom])
     * and has none of its photos. Returns the copy.
     *
     * Calling again with the same [key], after a failure that may have come too
     * late to stop it, returns the copy that was made instead of making another.
     *
     * @throws DataException with [DataError.Unauthorized] when signed out,
     *   [DataError.NotFound] if there's no such recipe any more, or another
     *   [DataError] if the server can't be reached or fails.
     */
    suspend fun copyRecipe(id: String, key: SaveKey): Recipe

    /**
     * The other cooks' recipes that are going away and that the signed-in
     * user's recipes are made from (RC-40), the first to go first.
     *
     * @throws DataException with [DataError.Unauthorized] when signed out, or
     *   another [DataError] if the server can't be reached or fails.
     */
    suspend fun getRemovalNotices(): List<RemovalNotice>

    /**
     * Gives the signed-in user their own copy of recipe [linkedId], which is
     * going away, and has their recipe [recipeId] use the copy instead
     * (RC-40). Returns [recipeId] as stored. Calling it again after a failure
     * never makes a second copy.
     *
     * @throws DataException as [copyRecipe] does.
     */
    suspend fun saveLinkedCopy(recipeId: String, linkedId: String): Recipe

    /**
     * Deletes the signed-in user's recipe [id] (RC-54). Returns null when it's
     * gone, also when it was before. When other people's recipes use it, it
     * stays for 30 days and is returned with its [Recipe.removalDate].
     *
     * Pass [withNotice] when the user was told it will stay that long: then it
     * does, even if nobody else uses it by now.
     *
     * @throws DataException with [DataError.Unauthorized] when signed out or
     *   not the owner, or another [DataError] if the server can't be reached or fails.
     */
    suspend fun deleteRecipe(id: String, withNotice: Boolean): Recipe?

    /**
     * Keeps the signed-in user's recipe [id], which was going away, after all
     * (RC-54). Returns it as stored.
     *
     * @throws DataException as [deleteRecipe] does, and with
     *   [DataError.NotFound] if it's already gone.
     */
    suspend fun keepRecipe(id: String): Recipe

    /**
     * Adds a photo to the signed-in user's recipe [recipeId], after the ones it
     * has (RC-50). [altText] describes it for screen readers. Returns the photo
     * as stored.
     *
     * [key] is the app's own for this photo: calling again with it, after a
     * failure that may have come too late to stop the upload, returns the
     * photo that was added instead of adding another.
     *
     * @throws DataException with [DataError.Unauthorized] when signed out or
     *   not the owner, or another [DataError] if the server can't be reached or refuses it.
     */
    suspend fun addPhoto(recipeId: String, jpeg: ByteArray, altText: String?, key: String): RecipeImage

    /**
     * Puts recipe [recipeId]'s photos in the order of [arrangement], with its
     * descriptions, and deletes the ones it says (RC-50).
     *
     * @throws DataException as [addPhoto] does.
     */
    suspend fun arrangePhotos(recipeId: String, arrangement: RecipeImageArrangement)

    /**
     * Recipe [recipeId]'s text in [language], a BCP 47 tag (RC-76). One the
     * server has comes right away and needs no sign-in. Otherwise the server
     * makes it, which takes several seconds and needs one. It's saved there
     * even if this is cancelled, so asking again later is quick.
     *
     * @throws DataException with [DataError.Unauthorized] when it has to be
     *   made and nobody is signed in, or another [DataError] if the server
     *   can't be reached or can't translate it.
     */
    suspend fun getTranslation(recipeId: String, language: String): TranslatedRecipe

    /**
     * Emits after this repository changed the recipes, such as [createRecipe], [copyRecipe] or [updateRecipe],
     * so screens showing them can load again.
     */
    val changes: Flow<Unit>
}

/**
 * [RecipeRepository] backed by the recipe server's HTTP API.
 *
 * @param baseUrl the server's address, e.g. `https://api.example.com`. Each app
 *   picks it per build type: the local dev server in debug, the public host in release.
 */
class KtorRecipeRepository(
    private val client: HttpClient,
    baseUrl: String,
    private val authService: AuthService,
) : RecipeRepository {

    private val apiUrl = baseUrl.trimEnd('/') + API_V1_PATH

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: Flow<Unit> = _changes.asSharedFlow()

    override suspend fun getRecipes(tag: String?, dietaryLabel: String?): List<Recipe> = runCatchingData {
        val token = authService.idToken()
        client.get("$apiUrl/recipes") {
            if (token != null) bearerAuth(token)
            if (tag != null) parameter("tag", tag)
            if (dietaryLabel != null) parameter("label", dietaryLabel)
        }.body()
    }

    override suspend fun getRecipe(id: String, version: Int?): Recipe = runCatchingData {
        val token = authService.idToken()
        client.get(apiUrl) {
            recipeUrl(id)
            if (version != null) parameter("version", version)
            if (token != null) bearerAuth(token)
        }.body()
    }

    override suspend fun createRecipe(recipe: Recipe, key: SaveKey): Recipe = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        val created: Recipe = client.post("$apiUrl/recipes") {
            bearerAuth(token)
            saveKey(key)
            contentType(ContentType.Application.Json)
            setBody(recipe)
        }.body()
        _changes.tryEmit(Unit)
        created
    }

    override suspend fun updateRecipe(recipe: Recipe, key: SaveKey): Recipe = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        val saved: Recipe = client.put(apiUrl) {
            recipeUrl(recipe.id)
            bearerAuth(token)
            saveKey(key)
            contentType(ContentType.Application.Json)
            setBody(recipe)
        }.body()
        _changes.tryEmit(Unit)
        saved
    }

    override suspend fun copyRecipe(id: String, key: SaveKey): Recipe = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        val copy: Recipe = client.post(apiUrl) {
            url { appendEncodedPathSegments("recipes", id.encodeURLParameter(), "copy") }
            bearerAuth(token)
            saveKey(key)
        }.body()
        _changes.tryEmit(Unit)
        copy
    }

    override suspend fun getRemovalNotices(): List<RemovalNotice> = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        client.get("$apiUrl/me/removal-notices") { bearerAuth(token) }.body()
    }

    override suspend fun saveLinkedCopy(recipeId: String, linkedId: String): Recipe = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        val changed: Recipe = client.post(apiUrl) {
            url { appendEncodedPathSegments("recipes", recipeId.encodeURLParameter(), "links", linkedId.encodeURLParameter(), "copy") }
            bearerAuth(token)
        }.body()
        _changes.tryEmit(Unit)
        changed
    }

    override suspend fun deleteRecipe(id: String, withNotice: Boolean): Recipe? = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        val response = client.delete(apiUrl) {
            recipeUrl(id)
            if (withNotice) parameter("notice", true)
            bearerAuth(token)
            // 404: an earlier try deleted it after all, or another phone did.
            expectSuccess = false
        }
        val pending: Recipe? = when {
            response.status == HttpStatusCode.NoContent || response.status == HttpStatusCode.NotFound -> null
            response.status.isSuccess() -> response.body()
            else -> throw ResponseException(response, response.bodyAsText())
        }
        _changes.tryEmit(Unit)
        pending
    }

    override suspend fun keepRecipe(id: String): Recipe = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        val kept: Recipe = client.delete(apiUrl) {
            url { appendEncodedPathSegments("recipes", id.encodeURLParameter(), "removal") }
            bearerAuth(token)
        }.body()
        _changes.tryEmit(Unit)
        kept
    }

    override suspend fun addPhoto(recipeId: String, jpeg: ByteArray, altText: String?, key: String): RecipeImage = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        val image: RecipeImage = client.post(apiUrl) {
            photosUrl(recipeId)
            bearerAuth(token)
            // Far more to send than a recipe, and mobile uploads are slow.
            timeout { requestTimeoutMillis = PHOTO_UPLOAD_TIMEOUT_MILLIS }
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("key", key)
                        if (altText != null) append("altText", altText)
                        append(
                            "image",
                            jpeg,
                            headersOf(
                                HttpHeaders.ContentType to listOf(ContentType.Image.JPEG.toString()),
                                HttpHeaders.ContentDisposition to listOf("filename=\"photo.jpg\""),
                            ),
                        )
                    },
                ),
            )
        }.body()
        _changes.tryEmit(Unit)
        image
    }

    override suspend fun arrangePhotos(recipeId: String, arrangement: RecipeImageArrangement) = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        client.put(apiUrl) {
            photosUrl(recipeId)
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(arrangement)
        }
        _changes.tryEmit(Unit)
        Unit
    }

    override suspend fun getTranslation(recipeId: String, language: String): TranslatedRecipe = runCatchingData {
        val stored = client.get(apiUrl) {
            translationUrl(recipeId, language)
            // 404 only says it has to be made.
            expectSuccess = false
        }
        when {
            stored.status.isSuccess() -> return@runCatchingData stored.body()
            stored.status != HttpStatusCode.NotFound -> throw ResponseException(stored, stored.bodyAsText())
        }
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        client.post(apiUrl) {
            translationUrl(recipeId, language)
            bearerAuth(token)
            // The server answers only once it's done. The socket's own limit also has to allow for that silence.
            timeout {
                requestTimeoutMillis = TRANSLATION_TIMEOUT_MILLIS
                socketTimeoutMillis = TRANSLATION_TIMEOUT_MILLIS
            }
        }.body()
    }

    private fun HttpRequestBuilder.saveKey(key: SaveKey) {
        header(SaveKey.ID_HEADER, key.id)
        header(SaveKey.ATTEMPT_HEADER, key.attempt)
    }

    // Encoded by hand: appendPathSegments would split an id containing "/" into two segments.
    private fun HttpRequestBuilder.recipeUrl(id: String) =
        url { appendEncodedPathSegments("recipes", id.encodeURLParameter()) }

    private fun HttpRequestBuilder.photosUrl(recipeId: String) =
        url { appendEncodedPathSegments("recipes", recipeId.encodeURLParameter(), "images") }

    private fun HttpRequestBuilder.translationUrl(recipeId: String, language: String) =
        url { appendEncodedPathSegments("recipes", recipeId.encodeURLParameter(), "translations", language.encodeURLParameter()) }

    private companion object {
        const val PHOTO_UPLOAD_TIMEOUT_MILLIS = 60_000L

        /** Most take about 5 seconds; a long recipe that needs a second try takes far longer. */
        const val TRANSLATION_TIMEOUT_MILLIS = 60_000L
    }
}
