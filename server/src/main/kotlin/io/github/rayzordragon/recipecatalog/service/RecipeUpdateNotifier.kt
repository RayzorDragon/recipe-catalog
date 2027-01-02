package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.data.DeviceRepository
import io.github.rayzordragon.recipecatalog.data.RemovalAnnouncement
import io.github.rayzordragon.recipecatalog.data.UpdateNotice
import io.github.rayzordragon.recipecatalog.englishDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * Tells people that a recipe theirs use as an ingredient was edited, on their
 * phones (RC-41) and by email (RC-42), whichever they turned on. Also that one
 * is going away (RC-40), under the same switches.
 *
 * @param push null when notifications to phones aren't set up: then none are sent.
 * @param emails null when emails aren't set up, likewise.
 * @param scope where sending runs, so a save doesn't wait for it. On Cloud Run
 *   that needs CPU outside requests ("instance-based billing").
 */
class RecipeUpdateNotifier(
    private val devices: DeviceRepository,
    private val push: PushSender?,
    private val emails: EmailOutbox?,
    private val scope: CoroutineScope,
) {
    private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.Push")

    /** Call after the owner edited recipe [id], now called [title]. Returns at once. */
    fun recipeEdited(id: String, title: String): Job? {
        return inBackground("Couldn't send the notifications for an edited recipe") {
            val notices = devices.claimUpdateNotices(id, byEmail = emails != null)
            emails?.wake()
            if (push != null) notices.forEach { send(push, it, updateMessage(id, title, it)) }
        }
    }

    /** Call after removing recipes gave any a [io.github.rayzordragon.recipecatalog.Recipe.removalDate]. Returns at once. */
    fun removalsPlanned(): Job? = inBackground("Couldn't send the notifications for recipes that are going away") {
        val announcements = devices.claimRemovalAnnouncements(byEmail = emails != null)
        emails?.wake()
        if (push != null) {
            announcements.forEach { removal -> removal.notices.forEach { send(push, it, removalMessage(removal, it)) } }
        }
    }

    private fun inBackground(failure: String, send: suspend () -> Unit): Job? {
        if (push == null && emails == null) return null
        return scope.launch {
            try {
                send()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The change is stored; a missed notification must not look like a failed one.
                log.error(failure, e)
            }
        }
    }

    private suspend fun send(push: PushSender, notice: UpdateNotice, message: PushMessage) {
        notice.tokens.forEach { token ->
            if (push.send(token, message) == PushResult.TokenGone) devices.unregister(token)
        }
    }
}

/**
 * What [notice] says about the recipe [title] ([editedId]). Tapping it opens
 * the user's recipe that uses it, or, when several do, the edited recipe,
 * which lists them. In English until RC-69 writes it in the user's language.
 */
internal fun updateMessage(editedId: String, title: String, notice: UpdateNotice): PushMessage {
    val only = notice.recipes.singleOrNull()
    return PushMessage(
        title = "$title was updated",
        body = if (only != null) "Your recipe ${only.title} uses it." else "${notice.recipes.size} of your recipes use it.",
        recipeId = only?.id ?: editedId,
    )
}

/** That a recipe [notice]'s owner uses is going away. Tapping it opens what [updateMessage] does. */
internal fun removalMessage(removal: RemovalAnnouncement, notice: UpdateNotice): PushMessage {
    val (recipe, removalDate) = removal
    val only = notice.recipes.singleOrNull()
    val uses = if (only != null) "Your recipe ${only.title} uses it." else "${notice.recipes.size} of your recipes use it."
    return PushMessage(
        title = "${recipe.title} is being removed",
        body = "$uses It's unavailable after ${englishDate(removalDate)}.",
        recipeId = only?.id ?: recipe.id,
    )
}
