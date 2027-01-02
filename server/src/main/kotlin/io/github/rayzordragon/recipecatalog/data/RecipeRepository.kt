package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.AdaptedFrom
import io.github.rayzordragon.recipecatalog.DietaryLabel
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.MAX_RECIPE_IMAGES
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.YieldParts
import io.github.rayzordragon.recipecatalog.inAllergenOrder
import io.github.rayzordragon.recipecatalog.normalizeTag
import io.github.rayzordragon.recipecatalog.normalized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.IntegerColumnType
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.TextColumnType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.anyFrom
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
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
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.jdbc.upsert
import org.jetbrains.exposed.v1.json.jsonb
import java.util.UUID
import javax.sql.DataSource

/** Where the server keeps its recipes. */
interface RecipeRepository {
    /**
     * All recipes, in the order they were added. With a [tag], only the
     * recipes that have it; pass it normalized ([normalizeTag]). With a
     * [dietaryLabel], a [DietaryLabel.code], only those labeled with it.
     *
     * Recipes that are going away ([Recipe.removalDate]) are only listed for
     * their owner, when that's [viewerId], the user who asks (RC-54).
     */
    suspend fun all(tag: String? = null, dietaryLabel: String? = null, viewerId: String? = null): List<Recipe>

    /**
     * The recipe with [id], with its owner's display name ([Recipe.ownerName]), or null.
     *
     * With a [version], the recipe as that save left it (RC-120), or null if
     * it has no such version. An older one has [Recipe.newerVersion] set and
     * no translations, which are only made of the latest. Its photos, titles
     * of related recipes and "used in" aren't part of a version, so they're
     * today's.
     */
    suspend fun byId(id: String, version: Int? = null): Recipe?

    /** The versions of recipe [id] before its latest that [byId] can read, the newest first (RC-120). */
    suspend fun olderVersions(id: String): List<Int>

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
     * checked here, nor whether the recipe has its [Ingredient.recipeVersion]:
     * the routes do that ([linkErrors]). The same goes for [Recipe.relatedRecipes], which
     * also can't have the recipe itself or a recipe twice (RC-117); only their
     * ids are stored.
     *
     * [ownerId] is the Firebase uid of the user adding it, stored only when
     * the recipe is new: replacing a recipe never changes its owner. Null
     * leaves a new recipe with no owner, which nobody can change.
     *
     * A new recipe is version 1; replacing one adds 1 to its stored version,
     * whatever [Recipe.version] says, and keeps the version it replaces for
     * [byId] (RC-120). [Recipe.canEdit], [Recipe.ownerName] and
     * [Recipe.adaptedFrom] are ignored: only [copy] sets what a recipe is
     * adapted from.
     */
    suspend fun save(recipe: Recipe, ownerId: String? = null)

    /**
     * Adds [recipe] as [ownerId]'s, like [save], unless the form [key] has
     * already added one for them (RC-126). Then this is a retry: it goes over
     * that recipe, unless something else has saved it since, and
     * [Recipe.id] is ignored. Two calls with the same key wait in turn.
     */
    suspend fun create(recipe: Recipe, ownerId: String, key: SaveKey?): CreateResult

    /**
     * Adds a copy of recipe [id], as it is now, as [ownerId]'s own (RC-43),
     * with [Recipe.adaptedFrom] crediting the original. Everything the cook
     * wrote is copied, links to other recipes included, but not the photos,
     * which show the other cook's own dish, nor the translations.
     *
     * Returns the copy's id, or null if there's no recipe [id]. When [key] has
     * already added a recipe for [ownerId], this is a retry and returns that one.
     *
     * With a [version], the copy is of that version (RC-120), or null if there's none.
     */
    suspend fun copy(id: String, ownerId: String, key: SaveKey?, version: Int? = null): String?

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

    /**
     * Removes recipe [id] for its owner (RC-40). When only their own recipes
     * link to it, or none, it's deleted at once. When someone else's does, it
     * stays for [REMOVAL_NOTICE_DAYS] days, with [Recipe.removalDate] set;
     * removing it again doesn't move that date.
     *
     * Deleting turns every ingredient linked to it into a plain one, in kept
     * versions of recipes too: its name, amount and note stay, and the linked
     * recipe's allergens become its own, so none goes unmentioned.
     *
     * With [alwaysNotice] it's never deleted at once, also when nobody else's
     * recipe links to it any more: its owner was told there would be time to
     * change their mind (RC-54).
     */
    suspend fun remove(id: String, alwaysNotice: Boolean = false): RemovalResult

    /**
     * Keeps recipe [id] after all: takes its [Recipe.removalDate] away, if it
     * has one (RC-54). False if there's no such recipe, such as when it was
     * deleted just before.
     */
    suspend fun keep(id: String): Boolean

    /** Whether recipes of other people than its owner link to recipe [id], so that [remove] gives notice. */
    suspend fun usedByOthers(id: String): Boolean

    /** The recipes whose [Recipe.removalDate] has passed everywhere on earth. */
    suspend fun dueRemovals(): List<String>

    /**
     * Deletes recipe [id] like [remove], if it's one of [dueRemovals]. Returns
     * the ids of its photos, whose files are up to the caller, or null when it
     * isn't due or is already gone: of two calls at once, one deletes it.
     */
    suspend fun deleteDue(id: String): List<String>?

    /** The other people's recipes that are going away and that [userId]'s recipes link to now, the first to go first. */
    suspend fun removalNotices(userId: String): List<RemovalNotice>
}

/** How long a recipe stays after its owner removed it, when other people's recipes link to it. */
const val REMOVAL_NOTICE_DAYS = 30

/** What [RecipeRepository.remove] did. */
sealed interface RemovalResult {
    /** It's gone. Deleting the files of its photos, [imageIds], is up to the caller. */
    data class Deleted(val imageIds: List<String>) : RemovalResult

    /** Other people's recipes link to it, so it stays until the end of [removalDate], such as `2027-01-31`. */
    data class Pending(val removalDate: String) : RemovalResult

    /** There's no such recipe. */
    data object Missing : RemovalResult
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

/** The `recipes` table, created by V1; V5 added notes, language and source, V6 servings and yield, V8 times, V10 the owner, V14 the version, V15 the save keys, V16 the dietary labels, V27 the yield's amount and item, V28 what it was copied from. */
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
    val yieldAmount = double("yield_amount").nullable()
    val yieldSingular = text("yield_singular").nullable()
    val yieldPlural = text("yield_plural").nullable()
    val prepMinutes = integer("prep_minutes").nullable()
    val cookMinutes = integer("cook_minutes").nullable()
    val totalMinutes = integer("total_minutes").nullable()
    val ownerId = text("owner_id").nullable()
    val dietaryLabels = array<String>("dietary_labels", TextColumnType())
    val version = integer("version")
    val createdKey = text("created_key").nullable()
    val saveKey = text("save_key").nullable()
    val saveAttempt = integer("save_attempt").nullable()
    val adaptedFromId = text("adapted_from_id").nullable()
    val adaptedFromTitle = text("adapted_from_title").nullable()
    val adaptedFromOwnerId = text("adapted_from_owner_id").nullable()
    val adaptedFromFormerMember = bool("adapted_from_former_member")
    val addedOrder = long("added_order").databaseGenerated()
    override val primaryKey = PrimaryKey(id)
}

/** The `recipe_ingredients` table, created by the V3 migration; V11 added the link to a component recipe, V16 the allergens, V26 the version it stays on. */
private object IngredientsTable : Table("recipe_ingredients") {
    val recipeId = text("recipe_id")
    val position = integer("position")
    val name = text("name")
    val quantity = double("quantity").nullable()
    val unit = text("unit").nullable()
    val note = text("note").nullable()
    val linkedRecipeId = text("linked_recipe_id").nullable()
    val linkedVersion = integer("linked_version").nullable()
    val allergens = array<String>("allergens", TextColumnType())
    override val primaryKey = PrimaryKey(recipeId, position)
}

/**
 * The `recipe_versions` table, created by the V26 migration: every version of a
 * recipe but the latest, as [Recipe] JSON. Rows are only ever added, and change
 * only when a recipe they link to is deleted (RC-40).
 */
private object VersionsTable : Table("recipe_versions") {
    val recipeId = text("recipe_id")
    val version = integer("version")
    val content = jsonb<Recipe>("content", versionJson)
    override val primaryKey = PrimaryKey(recipeId, version)
}

/**
 * How a kept version is written. Defaults are written too, so a default that
 * changes later doesn't change old versions. Reading them relies on what apps
 * already do: fields are only ever added to [Recipe], with a default.
 */
private val versionJson = Json {
    encodeDefaults = true
    explicitNulls = false
    ignoreUnknownKeys = true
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

/**
 * The links and allergens of the ingredients of recipe `source.recipe_id`, for a
 * LATERAL join: from its kept version `source.version` if there is one, otherwise
 * as it is now, since the latest version isn't kept apart.
 */
private const val INGREDIENTS_AT = """
    SELECT now.linked_recipe_id, now.linked_version, now.allergens
    FROM recipe_ingredients now
    WHERE now.recipe_id = source.recipe_id
      AND NOT EXISTS (SELECT 1 FROM recipe_versions v WHERE v.recipe_id = source.recipe_id AND v.version = source.version)
    UNION ALL
    SELECT kept.line ->> 'recipeId', (kept.line ->> 'recipeVersion')::integer,
           ARRAY(SELECT jsonb_array_elements_text(kept.line -> 'allergens'))
    FROM recipe_versions v CROSS JOIN LATERAL jsonb_array_elements(v.content -> 'ingredients') AS kept (line)
    WHERE v.recipe_id = source.recipe_id AND v.version = source.version
"""

class PostgresRecipeRepository(dataSource: DataSource) : RecipeRepository {
    private val database = Database.connect(dataSource)

    override suspend fun all(tag: String?, dietaryLabel: String?, viewerId: String?): List<Recipe> = query {
        val ingredients = ingredientsByRecipe()
        val steps = stepsByRecipe()
        val equipment = equipmentByRecipe()
        val tags = tagsByRecipe()
        val relatedRecipes = relatedRecipesByRecipe()
        val usedIn = usedInByRecipe()
        val translationLanguages = translationLanguagesByRecipe()
        val images = imagesByRecipe()
        val removalDates = removalDates()
        val rows = RecipesTable.selectAll()
        if (tag != null) {
            rows.andWhere { RecipesTable.id inSubQuery TagsTable.select(TagsTable.recipeId).where { TagsTable.tag eq tag } }
        }
        if (dietaryLabel != null) {
            rows.andWhere { stringParam(dietaryLabel) eq anyFrom(RecipesTable.dietaryLabels) }
        }
        rows.orderBy(RecipesTable.addedOrder)
            .filter { it[RecipesTable.id] !in removalDates || (viewerId != null && it[RecipesTable.ownerId] == viewerId) }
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
                ).copy(removalDate = removalDates[id])
            }
    }

    override suspend fun byId(id: String, version: Int?): Recipe? = query {
        val latest = latest(id) ?: return@query null
        if (version == null || version == latest.version) latest else olderVersion(latest, version)
    }

    override suspend fun olderVersions(id: String): List<Int> = query {
        VersionsTable.select(VersionsTable.version)
            .where { VersionsTable.recipeId eq id }
            .orderBy(VersionsTable.version, SortOrder.DESC)
            .map { it[VersionsTable.version] }
    }

    /** The kept [version] of the recipe that's now [latest], or null if there's none. Call it inside a transaction. */
    private fun olderVersion(latest: Recipe, version: Int): Recipe? {
        val kept = VersionsTable.select(VersionsTable.content)
            .where { (VersionsTable.recipeId eq latest.id) and (VersionsTable.version eq version) }
            .singleOrNull()
            ?.get(VersionsTable.content)
            ?: return null
        val allergens = allergensByLink(latest.id, version)
        val latestVersions = latestVersions(kept.ingredients)
        val removalDates = removalDates()
        val related = kept.relatedRecipes.map { it.id }
        val titles = RecipesTable.select(RecipesTable.id, RecipesTable.title)
            .where { RecipesTable.id inList related }
            .associate { it[RecipesTable.id] to it[RecipesTable.title] }
        return kept.copy(
            ingredients = kept.ingredients.map { it.withLinkInfo(allergens, latestVersions, removalDates) },
            relatedRecipes = related.mapNotNull { id -> titles[id]?.let { RecipeReference(id, it) } },
            usedIn = latest.usedIn,
            images = latest.images,
            ownerName = latest.ownerName,
            adaptedFrom = latest.adaptedFrom,
            newerVersion = latest.version,
            removalDate = latest.removalDate,
        )
    }

    /** Keeps the stored recipe [id] as it is now, before a save replaces it. Call it inside a transaction, with its row locked. */
    private fun keepVersion(id: String) {
        val stored = checkNotNull(latest(id))
        VersionsTable.insert {
            it[recipeId] = id
            it[version] = stored.version
            // Only what was saved: the rest is worked out, or stored apart, when it's read.
            it[content] = stored.copy(
                ingredients = stored.ingredients.map { line -> line.copy(linkedAllergens = emptyList(), newerRecipeVersion = null, linkedRemovalDate = null) },
                usedIn = emptyList(),
                images = emptyList(),
                translationLanguages = emptyList(),
                ownerName = null,
                adaptedFrom = null,
                removalDate = null,
            )
        }
    }

    /** The recipe [id] as it is now, or null if there's no such recipe. Call it inside a transaction. */
    private fun latest(id: String): Recipe? =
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
                ).copy(ownerName = row[RecipesTable.ownerId]?.let(::displayNameOf), adaptedFrom = row.adaptedFrom(), removalDate = removalDates()[id])
            }

    /** What this row's recipe was copied from, with the name its owner shows now. Call it inside a transaction. */
    private fun ResultRow.adaptedFrom(): AdaptedFrom? = this[RecipesTable.adaptedFromTitle]?.let { title ->
        AdaptedFrom(
            title = title,
            recipeId = this[RecipesTable.adaptedFromId],
            author = this[RecipesTable.adaptedFromOwnerId]?.let(::displayNameOf),
            formerMember = this[RecipesTable.adaptedFromFormerMember],
        )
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

    override suspend fun copy(id: String, ownerId: String, key: SaveKey?, version: Int?): String? = query {
        key?.let {
            lockKey(ownerId, it)
            createdBy(ownerId, it)
        }?.let { return@query it }
        // The row lock keeps an edit from changing the original halfway through reading it.
        if (lockedSave(id) == null) return@query null
        val latest = checkNotNull(latest(id))
        val original = (if (version == null || version == latest.version) latest else olderVersion(latest, version)) ?: return@query null
        val originalOwner = RecipesTable.select(RecipesTable.ownerId).where { RecipesTable.id eq id }.single()[RecipesTable.ownerId]
        val copyId = UUID.randomUUID().toString()
        write(original.copy(id = copyId), ownerId, version = 1, key, Original(id, original.title, originalOwner))
        copyId
    }

    /** What a copy is made from: recipe [id], its [title] and who owns it. */
    private class Original(val id: String, val title: String, val ownerId: String?)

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

    /** Adds or replaces [recipe] as [version], saved by the form [key]; a new copy says its [original]. Call it inside a transaction. */
    private fun write(recipe: Recipe, ownerId: String?, version: Int, key: SaveKey?, original: Original? = null) {
        val normalized = recipe.normalized()
        val yieldParts = recipe.yieldParts ?: storedYieldParts(recipe.id, recipe.yieldLabel)
        if (version > 1) keepVersion(recipe.id)
        RecipesTable.upsert(onUpdateExclude = setWhenAdded) {
            it[id] = recipe.id
            it[title] = recipe.title
            it[notes] = recipe.notes
            it[language] = recipe.language
            it[sourceName] = recipe.source?.name
            it[sourceAuthor] = recipe.source?.author
            it[sourceUrl] = recipe.source?.url
            it[servings] = recipe.servings
            it[yieldLabel] = recipe.yieldLabel
            it[yieldAmount] = yieldParts?.amount
            it[yieldSingular] = yieldParts?.singular
            it[yieldPlural] = yieldParts?.plural
            it[prepMinutes] = recipe.prepMinutes
            it[cookMinutes] = recipe.cookMinutes
            it[totalMinutes] = recipe.totalMinutes
            it[dietaryLabels] = normalized.dietaryLabels
            it[RecipesTable.ownerId] = ownerId
            it[RecipesTable.version] = version
            it[createdKey] = key?.id
            it[saveKey] = key?.id
            it[saveAttempt] = key?.attempt
            it[adaptedFromId] = original?.id
            it[adaptedFromTitle] = original?.title
            it[adaptedFromOwnerId] = original?.ownerId
            it[adaptedFromFormerMember] = false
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
            this[IngredientsTable.linkedVersion] = ingredient.recipeVersion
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

    /** What's stored when a recipe is added and kept when it's replaced: its owner, the form that added it and what it was copied from. */
    private val setWhenAdded = listOf(
        RecipesTable.ownerId,
        RecipesTable.createdKey,
        RecipesTable.adaptedFromId,
        RecipesTable.adaptedFromTitle,
        RecipesTable.adaptedFromOwnerId,
        RecipesTable.adaptedFromFormerMember,
    )

    /**
     * The stored amount and item of recipe [id]'s yield, if its text is still
     * [label]: an app from before RC-118 sends only the text, and an edit there
     * shouldn't lose the rest.
     */
    private fun storedYieldParts(id: String, label: String?): YieldParts? = label?.let {
        RecipesTable.selectAll()
            .where { (RecipesTable.id eq id) and (RecipesTable.yieldLabel eq label) }
            .singleOrNull()
            ?.yieldParts()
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

    override suspend fun remove(id: String, alwaysNotice: Boolean): RemovalResult = query {
        if (!lockWithLinking(id)) return@query RemovalResult.Missing
        removalDates()[id]?.let { return@query RemovalResult.Pending(it) }
        if (!alwaysNotice && !linkedByOthers(id)) return@query RemovalResult.Deleted(delete(id))
        TransactionManager.current().exec(
            "INSERT INTO recipe_removals (recipe_id, removal_date) VALUES (?, (now() AT TIME ZONE 'UTC')::date + ?)",
            listOf(TextColumnType() to id, IntegerColumnType() to REMOVAL_NOTICE_DAYS),
        )
        RemovalResult.Pending(removalDates().getValue(id))
    }

    override suspend fun keep(id: String): Boolean = query {
        // With the row locked, the recipe is either kept or deleted by [deleteDue], never half of each.
        if (lockedSave(id) == null) return@query false
        TransactionManager.current().exec("DELETE FROM recipe_removals WHERE recipe_id = ?", listOf(TextColumnType() to id))
        true
    }

    override suspend fun usedByOthers(id: String): Boolean = query { linkedByOthers(id) }

    /** Whether any recipe that links to [id] isn't its owner's. Call it inside a transaction. */
    private fun linkedByOthers(id: String): Boolean {
        val owner = RecipesTable.select(RecipesTable.ownerId).where { RecipesTable.id eq id }.singleOrNull()?.get(RecipesTable.ownerId)
        return RecipesTable.select(RecipesTable.ownerId)
            .where { RecipesTable.id inSubQuery linkingTo(id) }
            .any { it[RecipesTable.ownerId] == null || it[RecipesTable.ownerId] != owner }
    }

    override suspend fun dueRemovals(): List<String> = query { due() }

    /** Call it inside a transaction. */
    private fun due(): List<String> = buildList {
        // Etc/GMT+12 is UTC-12, where a day ends last.
        TransactionManager.current().exec(
            "SELECT recipe_id FROM recipe_removals WHERE removal_date < (now() AT TIME ZONE 'Etc/GMT+12')::date ORDER BY removal_date, recipe_id",
        ) { rows -> while (rows.next()) add(rows.getString(1)) }
    }

    override suspend fun deleteDue(id: String): List<String>? = query {
        // Asked again once the row is locked: another server may have deleted it meanwhile.
        if (lockWithLinking(id) && id in due()) delete(id) else null
    }

    override suspend fun removalNotices(userId: String): List<RemovalNotice> = query {
        buildList<RemovalNotice> {
            TransactionManager.current().exec(
                """
                SELECT r.id, r.title, x.removal_date::text, mine.id, mine.title
                FROM recipe_removals x
                JOIN recipes r ON r.id = x.recipe_id AND r.owner_id IS DISTINCT FROM ?
                JOIN recipes mine ON mine.owner_id = ? AND EXISTS (
                    SELECT 1 FROM recipe_ingredients i WHERE i.recipe_id = mine.id AND i.linked_recipe_id = r.id
                )
                ORDER BY x.removal_date, r.title, r.id, mine.title, mine.id
                """.trimIndent(),
                listOf(TextColumnType() to userId, TextColumnType() to userId),
            ) { rows ->
                while (rows.next()) {
                    val recipe = RecipeReference(rows.getString(1), rows.getString(2))
                    val mine = RecipeReference(rows.getString(4), rows.getString(5))
                    val last = lastOrNull()?.takeIf { it.recipe == recipe }
                    if (last == null) add(RemovalNotice(recipe, rows.getString(3), listOf(mine))) else set(lastIndex, last.copy(usedBy = last.usedBy + mine))
                }
            }
        }
    }

    private fun linkingTo(id: String) = IngredientsTable.select(IngredientsTable.recipeId).where { IngredientsTable.linkedRecipeId eq id }

    /**
     * Locks recipe [id] and the ones that link to it until the transaction
     * ends; false if there's no such recipe. Those go first, as a save locks
     * its recipe before the ones it links to. With [id] locked, no save can
     * link to it.
     */
    private fun lockWithLinking(id: String): Boolean {
        RecipesTable.select(RecipesTable.id).where { RecipesTable.id inSubQuery linkingTo(id) }.orderBy(RecipesTable.id).forUpdate().toList()
        return lockedSave(id) != null
    }

    /**
     * Deletes recipe [id], unlinking what links to it, and returns the ids of
     * its photos. Everything else of it goes with its row. Call it after
     * [lockWithLinking], in the same transaction.
     */
    private fun delete(id: String): List<String> {
        IngredientsTable.selectAll().where { IngredientsTable.linkedRecipeId eq id }.toList().groupBy { it[IngredientsTable.recipeId] }.forEach { (linkingId, rows) ->
            val allergens = allergensByLink(linkingId)
            rows.forEach { row ->
                val plain = row.toIngredient().unlinked(allergens)
                IngredientsTable.update({ (IngredientsTable.recipeId eq linkingId) and (IngredientsTable.position eq row[IngredientsTable.position]) }) {
                    it[linkedRecipeId] = null
                    it[linkedVersion] = null
                    it[IngredientsTable.allergens] = plain.allergens
                }
            }
        }
        keptVersionsLinkingTo(id).forEach { (linkingId, linkingVersion) ->
            val isThatVersion = (VersionsTable.recipeId eq linkingId) and (VersionsTable.version eq linkingVersion)
            val kept = VersionsTable.select(VersionsTable.content).where { isThatVersion }.single()[VersionsTable.content]
            val allergens = allergensByLink(linkingId, linkingVersion)
            VersionsTable.update({ isThatVersion }) {
                it[content] = kept.copy(ingredients = kept.ingredients.map { line -> if (line.recipeId == id) line.unlinked(allergens) else line })
            }
        }
        val images = imagesByRecipe(id)[id].orEmpty().map { it.id }
        RecipesTable.deleteWhere { RecipesTable.id eq id }
        return images
    }

    /** This ingredient as a plain one, with the allergens of the recipe it linked to as its own. */
    private fun Ingredient.unlinked(allergensByLink: Map<RecipeLink, List<String>>) = copy(
        recipeId = null,
        recipeVersion = null,
        allergens = (allergens + link?.let(allergensByLink::get).orEmpty()).inAllergenOrder(),
    )

    /** The kept versions, by recipe id and number, with an ingredient that links to recipe [id]. No foreign key finds these. */
    private fun keptVersionsLinkingTo(id: String): List<Pair<String, Int>> = buildList {
        TransactionManager.current().exec(
            """
            SELECT recipe_id, version FROM recipe_versions
            WHERE content -> 'ingredients' @> jsonb_build_array(jsonb_build_object('recipeId', ?::text))
            """.trimIndent(),
            listOf(TextColumnType() to id),
        ) { rows -> while (rows.next()) add(rows.getString(1) to rows.getInt(2)) }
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
        val ingredients = rows
            .orderBy(IngredientsTable.recipeId to SortOrder.ASC, IngredientsTable.position to SortOrder.ASC)
            .map { it[IngredientsTable.recipeId] to it.toIngredient() }
        val allergens = allergensByLink(onlyRecipeId)
        val latestVersions = latestVersions(ingredients.map { it.second })
        val removalDates = removalDates()
        return ingredients.groupBy({ it.first }, { it.second.withLinkInfo(allergens, latestVersions, removalDates) })
    }

    /** This ingredient with what's known about the recipe it links to, if any. */
    private fun Ingredient.withLinkInfo(
        allergens: Map<RecipeLink, List<String>>,
        latestVersions: Map<String, Int>,
        removalDates: Map<String, String>,
    ): Ingredient {
        val link = link ?: return this
        return copy(
            linkedAllergens = allergens[link].orEmpty(),
            newerRecipeVersion = latestVersions[link.recipeId]?.takeIf { link.version != null && it > link.version },
            linkedRemovalDate = removalDates[link.recipeId],
        )
    }

    /** The [Recipe.removalDate] of each recipe that's going away (RC-40): few at any time. Call it inside a transaction. */
    private fun removalDates(): Map<String, String> = buildMap {
        TransactionManager.current().exec("SELECT recipe_id, removal_date::text FROM recipe_removals") { rows ->
            while (rows.next()) put(rows.getString(1), rows.getString(2))
        }
    }

    /** The latest version of each recipe that one of [ingredients] stays on a version of (RC-120). */
    private fun latestVersions(ingredients: List<Ingredient>): Map<String, Int> {
        val pinned = ingredients.filter { it.recipeVersion != null }.mapNotNull { it.recipeId }.distinct()
        if (pinned.isEmpty()) return emptyMap()
        return RecipesTable.select(RecipesTable.id, RecipesTable.version)
            .where { RecipesTable.id inList pinned }
            .associate { it[RecipesTable.id] to it[RecipesTable.version] }
    }

    /**
     * For each recipe that ingredients link to, the allergens in it and in
     * every recipe it's made from in turn (RC-31). The links are those of all
     * recipes, or of [onlyRecipeId], as it is now or at [version]. A link that
     * stays on a version gets that version's allergens (RC-120). UNION drops
     * links already reached, so it ends even if stored links ever form a loop.
     */
    private fun allergensByLink(onlyRecipeId: String?, version: Int? = null): Map<RecipeLink, List<String>> {
        val start = if (onlyRecipeId == null) "SELECT id, NULL::integer FROM recipes" else "SELECT ?::text, ?::integer"
        val found = mutableMapOf<RecipeLink, MutableSet<String>>()
        TransactionManager.current().exec(
            """
            WITH RECURSIVE reached (link_id, link_version, recipe_id, version) AS (
                SELECT line.linked_recipe_id, line.linked_version, line.linked_recipe_id, line.linked_version
                FROM ($start) AS source (recipe_id, version) CROSS JOIN LATERAL ($INGREDIENTS_AT) AS line
                WHERE line.linked_recipe_id IS NOT NULL
                UNION
                SELECT source.link_id, source.link_version, line.linked_recipe_id, line.linked_version
                FROM reached AS source CROSS JOIN LATERAL ($INGREDIENTS_AT) AS line
                WHERE line.linked_recipe_id IS NOT NULL
            )
            SELECT DISTINCT source.link_id, source.link_version, allergen
            FROM reached AS source
            CROSS JOIN LATERAL ($INGREDIENTS_AT) AS line
            CROSS JOIN LATERAL unnest(line.allergens) AS allergen
            """.trimIndent(),
            if (onlyRecipeId == null) emptyList() else listOf(TextColumnType() to onlyRecipeId, IntegerColumnType() to version),
            // Named, because Exposed guesses the kind from the first word and doesn't know WITH.
            StatementType.SELECT,
        ) { rows ->
            while (rows.next()) {
                val link = RecipeLink(rows.getString(1), rows.getInt(2).takeUnless { rows.wasNull() })
                found.getOrPut(link) { mutableSetOf() } += rows.getString(3)
            }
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
        yieldParts = yieldParts(),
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

    /** The three yield columns as one value; null when the yield is only text. */
    private fun ResultRow.yieldParts(): YieldParts? = this[RecipesTable.yieldAmount]?.let {
        YieldParts(it, singular = this[RecipesTable.yieldSingular], plural = this[RecipesTable.yieldPlural])
    }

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

    private fun ResultRow.toIngredient() = Ingredient(
        name = this[IngredientsTable.name],
        quantity = this[IngredientsTable.quantity],
        unit = this[IngredientsTable.unit],
        note = this[IngredientsTable.note],
        recipeId = this[IngredientsTable.linkedRecipeId],
        recipeVersion = this[IngredientsTable.linkedVersion],
        allergens = this[IngredientsTable.allergens],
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
