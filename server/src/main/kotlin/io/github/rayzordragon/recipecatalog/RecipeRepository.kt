package io.github.rayzordragon.recipecatalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.upsert
import javax.sql.DataSource

/** Where the server keeps its recipes. */
interface RecipeRepository {
    /** All recipes, in the order they were added. */
    suspend fun all(): List<Recipe>

    suspend fun byId(id: String): Recipe?

    /** Adds [recipe], or replaces the one with the same id. */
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

class PostgresRecipeRepository(dataSource: DataSource) : RecipeRepository {
    private val database = Database.connect(dataSource)

    override suspend fun all(): List<Recipe> = query {
        RecipesTable.selectAll()
            .orderBy(RecipesTable.addedOrder)
            .map { it.toRecipe() }
    }

    override suspend fun byId(id: String): Recipe? = query {
        RecipesTable.selectAll()
            .where { RecipesTable.id eq id }
            .singleOrNull()
            ?.toRecipe()
    }

    override suspend fun save(recipe: Recipe) {
        query {
            RecipesTable.upsert {
                it[id] = recipe.id
                it[title] = recipe.title
                it[body] = recipe.body
            }
        }
    }

    private fun org.jetbrains.exposed.v1.core.ResultRow.toRecipe() = Recipe(
        id = this[RecipesTable.id],
        title = this[RecipesTable.title],
        body = this[RecipesTable.body],
    )

    // JDBC blocks, so keep it off the server's request threads.
    private suspend fun <T> query(block: () -> T): T =
        withContext(Dispatchers.IO) { transaction(database) { block() } }
}
