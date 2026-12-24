package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.data.DraftRepository
import io.github.rayzordragon.recipecatalog.data.RecipeDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Keeps drafts in memory, per user, as the DataStore one does in its file. */
class FakeDraftRepository : DraftRepository {
    private val stored = MutableStateFlow<List<Pair<String, RecipeDraft>>>(emptyList())

    /** [userId]'s drafts now. */
    fun draftsOf(userId: String): List<RecipeDraft> = stored.value.filter { it.first == userId }.map { it.second }

    override fun drafts(userId: String): Flow<List<RecipeDraft>> =
        stored.map { all -> all.filter { it.first == userId }.map { it.second } }

    override suspend fun draft(userId: String, recipeId: String?): RecipeDraft? =
        draftsOf(userId).firstOrNull { it.recipeId == recipeId }

    override suspend fun saveDraft(userId: String, draft: RecipeDraft) = stored.update { all ->
        all.filterNot { it.first == userId && it.second.recipeId == draft.recipeId } + (userId to draft)
    }

    override suspend fun deleteDraft(userId: String, recipeId: String?) = stored.update { all ->
        all.filterNot { it.first == userId && it.second.recipeId == recipeId }
    }
}
