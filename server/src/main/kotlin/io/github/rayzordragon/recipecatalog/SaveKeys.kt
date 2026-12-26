package io.github.rayzordragon.recipecatalog

import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.header
import java.util.UUID

/**
 * The form this save comes from (RC-126), or null when the app didn't say or
 * sent something that isn't a [SaveKey]: the save then works as it does for
 * apps that send none.
 */
fun ApplicationCall.saveKey(): SaveKey? {
    val id = request.header(SaveKey.ID_HEADER)?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: return null
    val attempt = request.header(SaveKey.ATTEMPT_HEADER)?.toIntOrNull()?.takeIf { it > 0 } ?: return null
    return SaveKey(id.toString(), attempt)
}

/** A stored recipe's last save: its version, and the form it came from if that's known. */
data class LastSave(val version: Int, val key: SaveKey?)

/** What to do with a save of a recipe that's already stored. */
enum class SaveDecision {
    Write,

    /** A later attempt by the same form is already stored: keep that one. */
    Superseded,

    /** Something else saved the recipe since: a conflict. */
    Stale,
}

/**
 * Decides on a save by the form [key] that started from version [from] (null
 * for a new recipe, which started from none). The form that saved last may go
 * over its own save, whatever version it started from: nobody else's changes
 * are in there.
 */
fun LastSave.decide(from: Int?, key: SaveKey?): SaveDecision {
    val last = this.key
    return when {
        key != null && key.id == last?.id -> if (key.attempt < last.attempt) SaveDecision.Superseded else SaveDecision.Write
        from == version -> SaveDecision.Write
        else -> SaveDecision.Stale
    }
}
