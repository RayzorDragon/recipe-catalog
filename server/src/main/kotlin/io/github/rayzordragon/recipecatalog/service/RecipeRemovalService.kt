package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.data.ImageStore
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.data.RemovalResult
import io.github.rayzordragon.recipecatalog.data.UpdateResult
import io.github.rayzordragon.recipecatalog.data.link
import io.github.rayzordragon.recipecatalog.data.linkErrors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.days

/**
 * Removes recipes (RC-40). One that other people's recipes link to stays for
 * 30 days first, and those people are told.
 *
 * @param images null when the server keeps no photos.
 */
class RecipeRemovalService(
    private val recipes: RecipeRepository,
    private val images: ImageStore?,
    private val notifier: RecipeUpdateNotifier,
) {
    private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.Removal")

    /**
     * Removes recipe [id], now or after the notice, which [alwaysNotice] gives
     * in any case ([RecipeRepository.remove]). The caller checks that the user
     * may. Deleting one's account (RC-39) will call this too.
     */
    suspend fun remove(id: String, alwaysNotice: Boolean = false): RemovalResult {
        val result = recipes.remove(id, alwaysNotice)
        when (result) {
            is RemovalResult.Deleted -> deleteFiles(result.imageIds)
            is RemovalResult.Pending -> notifier.removalsPlanned()
            RemovalResult.Missing -> {}
        }
        return result
    }

    /** Runs [cleanUp] now and then once a day. */
    fun start(scope: CoroutineScope): Job = scope.launch {
        while (isActive) {
            try {
                cleanUp()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Such as the database being away. The next run finds the same recipes.
                log.error("Couldn't look for recipes to delete", e)
            }
            delay(1.days)
        }
    }

    /**
     * Deletes the recipes whose notice has passed. Running it again, or on two
     * servers at once, deletes nothing twice. Also tells people about removals
     * that the server stopped before announcing.
     */
    suspend fun cleanUp() {
        notifier.removalsPlanned()
        recipes.dueRemovals().forEach { id ->
            try {
                recipes.deleteDue(id)?.let {
                    deleteFiles(it)
                    log.info("Deleted recipe {} after its notice", id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One that fails must not keep the others; it's tried again tomorrow.
                log.error("Couldn't delete recipe {} after its notice", id, e)
            }
        }
    }

    private suspend fun deleteFiles(imageIds: List<String>) = imageIds.forEach { id ->
        try {
            images?.delete(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error("Couldn't delete photo {} of a deleted recipe", id, e)
        }
    }

    /**
     * Gives [userId] their own copy of recipe [linkedId], which is going away,
     * and makes the ingredients of their recipe [id] that link to it link to
     * the copy. An ingredient that stays on a version gets a copy of that
     * version. Their other recipes that do this use the same copy.
     *
     * Trying again after a failure is safe: a copy that was made is used, and
     * with nothing left to replace, the recipe stays as it is.
     */
    suspend fun saveLinkedCopy(id: String, linkedId: String, userId: String): LinkedCopyResult {
        repeat(MAX_TRIES) {
            val recipe = recipes.byId(id) ?: return LinkedCopyResult.Missing
            val linked = recipes.byId(linkedId)
            val removalDate = linked?.removalDate
            val links = recipe.ingredients.mapNotNull { it.link }.filter { it.recipeId == linkedId }.distinct()
            if (removalDate == null || links.isEmpty()) return LinkedCopyResult.Done(recipe, changed = false)
            val copies = links.associateWith { link ->
                val version = link.version?.takeIf { it != linked.version }
                // The date is in the key, so a recipe that was kept after all and is removed again later gets a new copy.
                recipes.copy(linkedId, userId, SaveKey("removal $removalDate $linkedId ${version ?: "latest"}", attempt = 1), version)
            }
            // Gone since it was read, and the link with it.
            if (copies.values.any { it == null }) return@repeat
            val changed = recipe.copy(
                ingredients = recipe.ingredients.map { line ->
                    copies[line.link]?.let { line.copy(recipeId = it, recipeVersion = null) } ?: line
                },
            )
            // The copy may have been edited since to use this very recipe.
            val errors = recipes.linkErrors(changed)
            if (errors.isNotEmpty()) return LinkedCopyResult.Invalid(errors)
            when (recipes.update(changed)) {
                UpdateResult.Saved -> return LinkedCopyResult.Done(checkNotNull(recipes.byId(id)), changed = true)
                UpdateResult.Missing -> return LinkedCopyResult.Missing
                // Saved elsewhere meanwhile: do it to that version.
                UpdateResult.Stale -> {}
            }
        }
        return LinkedCopyResult.Busy
    }

    private companion object {
        const val MAX_TRIES = 3
    }
}

/** What [RecipeRemovalService.saveLinkedCopy] did. */
sealed interface LinkedCopyResult {
    /** [recipe] as stored now; not [changed] when it had no link to replace. */
    data class Done(val recipe: Recipe, val changed: Boolean) : LinkedCopyResult

    /** The recipe can't link to the copy. */
    data class Invalid(val errors: List<FieldError>) : LinkedCopyResult

    /** There's no such recipe. */
    data object Missing : LinkedCopyResult

    /** The recipe kept changing. */
    data object Busy : LinkedCopyResult
}
