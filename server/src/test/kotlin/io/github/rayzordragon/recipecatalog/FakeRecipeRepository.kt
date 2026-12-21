package io.github.rayzordragon.recipecatalog

/** An in-memory [RecipeRepository] fake for route tests that don't need a database. */
class FakeRecipeRepository(initial: List<Recipe> = emptyList()) : RecipeRepository {
    private val recipes = LinkedHashMap<String, Recipe>().apply { initial.forEach { put(it.id, it) } }

    override suspend fun all(tag: String?) =
        recipes.values.filter { tag == null || tag in it.tags }

    override suspend fun byId(id: String) = recipes[id]

    private val owners = HashMap<String, String?>()

    override suspend fun save(recipe: Recipe, ownerId: String?) {
        if (recipe.id !in recipes) owners[recipe.id] = ownerId
        recipes[recipe.id] = recipe.copy(version = (recipes[recipe.id]?.version ?: 0) + 1, canEdit = false)
    }

    override suspend fun update(recipe: Recipe): UpdateResult {
        val stored = recipes[recipe.id] ?: return UpdateResult.Missing
        if (stored.version != recipe.version) return UpdateResult.Stale
        recipes[recipe.id] = recipe.copy(version = recipe.version + 1, canEdit = false)
        return UpdateResult.Saved
    }

    override suspend fun ownership(id: String) =
        if (id in recipes) RecipeOwnership(owners[id]) else null
}
