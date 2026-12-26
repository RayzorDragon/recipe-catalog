package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/**
 * Says which open recipe form a save comes from (RC-126), so the server can
 * tell a retry from another recipe or someone else's change. The app may give
 * up waiting for a save that the server still stores; without this, saving
 * again would add a second copy, or report a conflict with the cook's own edit.
 *
 * Sent with every save in the [ID_HEADER] and [ATTEMPT_HEADER] headers. Saves
 * without them work as they did before.
 *
 * @param id random, a UUID; one per open form, and kept with its draft.
 * @param attempt counts the form's saves, from 1: an earlier one that reaches
 *   the database late must not replace a later one.
 */
@Serializable
data class SaveKey(val id: String, val attempt: Int) {
    companion object {
        const val ID_HEADER = "Save-Key"
        const val ATTEMPT_HEADER = "Save-Attempt"
    }
}
