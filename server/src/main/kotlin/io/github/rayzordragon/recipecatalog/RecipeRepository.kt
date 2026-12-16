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

    /**
     * Adds [recipe], or replaces the one with the same id, ingredients, steps and
     * equipment included. Duplicate equipment is stored once ([withDistinctEquipment]).
     */
    suspend fun save(recipe: Recipe)
}

/** The `recipes` table, created by V1; V5 added notes, language and source, V6 servings and yield, V8 times. */
private object RecipesTable : Table("recipes") {
    val id = text("id")
    val title = text("title")
    val body = text("body")
    val notes = text("notes").nullable()
    val language = text("language")
    val sourceName = text("source_name").nullable()
    val sourceAuthor = text("source_author").nullable()
    val sourceUrl = text("source_url").nullable()
    val servings = integer("servings").nullable()
    val yieldLabel = text("yield_label").nullable()
    val prepMinutes = integer("prep_minutes").nullable()
    val cookMinutes = integer("cook_minutes").nullable()
    val totalMinutes = integer("total_minutes").nullable()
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

/** The `recipe_equipment` table, created by the V7 migration. */
private object EquipmentTable : Table("recipe_equipment") {
    val recipeId = text("recipe_id")
    val position = integer("position")
    val name = text("name")
    override val primaryKey = PrimaryKey(recipeId, position)
}

/** The `recipe_steps` table, created by the V4 migration. */
private object StepsTable : Table("recipe_steps") {
    val recipeId = text("recipe_id")
    val position = integer("position")
    val text = text("text")
    override val primaryKey = PrimaryKey(recipeId, position)
}

class PostgresRecipeRepository(dataSource: DataSource) : RecipeRepository {
    private val database = Database.connect(dataSource)

    override suspend fun all(): List<Recipe> = query {
        val ingredients = ingredientsByRecipe()
        val steps = stepsByRecipe()
        val equipment = equipmentByRecipe()
        RecipesTable.selectAll()
            .orderBy(RecipesTable.addedOrder)
            .map {
                val id = it[RecipesTable.id]
                it.toRecipe(ingredients[id].orEmpty(), steps[id].orEmpty(), equipment[id].orEmpty())
            }
    }

    override suspend fun byId(id: String): Recipe? = query {
        RecipesTable.selectAll()
            .where { RecipesTable.id eq id }
            .singleOrNull()
            ?.toRecipe(
                ingredientsByRecipe(id)[id].orEmpty(),
                stepsByRecipe(id)[id].orEmpty(),
                equipmentByRecipe(id)[id].orEmpty(),
            )
    }

    override suspend fun save(recipe: Recipe) {
        val equipment = recipe.withDistinctEquipment().equipment
        query {
            RecipesTable.upsert {
                it[id] = recipe.id
                it[title] = recipe.title
                it[body] = recipe.body
                it[notes] = recipe.notes
                it[language] = recipe.language
                it[sourceName] = recipe.source?.name
                it[sourceAuthor] = recipe.source?.author
                it[sourceUrl] = recipe.source?.url
                it[servings] = recipe.servings
                it[yieldLabel] = recipe.yieldLabel
                it[prepMinutes] = recipe.prepMinutes
                it[cookMinutes] = recipe.cookMinutes
                it[totalMinutes] = recipe.totalMinutes
            }
            // Replace the whole lists: simpler than diffing, and keeps positions 0..n-1.
            IngredientsTable.deleteWhere { recipeId eq recipe.id }
            IngredientsTable.batchInsert(recipe.ingredients.withIndex()) { (index, ingredient) ->
                this[IngredientsTable.recipeId] = recipe.id
                this[IngredientsTable.position] = index
                this[IngredientsTable.name] = ingredient.name
                this[IngredientsTable.quantity] = ingredient.quantity
                this[IngredientsTable.unit] = ingredient.unit
                this[IngredientsTable.note] = ingredient.note
            }
            StepsTable.deleteWhere { recipeId eq recipe.id }
            StepsTable.batchInsert(recipe.steps.withIndex()) { (index, step) ->
                this[StepsTable.recipeId] = recipe.id
                this[StepsTable.position] = index
                this[StepsTable.text] = step
            }
            EquipmentTable.deleteWhere { recipeId eq recipe.id }
            EquipmentTable.batchInsert(equipment.withIndex()) { (index, item) ->
                this[EquipmentTable.recipeId] = recipe.id
                this[EquipmentTable.position] = index
                this[EquipmentTable.name] = item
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

    /** Step texts in order, grouped by recipe id: for one recipe, or all if [onlyRecipeId] is null. */
    private fun stepsByRecipe(onlyRecipeId: String? = null): Map<String, List<String>> {
        val rows = if (onlyRecipeId == null) {
            StepsTable.selectAll()
        } else {
            StepsTable.selectAll().where { StepsTable.recipeId eq onlyRecipeId }
        }
        return rows
            .orderBy(StepsTable.recipeId to SortOrder.ASC, StepsTable.position to SortOrder.ASC)
            .groupBy({ it[StepsTable.recipeId] }, { it[StepsTable.text] })
    }

    /** Equipment in list order, grouped by recipe id: for one recipe, or all if [onlyRecipeId] is null. */
    private fun equipmentByRecipe(onlyRecipeId: String? = null): Map<String, List<String>> {
        val rows = if (onlyRecipeId == null) {
            EquipmentTable.selectAll()
        } else {
            EquipmentTable.selectAll().where { EquipmentTable.recipeId eq onlyRecipeId }
        }
        return rows
            .orderBy(EquipmentTable.recipeId to SortOrder.ASC, EquipmentTable.position to SortOrder.ASC)
            .groupBy({ it[EquipmentTable.recipeId] }, { it[EquipmentTable.name] })
    }

    private fun ResultRow.toRecipe(ingredients: List<Ingredient>, steps: List<String>, equipment: List<String>) = Recipe(
        id = this[RecipesTable.id],
        title = this[RecipesTable.title],
        body = this[RecipesTable.body],
        ingredients = ingredients,
        steps = steps,
        notes = this[RecipesTable.notes],
        language = this[RecipesTable.language],
        source = recipeSource(
            name = this[RecipesTable.sourceName],
            author = this[RecipesTable.sourceAuthor],
            url = this[RecipesTable.sourceUrl],
        ),
        servings = this[RecipesTable.servings],
        yieldLabel = this[RecipesTable.yieldLabel],
        equipment = equipment,
        prepMinutes = this[RecipesTable.prepMinutes],
        cookMinutes = this[RecipesTable.cookMinutes],
        totalMinutes = this[RecipesTable.totalMinutes],
    )

    /** The three source columns as one value; null when they're all empty. */
    private fun recipeSource(name: String?, author: String?, url: String?): RecipeSource? =
        if (name == null && author == null && url == null) null else RecipeSource(name, author, url)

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
