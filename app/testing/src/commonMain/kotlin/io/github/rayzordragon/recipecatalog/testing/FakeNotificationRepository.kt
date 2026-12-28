package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Keeps each user's choice in memory and remembers what the server was asked. While [error] is set, those requests fail with it. */
class FakeNotificationRepository(vararg choices: Pair<String, Boolean>) : NotificationRepository {

    val choices = MutableStateFlow(choices.toMap())
    var error: DataError? = null
    var failWrites = false

    /** Every request, including those that failed: "<user> <token>", or "none" to stop. */
    val requests = mutableListOf<String>()

    override fun recipeUpdates(userId: String): Flow<Boolean?> = choices.map { it[userId] }.distinctUntilChanged()

    override suspend fun setRecipeUpdates(userId: String, on: Boolean) {
        if (failWrites) throw IllegalStateException("disk full")
        choices.value += userId to on
    }

    override suspend fun registerPhone(userId: String, token: String) = request("$userId $token")

    override suspend fun unregisterPhone() = request("none")

    private fun request(what: String) {
        requests += what
        error?.let { throw DataException(it) }
    }
}
