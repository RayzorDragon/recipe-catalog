package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.DietaryLabel
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.MAX_RECIPE_IMAGES
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.inAllergenOrder
import io.github.rayzordragon.recipecatalog.normalizeTag
import io.github.rayzordragon.recipecatalog.normalized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.TextColumnType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.anyFrom
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.statements.StatementType
import org.jetbrains.exposed.v1.core.stringParam
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.andWhere
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.upsert
import javax.sql.DataSource

/** Where the server keeps its recipes. */
interface RecipeRepository {
    /**
     * All recipes, in the order they were added. With a [tag], only the
     * recipes that have it; pass it normalized ([normalizeTag]). With a
     * [dietaryLabel], a [DietaryLabel.code], only those labeled with it.
     */
    suspend fun all(tag: String? = null, dietaryLabel: String? = null): List<Recipe>

    /** The recipe with [id], with its owner's display name ([Recipe.ownerName]), or null. */
    suspend fun byId(id: String): Recipe?

    /**
     * Adds [recipe], or replaces the one with the same id, ingredients, steps,
     * equipment and tags included. It's stored [normalized]: duplicate
     * equipment once, tags trimmed, lower-case and once each.
     * [Recipe.usedIn] and [Ingredient.linkedAllergens] are ignored: they're
     * read from the other recipes. So is [Recipe.translationLanguages]:
     * translations are kept as they are ([saveTranslation]). And so is
     * [Recipe.images]: photos are changed with [addImage] and [arrangeImages].
     *
     * An ingredient's [Ingredient.recipeId] must name a recipe that exists, or
     * the save fails and nothing is written. Self-links and loops aren't
     * checked yet (RC-45). The same goes for [Recipe.relatedRecipes], which
     * also can't have the recipe itself or a recipe twice (RC-117); only their
     * ids are stored.
     *
     * [ownerId] is the Firebase uid of the user adding it, stored only when
     * the recipe is new: replacing a recipe never changes its owner. Null
     * leaves a new recipe with no owner, which nobody can change.
     *
     * A new recipe is version 1; replacing one adds 1 to its stored version,
     * whatever [Recipe.version] says. [Recipe.canEdit] and [Recipe.ownerName] are ignored.
     */
    suspend fun save(recipe: Recipe, ownerId: String? = null)

    /**
     * Adds [recipe] as [ownerId]'s, like [save], unless the form [key] has
     * already added one for them (RC-126). Then this is a retry: it goes over
     * that recipe, unless something else has saved it since, and
     * [Recipe.id] is ignored. Two calls with the same key wait in turn.
     */
    suspend fun create(recipe: Recipe, ownerId: String, key: SaveKey?): CreateResult

    /** The id of the recipe that the form [key] added for [ownerId], or null if it hasn't added one. */
    suspend fun createdId(ownerId: String, key: SaveKey): String?

    /**
     * Saves [recipe] over the stored one, like [save], but only if the stored
     * one is still [Recipe.version], the version the edit started from (RC-46),
     * or was last saved by the same form, [key] (RC-126).
     * Returns [UpdateResult.Saved], [UpdateResult.Stale] if it has been saved
     * since (nothing is written), or [UpdateResult.Missing] if there's no such
     * recipe.
     */
    suspend fun update(recipe: Recipe, key: SaveKey? = null): UpdateResult

    /** Who owns recipe [id], or null if there's no such recipe. */
    suspend fun ownership(id: String): RecipeOwnership?

    /**
     * Recipe [id]'s translations (RC-74) by language, a BCP 47 tag. Its
     * original text isn't one of them. Empty if there are none, or no such
     * recipe.
     */
    suspend fun translations(id: String): Map<String, RecipeTranslation>

    /**
     * Adds [translation] as recipe [id]'s text in [language], or replaces the
     * one it has. The recipe must exist, or this fails. It isn't a save of the
     * recipe: its version stays the same.
     */
    suspend fun saveTranslation(id: String, language: String, translation: RecipeTranslation)

    /**
     * Adds [image] as recipe [id]'s last photo (RC-29); its first one is the
     * cover. The photo itself is in the [ImageStore]. Like a translation, it
     * isn't a save of the recipe: its version stays the same.
     *
     * [uploadKey] is the app's own key for this upload (RC-50). When the recipe
     * already has a photo sent with it, this is a retry and adds nothing.
     */
    suspend fun addImage(id: String, image: RecipeImage, uploadKey: String? = null): AddImageResult

    /** The photo that an upload with [uploadKey] added to recipe [id], or null if none has. */
    suspend fun uploadedImage(id: String, uploadKey: String): RecipeImage?

    /**
     * Reorders recipe [id]'s photos, changes their descriptions and removes
     * some, as [arrangement] says (RC-50). Like [addImage] it leaves the
     * version alone. Deleting the removed photos' files is up to the caller.
     * Null if there's no such recipe.
     */
    suspend fun arrangeImages(id: String, arrangement: RecipeImageArrangement): ArrangedImages?
}

/** What [RecipeRepository.addImage] did. */
sealed interface AddImageResult {
    data object Added : AddImageResult

    /** An earlier upload with the same key had added [image]. */
    data class AlreadyAdded(val image: RecipeImage) : AddImageResult

    /** The recipe has [MAX_RECIPE_IMAGES]. */
    data object Full : AddImageResult

    /** There's no such recipe. */
    data object Missing : AddImageResult
}

/** A recipe's photos after [RecipeRepository.arrangeImages], and the ids of those it [removed]. */
data class ArrangedImages(val images: List<RecipeImage>, val removed: List<String>)

/** What [RecipeRepository.update] did. */
enum class UpdateResult { Saved, Stale, Missing }

/** What [RecipeRepository.create] did: [stale] when recipe [id] is the form's, but something else saved it since. */
data class CreateResult(val id: String, val stale: Boolean)

/** The `recipes` table, created by V1; V5 added notes, language and source, V6 servings and yield, V8 times, V10 the owner, V14 the version, V15 the save keys, V16 the dietary labels. */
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
    val dietaryLabels = array<String>("dietary_labels", TextColumnType())
    val version = integer("version")
    val createdKey = text("created_key").nullable()
    val saveKey = text("save_key").nullable()
    val saveAttempt = integer("save_attempt").nullable()
    val addedOrder = long("added_order").databaseGenerated()
    override val primaryKey = PrimaryKey(id)
}

/** The `recipe_ingredients` table, created by the V3 migration; V11 added the link to a component recipe, V16 the allergens. */
private object IngredientsTable : Table("recipe_ingredients") {
    val recipeId = text("recipe_id")
    val position = integer("position")
    val name = text("name")
    val quantity = double("quantity").nullable()
    val unit = text("unit").nullable()
    val note = text("note").nullable()
    val linkedRecipeId = text("linked_recipe_id").nullable()
    val allergens = array<String>("allergens", TextColumnType())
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

/** The `related_recipes` table, created by the V20 migration. */
private object RelatedRecipesTable : Table("related_recipes") {
    val recipeId = text("recipe_id")
    val position = integer("position")
    val relatedRecipeId = text("related_recipe_id")
    override val primaryKey = PrimaryKey(recipeId, position)
}

/** The `recipe_translations` table, created by the V18 migration. */
private object TranslationsTable : Table("recipe_translations") {
    val recipeId = text("recipe_id")
    val language = text("language")
    val title = text("title")
    val ingredientNames = array<String>("ingredient_names", TextColumnType())
    val ingredientNotes = array<String?>("ingredient_notes", TextColumnType())
    val steps = array<String>("steps", TextColumnType())
    val equipment = array<String>("equipment", TextColumnType())
    val notes = text("notes").nullable()
    val machineTranslated = bool("machine_translated")
    val reviewed = bool("reviewed")
    val recipeVersion = integer("recipe_version")
    override val primaryKey = PrimaryKey(recipeId, language)
}

/** The `recipe_images` table, created by the V19 migration; V21 added the upload key. */
private object ImagesTable : Table("recipe_images") {
    val id = text("id")
    val recipeId = text("recipe_id")
    val position = integer("position")
    val altText = text("alt_text").nullable()
    val uploadKey = text("upload_key").nullable()
    override val primaryKey = PrimaryKey(id)
}

class PostgresRecipeRepository(dataSource: DataSource) : RecipeRepository {
    private val database = Database.connect(dataSource)

    override suspend fun all(tag: String?, dietaryLabel: String?): List<Recipe> = query {
        val ingredients = ingredientsByRecipe()
        val steps = stepsByRecipe()
        val equipment = equipmentByRecipe()
        val tags = tagsByRecipe()
        val relatedRecipes = relatedRecipesByRecipe()
        val usedIn = usedInByRecipe()
        val translationLanguages = translationLanguagesByRecipe()
        val images = imagesByRecipe()
        val rows = RecipesTable.selectAll()
        if (tag != null) {
            rows.andWhere { RecipesTable.id inSubQuery TagsTable.select(TagsTable.recipeId).where { TagsTable.tag eq tag } }
        }
        if (dietaryLabel != null) {
            rows.andWhere { stringParam(dietaryLabel) eq anyFrom(RecipesTable.dietaryLabels) }
        }
        rows.orderBy(RecipesTable.addedOrder)
            .map {
                val id = it[RecipesTable.id]
                it.toRecipe(
                    ingredients[id].orEmpty(),
                    steps[id].orEmpty(),
                    equipment[id].orEmpty(),
                    tags[id].orEmpty(),
                    relatedRecipes[id].orEmpty(),
                    usedIn[id].orEmpty(),
                    translationLanguages[id].orEmpty(),
                    images[id].orEmpty(),
                )
            }
    }

    override suspend fun byId(id: String): Recipe? = query {
        RecipesTable.selectAll()
            .where { RecipesTable.id eq id }
            .singleOrNull()
            ?.let { row ->
                row.toRecipe(
                    ingredientsByRecipe(id)[id].orEmpty(),
                    stepsByRecipe(id)[id].orEmpty(),
                    equipmentByRecipe(id)[id].orEmpty(),
                    tagsByRecipe(id)[id].orEmpty(),
                    relatedRecipesByRecipe(id)[id].orEmpty(),
                    usedInByRecipe(id)[id].orEmpty(),
                    translationLanguagesByRecipe(id)[id].orEmpty(),
                    imagesByRecipe(id)[id].orEmpty(),
                ).copy(ownerName = row[RecipesTable.ownerId]?.let(::displayNameOf))
            }
    }

    override suspend fun save(recipe: Recipe, ownerId: String?) = query {
        write(recipe, ownerId, version = (lockedSave(recipe.id)?.version ?: 0) + 1, key = null)
    }

    override suspend fun create(recipe: Recipe, ownerId: String, key: SaveKey?): CreateResult = query {
        val existing = key?.let {
            lockKey(ownerId, it)
            createdBy(ownerId, it)
        }
        if (existing == null) {
            write(recipe, ownerId, version = 1, key)
            CreateResult(recipe.id, stale = false)
        } else {
            val result = replace(recipe.copy(id = existing), from = null, key)
            CreateResult(existing, stale = result == UpdateResult.Stale)
        }
    }

    override suspend fun createdId(ownerId: String, key: SaveKey): String? = query { createdBy(ownerId, key) }

    override suspend fun update(recipe: Recipe, key: SaveKey?): UpdateResult = query {
        replace(recipe, from = recipe.version, key)
    }

    /** Saves [recipe] over the stored one if [decide] allows it. Call it inside a transaction. */
    private fun replace(recipe: Recipe, from: Int?, key: SaveKey?): UpdateResult {
        // The row lock makes two edits of the same version wait in turn: the second then sees the first's version.
        val last = lockedSave(recipe.id) ?: return UpdateResult.Missing
        return when (last.decide(from, key)) {
            SaveDecision.Write -> UpdateResult.Saved.also { write(recipe, ownerId = null, version = last.version + 1, key) }
            SaveDecision.Superseded -> UpdateResult.Saved
            SaveDecision.Stale -> UpdateResult.Stale
        }
    }

    /**
     * Makes other calls with this [key] wait until the transaction ends. A
     * retry can arrive while the first attempt is still being saved, when
     * there's no row to lock yet.
     */
    private fun lockKey(ownerId: String, key: SaveKey) {
        TransactionManager.current().exec(
            "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))",
            listOf(TextColumnType() to "${key.id} $ownerId"),
        )
    }

    private fun createdBy(ownerId: String, key: SaveKey): String? =
        RecipesTable.select(RecipesTable.id)
            .where { (RecipesTable.ownerId eq ownerId) and (RecipesTable.createdKey eq key.id) }
            .singleOrNull()
            ?.get(RecipesTable.id)

    /** Recipe [id]'s last save, locking its row until the transaction ends; null if there's no such recipe. */
    private fun lockedSave(id: String): LastSave? =
        RecipesTable.select(RecipesTable.version, RecipesTable.saveKey, RecipesTable.saveAttempt)
            .where { RecipesTable.id eq id }
            .forUpdate()
            .singleOrNull()
            ?.let { row ->
                val attempt = row[RecipesTable.saveAttempt]
                LastSave(row[RecipesTable.version], row[RecipesTable.saveKey]?.let { SaveKey(it, checkNotNull(attempt)) })
            }

    /** Adds or replaces [recipe] as [version], saved by the form [key]. Call it inside a transaction. */
    private fun write(recipe: Recipe, ownerId: String?, version: Int, key: SaveKey?) {
        val normalized = recipe.normalized()
        // The owner and the form that added it are set when the row is added and kept when it's replaced.
        RecipesTable.upsert(onUpdateExclude = listOf(RecipesTable.ownerId, RecipesTable.createdKey)) {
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
            it[dietaryLabels] = normalized.dietaryLabels
            it[RecipesTable.ownerId] = ownerId
            it[RecipesTable.version] = version
            it[createdKey] = key?.id
            it[saveKey] = key?.id
            it[saveAttempt] = key?.attempt
        }
        // Replace the whole lists: simpler than diffing, and keeps positions 0..n-1.
        IngredientsTable.deleteWhere { recipeId eq recipe.id }
        IngredientsTable.batchInsert(normalized.ingredients.withIndex()) { (index, ingredient) ->
            this[IngredientsTable.recipeId] = recipe.id
            this[IngredientsTable.position] = index
            this[IngredientsTable.name] = ingredient.name
            this[IngredientsTable.quantity] = ingredient.quantity
            this[IngredientsTable.unit] = ingredient.unit
            this[IngredientsTable.note] = ingredient.note
            this[IngredientsTable.linkedRecipeId] = ingredient.recipeId
            this[IngredientsTable.allergens] = ingredient.allergens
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
        RelatedRecipesTable.deleteWhere { recipeId eq recipe.id }
        RelatedRecipesTable.batchInsert(recipe.relatedRecipes.withIndex()) { (index, related) ->
            this[RelatedRecipesTable.recipeId] = recipe.id
            this[RelatedRecipesTable.position] = index
            this[RelatedRecipesTable.relatedRecipeId] = related.id
        }
    }

    override suspend fun ownership(id: String): RecipeOwnership? = query {
        RecipesTable.select(RecipesTable.ownerId)
            .where { RecipesTable.id eq id }
            .singleOrNull()
            ?.let { RecipeOwnership(it[RecipesTable.ownerId]) }
    }

    override suspend fun translations(id: String): Map<String, RecipeTranslation> = query {
        TranslationsTable.selectAll()
            .where { TranslationsTable.recipeId eq id }
            .orderBy(TranslationsTable.language)
            .associate { it[TranslationsTable.language] to it.toTranslation() }
    }

    override suspend fun saveTranslation(id: String, language: String, translation: RecipeTranslation) {
        val text = translation.text
        query {
            TranslationsTable.upsert {
                it[recipeId] = id
                it[TranslationsTable.language] = language
                it[title] = text.title
                it[ingredientNames] = text.ingredients.map(IngredientText::name)
                it[ingredientNotes] = text.ingredients.map(IngredientText::note)
                it[steps] = text.steps
                it[equipment] = text.equipment
                it[notes] = text.notes
                it[machineTranslated] = translation.machineTranslated
                it[reviewed] = translation.reviewed
                it[recipeVersion] = translation.recipeVersion
            }
        }
    }

    override suspend fun addImage(id: String, image: RecipeImage, uploadKey: String?): AddImageResult = query {
        // The row lock makes two uploads for one recipe wait in turn, so each gets its own position.
        if (lockedSave(id) == null) return@query AddImageResult.Missing
        uploadKey?.let { imageUploadedWith(id, it) }?.let { return@query AddImageResult.AlreadyAdded(it) }
        val count = ImagesTable.selectAll().where { ImagesTable.recipeId eq id }.count()
        if (count >= MAX_RECIPE_IMAGES) return@query AddImageResult.Full
        ImagesTable.insert {
            it[ImagesTable.id] = image.id
            it[recipeId] = id
            it[position] = count.toInt()
            it[altText] = image.altText
            it[ImagesTable.uploadKey] = uploadKey
        }
        AddImageResult.Added
    }

    override suspend fun uploadedImage(id: String, uploadKey: String): RecipeImage? = query { imageUploadedWith(id, uploadKey) }

    private fun imageUploadedWith(recipeId: String, uploadKey: String): RecipeImage? =
        ImagesTable.selectAll()
            .where { (ImagesTable.recipeId eq recipeId) and (ImagesTable.uploadKey eq uploadKey) }
            .singleOrNull()
            ?.let { RecipeImage(it[ImagesTable.id], it[ImagesTable.altText]) }

    override suspend fun arrangeImages(id: String, arrangement: RecipeImageArrangement): ArrangedImages? = query {
        // The row lock keeps an upload from adding a photo between the read and the write.
        if (lockedSave(id) == null) return@query null
        val stored = imagesByRecipe(id)[id].orEmpty()
        val arranged = stored.arranged(arrangement)
        val uploadKeys = ImagesTable.select(ImagesTable.id, ImagesTable.uploadKey)
            .where { ImagesTable.recipeId eq id }
            .associate { it[ImagesTable.id] to it[ImagesTable.uploadKey] }
        // Written anew: moving rows one by one would put two photos in the same position for a moment.
        ImagesTable.deleteWhere { recipeId eq id }
        ImagesTable.batchInsert(arranged.images.withIndex()) { (position, image) ->
            this[ImagesTable.id] = image.id
            this[ImagesTable.recipeId] = id
            this[ImagesTable.position] = position
            this[ImagesTable.altText] = image.altText
            this[ImagesTable.uploadKey] = uploadKeys[image.id]
        }
        arranged
    }

    /** Photos in order, grouped by recipe id: for one recipe, or all if [onlyRecipeId] is null. */
    private fun imagesByRecipe(onlyRecipeId: String? = null): Map<String, List<RecipeImage>> {
        val rows = if (onlyRecipeId == null) {
            ImagesTable.selectAll()
        } else {
            ImagesTable.selectAll().where { ImagesTable.recipeId eq onlyRecipeId }
        }
        return rows
            .orderBy(ImagesTable.recipeId to SortOrder.ASC, ImagesTable.position to SortOrder.ASC)
            .groupBy({ it[ImagesTable.recipeId] }, { RecipeImage(it[ImagesTable.id], it[ImagesTable.altText]) })
    }

    /** Ingredients in list order, grouped by recipe id: for one recipe, or all if [onlyRecipeId] is null. */
    private fun ingredientsByRecipe(onlyRecipeId: String? = null): Map<String, List<Ingredient>> {
        val rows = if (onlyRecipeId == null) {
            IngredientsTable.selectAll()
        } else {
            IngredientsTable.selectAll().where { IngredientsTable.recipeId eq onlyRecipeId }
        }
        val linkedAllergens = allergensByLinkedRecipe(onlyRecipeId)
        return rows
            .orderBy(IngredientsTable.recipeId to SortOrder.ASC, IngredientsTable.position to SortOrder.ASC)
            .groupBy(
                { it[IngredientsTable.recipeId] },
                { it.toIngredient(linkedAllergens[it[IngredientsTable.linkedRecipeId]].orEmpty()) },
            )
    }

    /**
     * For each recipe that ingredients link to (those of one recipe, or all if
     * [onlyRecipeId] is null), the allergens in it and in every recipe it's
     * made from in turn (RC-31). UNION drops recipes already reached, so it
     * ends even if stored links ever form a loop.
     */
    private fun allergensByLinkedRecipe(onlyRecipeId: String?): Map<String, List<String>> {
        val found = mutableMapOf<String, MutableSet<String>>()
        TransactionManager.current().exec(
            """
            WITH RECURSIVE reached (linked_id, recipe_id) AS (
                SELECT linked_recipe_id, linked_recipe_id
                FROM recipe_ingredients
                WHERE linked_recipe_id IS NOT NULL ${if (onlyRecipeId == null) "" else "AND recipe_id = ?"}
                UNION
                SELECT reached.linked_id, i.linked_recipe_id
                FROM reached JOIN recipe_ingredients i ON i.recipe_id = reached.recipe_id
                WHERE i.linked_recipe_id IS NOT NULL
            )
            SELECT DISTINCT reached.linked_id, allergen
            FROM reached
            JOIN recipe_ingredients i ON i.recipe_id = reached.recipe_id
            CROSS JOIN LATERAL unnest(i.allergens) AS allergen
            """.trimIndent(),
            listOfNotNull(onlyRecipeId).map { TextColumnType() to it },
            // Named, because Exposed guesses the kind from the first word and doesn't know WITH.
            StatementType.SELECT,
        ) { rows ->
            while (rows.next()) found.getOrPut(rows.getString(1)) { mutableSetOf() } += rows.getString(2)
        }
        return found.mapValues { (_, allergens) -> allergens.inAllergenOrder() }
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

    /** The languages of each recipe's translations, in alphabetical order: for one recipe, or all if [onlyRecipeId] is null. */
    private fun translationLanguagesByRecipe(onlyRecipeId: String? = null): Map<String, List<String>> {
        val languages = TranslationsTable.select(TranslationsTable.recipeId, TranslationsTable.language)
        val rows = if (onlyRecipeId == null) languages else languages.where { TranslationsTable.recipeId eq onlyRecipeId }
        return rows
            .orderBy(TranslationsTable.recipeId to SortOrder.ASC, TranslationsTable.language to SortOrder.ASC)
            .groupBy({ it[TranslationsTable.recipeId] }, { it[TranslationsTable.language] })
    }

    /** Related recipes in the author's order, grouped by recipe id: for one recipe, or all if [onlyRecipeId] is null. */
    private fun relatedRecipesByRecipe(onlyRecipeId: String? = null): Map<String, List<RecipeReference>> {
        val related = RelatedRecipesTable
            .join(RecipesTable, JoinType.INNER, RelatedRecipesTable.relatedRecipeId, RecipesTable.id)
            .select(RelatedRecipesTable.recipeId, RecipesTable.id, RecipesTable.title)
        val rows = if (onlyRecipeId == null) related else related.where { RelatedRecipesTable.recipeId eq onlyRecipeId }
        return rows
            .orderBy(RelatedRecipesTable.recipeId to SortOrder.ASC, RelatedRecipesTable.position to SortOrder.ASC)
            .groupBy({ it[RelatedRecipesTable.recipeId] }, { RecipeReference(it[RecipesTable.id], it[RecipesTable.title]) })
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
        relatedRecipes: List<RecipeReference>,
        usedIn: List<RecipeReference>,
        translationLanguages: List<String>,
        images: List<RecipeImage>,
    ) = Recipe(
        id = this[RecipesTable.id],
        title = this[RecipesTable.title],
        ingredients = ingredients,
        steps = steps,
        notes = this[RecipesTable.notes],
        language = this[RecipesTable.language],
        translationLanguages = translationLanguages,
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
        dietaryLabels = this[RecipesTable.dietaryLabels],
        images = images,
        relatedRecipes = relatedRecipes,
        usedIn = usedIn,
        version = this[RecipesTable.version],
    )

    /** The three source columns as one value; null when they're all empty. */
    private fun recipeSource(name: String?, author: String?, url: String?): RecipeSource? =
        if (name == null && author == null && url == null) null else RecipeSource(name, author, url)

    private fun ResultRow.toTranslation() = RecipeTranslation(
        text = RecipeText(
            title = this[TranslationsTable.title],
            ingredients = this[TranslationsTable.ingredientNames].zip(this[TranslationsTable.ingredientNotes], ::IngredientText),
            steps = this[TranslationsTable.steps],
            equipment = this[TranslationsTable.equipment],
            notes = this[TranslationsTable.notes],
        ),
        machineTranslated = this[TranslationsTable.machineTranslated],
        reviewed = this[TranslationsTable.reviewed],
        recipeVersion = this[TranslationsTable.recipeVersion],
    )

    private fun ResultRow.toIngredient(linkedAllergens: List<String>) = Ingredient(
        name = this[IngredientsTable.name],
        quantity = this[IngredientsTable.quantity],
        unit = this[IngredientsTable.unit],
        note = this[IngredientsTable.note],
        recipeId = this[IngredientsTable.linkedRecipeId],
        allergens = this[IngredientsTable.allergens],
        linkedAllergens = linkedAllergens,
    )

    // JDBC blocks, so keep it off the server's request threads.
    private suspend fun <T> query(block: () -> T): T =
        withContext(Dispatchers.IO) { transaction(database) { block() } }
}

/** These photos as [arrangement] wants them: see [RecipeImageArrangement] for the ones only one of the two knows. */
internal fun List<RecipeImage>.arranged(arrangement: RecipeImageArrangement): ArrangedImages {
    val (removed, kept) = partition { it.id in arrangement.removed }
    val keptIds = kept.map { it.id }
    val wanted = arrangement.images.distinctBy { it.id }.filter { it.id in keptIds }
    val unmentioned = kept.filter { image -> wanted.none { it.id == image.id } }
    return ArrangedImages(wanted + unmentioned, removed.map { it.id })
}
