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
        recipes[recipe.id] = recipe
    }

    override suspend fun ownership(id: String) =
        if (id in recipes) RecipeOwnership(owners[id]) else null
}
