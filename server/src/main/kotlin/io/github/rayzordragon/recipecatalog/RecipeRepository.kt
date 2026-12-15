package io.github.rayzordragon.recipecatalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.upsert
import javax.sql.DataSource

/** Where the server keeps its recipes. */
interface RecipeRepository {
    /** All recipes, in the order they were added. */
    suspend fun all(): List<Recipe>

    suspend fun byId(id: String): Recipe?

    /** Adds [recipe], or replaces the one with the same id, ingredients included. */
    suspend fun save(recipe: Recipe)
}

/** The `recipes` table, created by the V1 migration. */
private object RecipesTable : Table("recipes") {
    val id = text("id")
    val title = text("title")
    val body = text("body")
    val addedOrder = long("added_order").databaseGenerated()
    override val primaryKey = PrimaryKey(id)
}

/** The `recipe_ingredients` table, created by the V3 migration. */
private object IngredientsTable : Table("recipe_ingredients") {
    val recipeId = text("recipe_id")
    val position = integer("position")
    val name = text("name")
    val quantity = double("quantity").nullable()
    val unit = text("unit").nullable()
    val note = text("note").nullable()
    override val primaryKey = PrimaryKey(recipeId, position)
}

class PostgresRecipeRepository(dataSource: DataSource) : RecipeRepository {
    private val database = Database.connect(dataSource)

    override suspend fun all(): List<Recipe> = query {
        val ingredients = ingredientsByRecipe()
        RecipesTable.selectAll()
            .orderBy(RecipesTable.addedOrder)
            .map { it.toRecipe(ingredients[it[RecipesTable.id]].orEmpty()) }
    }

    override suspend fun byId(id: String): Recipe? = query {
        RecipesTable.selectAll()
            .where { RecipesTable.id eq id }
            .singleOrNull()
            ?.toRecipe(ingredientsByRecipe(id)[id].orEmpty())
    }

    override suspend fun save(recipe: Recipe) {
        query {
            RecipesTable.upsert {
                it[id] = recipe.id
                it[title] = recipe.title
                it[body] = recipe.body
            }
            // Replace the whole list: simpler than diffing, and keeps positions 0..n-1.
            IngredientsTable.deleteWhere { recipeId eq recipe.id }
            IngredientsTable.batchInsert(recipe.ingredients.withIndex()) { (index, ingredient) ->
                this[IngredientsTable.recipeId] = recipe.id
                this[IngredientsTable.position] = index
                this[IngredientsTable.name] = ingredient.name
                this[IngredientsTable.quantity] = ingredient.quantity
                this[IngredientsTable.unit] = ingredient.unit
                this[IngredientsTable.note] = ingredient.note
            }
        }
    }

    /** Ingredients in list order, grouped by recipe id: for one recipe, or all if [onlyRecipeId] is null. */
    private fun ingredientsByRecipe(onlyRecipeId: String? = null): Map<String, List<Ingredient>> {
        val rows = if (onlyRecipeId == null) {
            IngredientsTable.selectAll()
        } else {
            IngredientsTable.selectAll().where { IngredientsTable.recipeId eq onlyRecipeId }
        }
        return rows
            .orderBy(IngredientsTable.recipeId to SortOrder.ASC, IngredientsTable.position to SortOrder.ASC)
            .groupBy({ it[IngredientsTable.recipeId] }, { it.toIngredient() })
    }

    private fun ResultRow.toRecipe(ingredients: List<Ingredient>) = Recipe(
        id = this[RecipesTable.id],
        title = this[RecipesTable.title],
        body = this[RecipesTable.body],
        ingredients = ingredients,
    )

    private fun ResultRow.toIngredient() = Ingredient(
        name = this[IngredientsTable.name],
        quantity = this[IngredientsTable.quantity],
        unit = this[IngredientsTable.unit],
        note = this[IngredientsTable.note],
    )

    // JDBC blocks, so keep it off the server's request threads.
    private suspend fun <T> query(block: () -> T): T =
        withContext(Dispatchers.IO) { transaction(database) { block() } }
}
