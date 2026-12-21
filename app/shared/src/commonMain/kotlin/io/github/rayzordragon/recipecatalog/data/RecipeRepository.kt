package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.ValidationErrors
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.appendEncodedPathSegments
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Source of recipes for the app. */
interface RecipeRepository {
    /**
     * Fetches all recipes, or with a [tag] only those that have it (the server
     * filters).
     *
     * @throws DataException if the server can't be reached or answers with an error.
     */
    suspend fun getRecipes(tag: String? = null): List<Recipe>

    /**
     * Fetches the recipe with [id].
     *
     * @throws DataException with [DataError.NotFound] if there's no such recipe,
     *   or another [DataError] if the server can't be reached or answers with an error.
     */
    suspend fun getRecipe(id: String): Recipe

    /**
     * Adds [recipe] as the signed-in user's (RC-45). The server picks its id,
     * so the one in [recipe] is ignored. Returns the recipe as stored.
     *
     * @throws DataException with [DataError.Invalid] naming the fields the
     *   server rejected, [DataError.Unauthorized] when signed out, or another
     *   [DataError] if the server can't be reached or fails.
     */
    suspend fun createRecipe(recipe: Recipe): Recipe

    /**
     * Emits after this repository changed the recipes, such as [createRecipe],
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

    private val baseUrl = baseUrl.trimEnd('/')

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: Flow<Unit> = _changes.asSharedFlow()

    override suspend fun getRecipes(tag: String?): List<Recipe> = runCatchingData {
        client.get("$baseUrl/recipes") {
            if (tag != null) parameter("tag", tag)
        }.body()
    }

    override suspend fun getRecipe(id: String): Recipe = runCatchingData {
        // Encoded by hand: appendPathSegments would split an id containing "/" into two segments.
        client.get(baseUrl) { url { appendEncodedPathSegments("recipes", id.encodeURLParameter()) } }.body()
    }

    override suspend fun createRecipe(recipe: Recipe): Recipe = runCatchingData {
        val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
        val created: Recipe = try {
            client.post("$baseUrl/recipes") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(recipe)
            }.body()
        } catch (e: ClientRequestException) {
            if (e.response.status != HttpStatusCode.BadRequest) throw e
            throw DataException(DataError.Invalid(e.response.body<ValidationErrors>().errors), e)
        }
        _changes.tryEmit(Unit)
        created
    }
}
