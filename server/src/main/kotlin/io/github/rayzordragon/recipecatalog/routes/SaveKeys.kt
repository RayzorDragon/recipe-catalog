package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.SaveKey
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
