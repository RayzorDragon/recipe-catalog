package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Recipe
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter

/** Source of recipes for the app. */
interface RecipeRepository {
    /**
     * Fetches all recipes, or with a [tag] only those that have it (the server
     * filters).
     *
     * @throws DataException if the server can't be reached or answers with an error.
     */
    suspend fun getRecipes(tag: String? = null): List<Recipe>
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
) : RecipeRepository {

    private val baseUrl = baseUrl.trimEnd('/')

    override suspend fun getRecipes(tag: String?): List<Recipe> = runCatchingData {
        client.get("$baseUrl/recipes") {
            if (tag != null) parameter("tag", tag)
        }.body()
    }
}
