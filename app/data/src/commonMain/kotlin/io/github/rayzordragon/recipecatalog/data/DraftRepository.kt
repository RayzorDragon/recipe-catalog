package io.github.rayzordragon.recipecatalog.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * A recipe form's unsaved changes (RC-53).
 *
 * @param recipeId the recipe being edited, or null for a new recipe.
 * @param title the title as typed, to name the draft in the recipe list.
 * @param content the form as the recipes feature wrote it; this layer doesn't read it.
 * @param photos the names of the photos it needs from the [DraftPhotoStore] (RC-50).
 */
data class RecipeDraft(val recipeId: String?, val title: String, val content: String, val photos: List<String> = emptyList())

/**
 * Unsaved recipe drafts, kept on this device only and never synced. Each
 * signed-in user has their own: one for a new recipe and one per recipe being
 * edited. Drafts are a safety net, so a file that can't be read or written
 * counts as having none rather than failing the form.
 */
interface DraftRepository {
    /** [userId]'s drafts, oldest first. Emits again on every change. */
    fun drafts(userId: String): Flow<List<RecipeDraft>>

    /** [userId]'s draft for [recipeId] (null: a new recipe), or null when there's none. */
    suspend fun draft(userId: String, recipeId: String?): RecipeDraft?

    /** Keeps [draft] for [userId], replacing their earlier draft for the same recipe. */
    suspend fun saveDraft(userId: String, draft: RecipeDraft)

    /** Removes [userId]'s draft for [recipeId], if there is one. */
    suspend fun deleteDraft(userId: String, recipeId: String?)
}

/**
 * Drafts in the app's DataStore Preferences file (the settings file), under
 * one key holding them all as JSON. A photo that no draft names any more is
 * deleted from [photos] (RC-50).
 */
class DataStoreDraftRepository(
    private val dataStore: DataStore<Preferences>,
    private val photos: DraftPhotoStore,
) : DraftRepository {

    /** Whether photos left behind by earlier runs of the app were cleared away in this one. */
    private var clearedLeftovers = false

    override fun drafts(userId: String): Flow<List<RecipeDraft>> = dataStore.data
        .map { preferences -> stored(preferences).filter { it.userId == userId }.map(StoredDraft::toDraft) }
        .catch { if (it is CancellationException) throw it else emit(emptyList()) }
        .distinctUntilChanged()

    override suspend fun draft(userId: String, recipeId: String?): RecipeDraft? =
        drafts(userId).first().firstOrNull { it.recipeId == recipeId }

    override suspend fun saveDraft(userId: String, draft: RecipeDraft) = change { drafts ->
        drafts.filterNot { it.isFor(userId, draft.recipeId) } +
            StoredDraft(userId, draft.recipeId, draft.title, draft.content, draft.photos)
    }

    override suspend fun deleteDraft(userId: String, recipeId: String?) = change { drafts ->
        drafts.filterNot { it.isFor(userId, recipeId) }
    }

    private suspend fun change(transform: (List<StoredDraft>) -> List<StoredDraft>) {
        try {
            var before = emptySet<String>()
            var after = emptySet<String>()
            dataStore.edit { preferences ->
                val old = stored(preferences)
                val drafts = transform(old)
                before = old.photoNames()
                after = drafts.photoNames()
                if (drafts.isEmpty()) preferences.remove(DRAFTS) else preferences[DRAFTS] = json.encodeToString(drafts)
            }
            photos.delete(before - after)
            if (!clearedLeftovers) {
                clearedLeftovers = true
                photos.deleteLeftovers(after)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A draft that couldn't be written is lost, as it would be without drafts.
            // The form itself keeps working.
        }
    }

    @Serializable
    private data class StoredDraft(
        val userId: String,
        val recipeId: String?,
        val title: String,
        val content: String,
        val photos: List<String> = emptyList(),
    ) {
        fun isFor(userId: String, recipeId: String?) = this.userId == userId && this.recipeId == recipeId

        fun toDraft() = RecipeDraft(recipeId, title, content, photos)
    }

    private companion object {
        val DRAFTS = stringPreferencesKey("recipe_drafts")
        val json = Json { ignoreUnknownKeys = true }

        fun List<StoredDraft>.photoNames(): Set<String> = flatMap { it.photos }.toSet()

        /** The drafts in [preferences]; none when the value can't be read, e.g. one a newer version wrote. */
        fun stored(preferences: Preferences): List<StoredDraft> {
            val text = preferences[DRAFTS] ?: return emptyList()
            return try {
                json.decodeFromString<List<StoredDraft>>(text)
            } catch (_: SerializationException) {
                emptyList()
            } catch (_: IllegalArgumentException) {
                emptyList()
            }
        }
    }
}
