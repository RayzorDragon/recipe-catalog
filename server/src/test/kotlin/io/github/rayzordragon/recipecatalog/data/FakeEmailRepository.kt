package io.github.rayzordragon.recipecatalog.data

import java.util.UUID
import kotlin.time.Duration

/** Keeps settings in memory, and hands out each of [due] once. */
class FakeEmailRepository : EmailRepository {
    /** Who gets "Recipe updates" by email, and where. Their unsubscribe token is "token-" and their id. */
    val addresses = HashMap<String, String>()

    /** What [claimDue] returns, in order. */
    val due = ArrayDeque<QueuedEmail>()

    /** What became of each email: "sent", "failed", or the wait before the next try. */
    val outcomes = LinkedHashMap<UUID, String>()

    override suspend fun recipeUpdates(userId: String) = userId in addresses

    override suspend fun turnOnRecipeUpdates(userId: String, address: String) {
        addresses[userId] = address
    }

    override suspend fun updateAddress(userId: String, address: String) {
        if (userId in addresses) addresses[userId] = address
    }

    override suspend fun turnOffRecipeUpdates(userId: String) {
        addresses -= userId
    }

    override suspend fun unsubscribeFromRecipeUpdates(token: String): Boolean {
        val userId = token.removePrefix("token-")
        return (userId != token).also { addresses -= userId }
    }

    override suspend fun claimDue(retryAfter: Duration) = due.removeFirstOrNull()

    override suspend fun markSent(id: UUID) {
        outcomes[id] = "sent"
    }

    override suspend fun retryLater(id: UUID, delay: Duration) {
        outcomes[id] = "$delay"
    }

    override suspend fun giveUp(id: UUID) {
        outcomes[id] = "failed"
    }
}
