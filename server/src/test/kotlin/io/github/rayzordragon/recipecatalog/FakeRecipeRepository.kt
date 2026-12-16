package io.github.rayzordragon.recipecatalog

/** An in-memory [RecipeRepository] fake for route tests that don't need a database. */
class FakeRecipeRepository(initial: List<Recipe> = emptyList()) : RecipeRepository {
    private val recipes = LinkedHashMap<String, Recipe>().apply { initial.forEach { put(it.id, it) } }

    override suspend fun all(tag: String?) =
        recipes.values.filter { tag == null || tag in it.tags }

    override suspend fun byId(id: String) = recipes[id]

    override suspend fun save(recipe: Recipe) {
        recipes[recipe.id] = recipe
    }
}
