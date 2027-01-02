package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.AdaptedFrom
import io.github.rayzordragon.recipecatalog.MAX_RECIPE_IMAGES
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.SaveKey
import java.util.UUID

/** An in-memory [RecipeRepository] fake for route tests that don't need a database. */
class FakeRecipeRepository(initial: List<Recipe> = emptyList()) : RecipeRepository {
    private val recipes = LinkedHashMap<String, Recipe>().apply { initial.forEach { put(it.id, it) } }

    override suspend fun all(tag: String?, dietaryLabel: String?, viewerId: String?) = recipes.values.filter {
        (tag == null || tag in it.tags) && (dietaryLabel == null || dietaryLabel in it.dietaryLabels) &&
            (it.id !in removalDates || (viewerId != null && owners[it.id] == viewerId))
    }.map(::withLanguages)

    /** The versions of each recipe that later saves replaced (RC-120), oldest first. */
    private val replaced = HashMap<String, List<Recipe>>()

    override suspend fun byId(id: String, version: Int?): Recipe? {
        val latest = recipes[id] ?: return null
        if (version == null || version == latest.version) return withLanguages(latest)
        return replaced[id].orEmpty().firstOrNull { it.version == version }?.copy(newerVersion = latest.version)
    }

    override suspend fun olderVersions(id: String) = replaced[id].orEmpty().map { it.version }.reversed()

    private val translations = HashMap<String, Map<String, RecipeTranslation>>()

    /** The recipe with the languages of its translations and the dates of removals (RC-40). */
    private fun withLanguages(recipe: Recipe): Recipe {
        val languages = translations[recipe.id]?.keys?.sorted() ?: recipe.translationLanguages
        val ingredients = recipe.ingredients.map { it.copy(linkedRemovalDate = removalDates[it.recipeId]) }
        return recipe.copy(translationLanguages = languages, ingredients = ingredients, removalDate = removalDates[recipe.id])
    }

    override suspend fun translations(id: String) = translations[id].orEmpty()

    override suspend fun saveTranslation(id: String, language: String, translation: RecipeTranslation) {
        check(id in recipes) { "No recipe $id" }
        translations[id] = translations(id) + (language to translation)
    }

    /** Which upload added each photo: its recipe and key to the photo's id. */
    private val uploads = HashMap<Pair<String, String>, String>()

    override suspend fun uploadedImage(id: String, uploadKey: String) =
        recipes[id]?.images?.firstOrNull { it.id == uploads[id to uploadKey] }

    override suspend fun arrangeImages(id: String, arrangement: RecipeImageArrangement): ArrangedImages? {
        val recipe = recipes[id] ?: return null
        return recipe.images.arranged(arrangement).also { recipes[id] = recipe.copy(images = it.images) }
    }

    override suspend fun addImage(id: String, image: RecipeImage, uploadKey: String?): AddImageResult {
        val recipe = recipes[id] ?: return AddImageResult.Missing
        uploadKey?.let { uploadedImage(id, it) }?.let { return AddImageResult.AlreadyAdded(it) }
        if (recipe.images.size >= MAX_RECIPE_IMAGES) return AddImageResult.Full
        recipes[id] = recipe.copy(images = recipe.images + image)
        if (uploadKey != null) uploads[id to uploadKey] = image.id
        return AddImageResult.Added
    }

    private val owners = HashMap<String, String?>()

    /** The form that added each recipe, and the one that saved it last (RC-126). */
    private val createdKeys = HashMap<String, String?>()
    private val saveKeys = HashMap<String, SaveKey?>()

    override suspend fun save(recipe: Recipe, ownerId: String?) = write(recipe, ownerId, key = null)

    private fun write(recipe: Recipe, ownerId: String?, key: SaveKey?) {
        if (recipe.id !in recipes) {
            owners[recipe.id] = ownerId
            createdKeys[recipe.id] = key?.id
        }
        recipes[recipe.id]?.let { replaced[recipe.id] = replaced[recipe.id].orEmpty() + it }
        recipes[recipe.id] = recipe.copy(
            version = (recipes[recipe.id]?.version ?: 0) + 1,
            canEdit = false,
            ownerName = null,
            images = recipes[recipe.id]?.images.orEmpty(),
            adaptedFrom = recipes[recipe.id]?.adaptedFrom,
        )
        saveKeys[recipe.id] = key
    }

    override suspend fun createdId(ownerId: String, key: SaveKey) =
        recipes.keys.firstOrNull { owners[it] == ownerId && createdKeys[it] == key.id }

    override suspend fun create(recipe: Recipe, ownerId: String, key: SaveKey?): CreateResult {
        val existing = key?.let { createdId(ownerId, it) }
        if (existing == null) {
            write(recipe, ownerId, key)
            return CreateResult(recipe.id, stale = false)
        }
        return CreateResult(existing, stale = replace(recipe.copy(id = existing), from = null, key) == UpdateResult.Stale)
    }

    override suspend fun copy(id: String, ownerId: String, key: SaveKey?, version: Int?): String? {
        key?.let { createdId(ownerId, it) }?.let { return it }
        val original = byId(id, version) ?: return null
        val copyId = UUID.randomUUID().toString()
        write(original.copy(id = copyId), ownerId, key)
        recipes[copyId] = recipes.getValue(copyId).copy(adaptedFrom = AdaptedFrom(original.title, id))
        return copyId
    }

    override suspend fun update(recipe: Recipe, key: SaveKey?) = replace(recipe, from = recipe.version, key)

    private fun replace(recipe: Recipe, from: Int?, key: SaveKey?): UpdateResult {
        val stored = recipes[recipe.id] ?: return UpdateResult.Missing
        return when (LastSave(stored.version, saveKeys[recipe.id]).decide(from, key)) {
            SaveDecision.Write -> UpdateResult.Saved.also { write(recipe, ownerId = null, key) }
            SaveDecision.Superseded -> UpdateResult.Saved
            SaveDecision.Stale -> UpdateResult.Stale
        }
    }

    /** The recipes that are going away, and when. */
    val removalDates = HashMap<String?, String>()

    /** Which of them are past their date. */
    val due = mutableListOf<String>()

    /** Recipes whose deletion fails. */
    val undeletable = mutableSetOf<String>()

    private fun linkingTo(id: String) = recipes.values.filter { recipe -> recipe.ingredients.any { it.recipeId == id } }

    override suspend fun remove(id: String, alwaysNotice: Boolean): RemovalResult {
        if (id !in recipes) return RemovalResult.Missing
        if (!alwaysNotice && id !in removalDates && !usedByOthers(id)) return RemovalResult.Deleted(delete(id))
        return RemovalResult.Pending(removalDates.getOrPut(id) { "2027-01-31" })
    }

    override suspend fun keep(id: String): Boolean {
        removalDates -= id
        return id in recipes
    }

    override suspend fun usedByOthers(id: String) = linkingTo(id).any { owners[it.id] == null || owners[it.id] != owners[id] }

    override suspend fun dueRemovals() = due.toList()

    override suspend fun deleteDue(id: String): List<String>? {
        check(id !in undeletable) { "Can't delete $id" }
        return if (due.remove(id)) delete(id) else null
    }

    private fun delete(id: String): List<String> {
        linkingTo(id).forEach { recipe ->
            recipes[recipe.id] = recipe.copy(ingredients = recipe.ingredients.map { if (it.recipeId == id) it.copy(recipeId = null, recipeVersion = null) else it })
        }
        removalDates -= id
        return recipes.remove(id)?.images.orEmpty().map { it.id }
    }

    override suspend fun removalNotices(userId: String) = removalDates.keys.filterNotNull().filter { owners[it] != userId }.mapNotNull { id ->
        val mine = linkingTo(id).filter { owners[it.id] == userId }.map { RecipeReference(it.id, it.title) }
        if (mine.isEmpty()) null else RemovalNotice(RecipeReference(id, recipes.getValue(id).title), removalDates.getValue(id), mine)
    }

    override suspend fun ownership(id: String) =
        if (id in recipes) RecipeOwnership(owners[id]) else null
}
