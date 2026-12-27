package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.SaveKey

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
