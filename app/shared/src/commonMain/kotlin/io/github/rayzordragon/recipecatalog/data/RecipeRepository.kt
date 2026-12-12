package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Recipe
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get

/** Source of recipes for the app. */
interface RecipeRepository {
    /** Fetches all recipes. Throws if the server can't be reached or returns an error. */
    suspend fun getRecipes(): List<Recipe>
}

/** [RecipeRepository] backed by the recipe server's HTTP API. */
class KtorRecipeRepository(
    private val client: HttpClient,
    baseUrl: String = defaultApiBaseUrl,
) : RecipeRepository {

    private val baseUrl = baseUrl.trimEnd('/')

    override suspend fun getRecipes(): List<Recipe> =
        client.get("$baseUrl/recipes").body()
}
