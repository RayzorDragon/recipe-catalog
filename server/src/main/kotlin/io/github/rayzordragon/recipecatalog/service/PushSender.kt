package io.github.rayzordragon.recipecatalog.service

/**
 * A notification for one phone (RC-41).
 *
 * @property recipeId the recipe that tapping it opens.
 */
data class PushMessage(val title: String, val body: String, val recipeId: String)

/** How sending a [PushMessage] went. */
enum class PushResult {
    Sent,

    /** The app was uninstalled or its token replaced: this token will never work again. */
    TokenGone,

    /** Anything else; the token may still be good. */
    Failed,
}

/** Sends notifications to phones. */
fun interface PushSender {
    /** Sends [message] to the phone with [token]. Reports failures instead of throwing. */
    suspend fun send(token: String, message: PushMessage): PushResult
}
