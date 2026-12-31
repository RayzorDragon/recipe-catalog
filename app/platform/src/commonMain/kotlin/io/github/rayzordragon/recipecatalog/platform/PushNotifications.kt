package io.github.rayzordragon.recipecatalog.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Notifications on this phone (RC-41), through Firebase Cloud Messaging on
 * both platforms; on iOS that passes them on to Apple's APNs (ADR 1, tier 1).
 * Create one per process.
 */
interface PushNotifications {
    /** The recipe a tapped notification or link asks for. */
    val recipeToOpen: RecipeToOpen

    /** Whether the phone lets the app show notifications now. */
    suspend fun allowed(): Boolean

    /**
     * Asks the user to allow notifications. The phone shows its question only
     * while it still may; after a "no" this does nothing, and only the phone's
     * settings help ([openPhoneSettings]). Returns once the question is
     * answered or gone; ask [allowed] for the outcome.
     */
    suspend fun requestPermission()

    /**
     * This phone's Firebase Cloud Messaging token, which the server sends
     * notifications to, or null when there's none now, such as offline. The
     * first call creates it, so make it only for someone who wants them.
     */
    suspend fun token(): String?

    /** Opens the phone's settings for this app's notifications. */
    fun openPhoneSettings()
}

/**
 * Holds the recipe a tapped notification, or a tapped link to one (RC-44),
 * asks for until the app shows it: the tap can come before the app has
 * started. Main thread only.
 */
class RecipeToOpen {
    private val _id = MutableStateFlow<String?>(null)

    /** The recipe's id, or null when there's nothing to open. */
    val id: StateFlow<String?> = _id.asStateFlow()

    /** Called by each platform when a notification about recipe [id] is tapped. */
    fun open(id: String) {
        _id.value = id
    }

    /** Called once the recipe is on screen, so it opens only once. */
    fun opened() {
        _id.value = null
    }
}
