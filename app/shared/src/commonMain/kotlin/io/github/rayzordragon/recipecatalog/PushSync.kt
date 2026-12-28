package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.NotificationRepository
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.PushNotifications
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the server sending notifications to this phone exactly while someone
 * is signed in, wants them and the phone allows them (RC-41). It belongs to
 * no screen, so the app root runs it.
 */
class PushSync(
    private val authService: AuthService,
    private val notifications: NotificationRepository,
    private val push: PushNotifications,
) {
    /**
     * Tells the server now, and on every sign-in, sign-out and change of the
     * setting, until cancelled. The app runs it each time it's back in front:
     * that's after the phone's permission question and its settings, too.
     */
    suspend fun run() {
        usersWhoWantUpdates().collectLatest { userId ->
            // Signing out offline must still stop them, so keep trying while the app is open.
            while (!sync(userId)) delay(RETRY_DELAY)
        }
    }

    /** The signed-in user if they want "Recipe updates", otherwise null. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun usersWhoWantUpdates(): Flow<String?> = authService.userIds()
        .flatMapLatest { userId ->
            if (userId == null) flowOf(null) else notifications.recipeUpdates(userId).map { on -> userId.takeIf { on == true } }
        }
        .distinctUntilChanged()

    /** Returns false when it's worth trying again soon. */
    private suspend fun sync(userId: String?): Boolean {
        try {
            if (userId == null || !push.allowed()) {
                notifications.unregisterPhone()
            } else {
                // Without a token there's nothing to send to; the next run asks again.
                val token = push.token() ?: return true
                notifications.registerPhone(userId, token)
            }
        } catch (e: DataException) {
            // The user didn't ask for this now, so there's nothing to tell them.
            return e.error != DataError.Network
        }
        return true
    }

    private companion object {
        val RETRY_DELAY = 30.seconds
    }
}
