package io.github.rayzordragon.recipecatalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.upsert
import javax.sql.DataSource

/** Where the server keeps its recipes. */
interface RecipeRepository {
    /**
     * All recipes, in the order they were added. With a [tag], only the
     * recipes that have it; pass it normalized ([normalizeTag]).
     */
    suspend fun all(tag: String? = null): List<Recipe>

    suspend fun byId(id: String): Recipe?

    /**
     * Adds [recipe], or replaces the one with the same id, ingredients, steps,
     * equipment and tags included. It's stored [normalized]: duplicate
     * equipment once, tags trimmed, lower-case and once each.
     * [Recipe.usedIn] is ignored: it's read from the other recipes' links.
     *
     * An ingredient's [Ingredient.recipeId] must name a recipe that exists, or
     * the save fails and nothing is written. Self-links and loops aren't
     * checked yet (RC-45).
     *
     * [ownerId] is the Firebase uid of the user adding it, stored only when
     * the recipe is new: replacing a recipe never changes its owner. Null
     * leaves a new recipe with no owner, which nobody can change.
     *
     * A new recipe is version 1; replacing one adds 1 to its stored version,
     * whatever [Recipe.version] says. [Recipe.canEdit] is ignored.
     */
    suspend fun save(recipe: Recipe, ownerId: String? = null)

    /**
     * Saves [recipe] over the stored one, like [save], but only if the stored
     * one is still [Recipe.version]: the version the edit started from (RC-46).
     * Returns [UpdateResult.Saved], [UpdateResult.Stale] if it has been saved
     * since (nothing is written), or [UpdateResult.Missing] if there's no such
     * recipe.
     */
    suspend fun update(recipe: Recipe): UpdateResult

    /** Who owns recipe [id], or null if there's no such recipe. */
    suspend fun ownership(id: String): RecipeOwnership?
}

/** What [RecipeRepository.update] did. */
enum class UpdateResult { Saved, Stale, Missing }


/** The `recipes` table, created by V1; V5 added notes, language and source, V6 servings and yield, V8 times, V10 the owner, V14 the version. */
private object RecipesTable : Table("recipes") {
    val id = text("id")
    val title = text("title")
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
    val ownerId = text("owner_id").nullable()
    val version = integer("version")
    val addedOrder = long("added_order").databaseGenerated()
    override val primaryKey = PrimaryKey(id)
}

/** The `recipe_ingredients` table, created by the V3 migration; V11 added the link to a component recipe. */
private object IngredientsTable : Table("recipe_ingredients") {
    val recipeId = text("recipe_id")
    val position = integer("position")
    val name = text("name")
    val quantity = double("quantity").nullable()
    val unit = text("unit").nullable()
    val note = text("note").nullable()
    val linkedRecipeId = text("linked_recipe_id").nullable()
    override val primaryKey = PrimaryKey(recipeId, position)
}

/** The `recipe_equipment` table, created by the V7 migration. */
private object EquipmentTable : Table("recipe_equipment") {
    val recipeId = text("recipe_id")
    val position = integer("position")
    val name = text("name")
    override val primaryKey = PrimaryKey(recipeId, position)
}

/** The `recipe_tags` table, created by the V9 migration. Tags are stored normalized. */
private object TagsTable : Table("recipe_tags") {
    val recipeId = text("recipe_id")
    val tag = text("tag")
    override val primaryKey = PrimaryKey(recipeId, tag)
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

    override suspend fun all(tag: String?): List<Recipe> = query {
        val ingredients = ingredientsByRecipe()
        val steps = stepsByRecipe()
        val equipment = equipmentByRecipe()
        val tags = tagsByRecipe()
        val usedIn = usedInByRecipe()
        val rows = if (tag == null) {
            RecipesTable.selectAll()
        } else {
            RecipesTable.selectAll().where {
                RecipesTable.id inSubQuery TagsTable.select(TagsTable.recipeId).where { TagsTable.tag eq tag }
            }
        }
        rows.orderBy(RecipesTable.addedOrder)
            .map {
                val id = it[RecipesTable.id]
                it.toRecipe(
                    ingredients[id].orEmpty(),
                    steps[id].orEmpty(),
                    equipment[id].orEmpty(),
                    tags[id].orEmpty(),
                    usedIn[id].orEmpty(),
                )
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
                tagsByRecipe(id)[id].orEmpty(),
                usedInByRecipe(id)[id].orEmpty(),
            )
    }

    override suspend fun save(recipe: Recipe, ownerId: String?) = query {
        write(recipe, ownerId, version = (lockedVersion(recipe.id) ?: 0) + 1)
    }

    override suspend fun update(recipe: Recipe): UpdateResult = query {
        // The row lock makes two edits of the same version wait in turn: the second then sees the first's version.
        when (lockedVersion(recipe.id)) {
            null -> UpdateResult.Missing
            recipe.version -> UpdateResult.Saved.also { write(recipe, ownerId = null, version = recipe.version + 1) }
            else -> UpdateResult.Stale
        }
    }

    /** Recipe [id]'s stored version, locking its row until the transaction ends; null if there's none. */
    private fun lockedVersion(id: String): Int? =
        RecipesTable.select(RecipesTable.version)
            .where { RecipesTable.id eq id }
            .forUpdate()
            .singleOrNull()
            ?.get(RecipesTable.version)

    /** Adds or replaces [recipe] as [version]. Call it inside a transaction. */
    private fun write(recipe: Recipe, ownerId: String?, version: Int) {
        val normalized = recipe.normalized()
        // The owner is set when the row is added and kept when it's replaced.
        RecipesTable.upsert(onUpdateExclude = listOf(RecipesTable.ownerId)) {
            it[id] = recipe.id
            it[title] = recipe.title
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
            it[RecipesTable.ownerId] = ownerId
            it[RecipesTable.version] = version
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
            this[IngredientsTable.linkedRecipeId] = ingredient.recipeId
        }
        StepsTable.deleteWhere { recipeId eq recipe.id }
        StepsTable.batchInsert(recipe.steps.withIndex()) { (index, step) ->
            this[StepsTable.recipeId] = recipe.id
            this[StepsTable.position] = index
            this[StepsTable.text] = step
        }
        EquipmentTable.deleteWhere { recipeId eq recipe.id }
        EquipmentTable.batchInsert(normalized.equipment.withIndex()) { (index, item) ->
            this[EquipmentTable.recipeId] = recipe.id
            this[EquipmentTable.position] = index
            this[EquipmentTable.name] = item
        }
        TagsTable.deleteWhere { recipeId eq recipe.id }
        TagsTable.batchInsert(normalized.tags) { tag ->
            this[TagsTable.recipeId] = recipe.id
            this[TagsTable.tag] = tag
        }
    }

    override suspend fun ownership(id: String): RecipeOwnership? = query {
        RecipesTable.select(RecipesTable.ownerId)
            .where { RecipesTable.id eq id }
            .singleOrNull()
            ?.let { RecipeOwnership(it[RecipesTable.ownerId]) }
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

    /** Tags in alphabetical order, grouped by recipe id: for one recipe, or all if [onlyRecipeId] is null. */
    private fun tagsByRecipe(onlyRecipeId: String? = null): Map<String, List<String>> {
        val rows = if (onlyRecipeId == null) {
            TagsTable.selectAll()
        } else {
            TagsTable.selectAll().where { TagsTable.recipeId eq onlyRecipeId }
        }
        return rows
            .orderBy(TagsTable.recipeId to SortOrder.ASC, TagsTable.tag to SortOrder.ASC)
            .groupBy({ it[TagsTable.recipeId] }, { it[TagsTable.tag] })
    }

    /**
     * For each recipe that other recipes link to (for one, or all if
     * [onlyLinkedId] is null), the recipes that link to it: each once, in the
     * order they were added.
     */
    private fun usedInByRecipe(onlyLinkedId: String? = null): Map<String, List<RecipeReference>> {
        val linkedId = IngredientsTable.linkedRecipeId
        val query = IngredientsTable.join(RecipesTable, JoinType.INNER, IngredientsTable.recipeId, RecipesTable.id)
            .select(linkedId, RecipesTable.id, RecipesTable.title, RecipesTable.addedOrder)
            .withDistinct()
        val rows = if (onlyLinkedId == null) query.where { linkedId.isNotNull() } else query.where { linkedId eq onlyLinkedId }
        return rows
            .orderBy(linkedId to SortOrder.ASC, RecipesTable.addedOrder to SortOrder.ASC)
            .groupBy({ it[linkedId]!! }, { RecipeReference(it[RecipesTable.id], it[RecipesTable.title]) })
    }

    private fun ResultRow.toRecipe(
        ingredients: List<Ingredient>,
        steps: List<String>,
        equipment: List<String>,
        tags: List<String>,
        usedIn: List<RecipeReference>,
    ) = Recipe(
        id = this[RecipesTable.id],
        title = this[RecipesTable.title],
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
        tags = tags,
        usedIn = usedIn,
        version = this[RecipesTable.version],
    )

    /** The three source columns as one value; null when they're all empty. */
    private fun recipeSource(name: String?, author: String?, url: String?): RecipeSource? =
        if (name == null && author == null && url == null) null else RecipeSource(name, author, url)

    private fun ResultRow.toIngredient() = Ingredient(
        name = this[IngredientsTable.name],
        quantity = this[IngredientsTable.quantity],
        unit = this[IngredientsTable.unit],
        note = this[IngredientsTable.note],
        recipeId = this[IngredientsTable.linkedRecipeId],
    )

    // JDBC blocks, so keep it off the server's request threads.
    private suspend fun <T> query(block: () -> T): T =
        withContext(Dispatchers.IO) { transaction(database) { block() } }
}
