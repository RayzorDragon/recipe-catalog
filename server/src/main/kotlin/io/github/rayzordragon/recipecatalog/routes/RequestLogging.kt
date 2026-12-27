package io.github.rayzordragon.recipecatalog.routes

import io.ktor.server.application.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.request.*
import org.slf4j.LoggerFactory
import org.slf4j.event.Level

/** The logger the request lines go to. */
const val REQUEST_LOGGER = "io.github.rayzordragon.recipecatalog.Requests"

/**
 * Logs one line per answered request: status, method, path and how long it
 * took, e.g. `200 GET /recipes/pancakes in 12 ms`. It shows when the server
 * is slow (RC-119). The query string and the caller are left out, and so is
 * /health, which Docker's health check calls every few seconds.
 */
fun Application.installRequestLogging() {
    install(CallLogging) {
        logger = LoggerFactory.getLogger(REQUEST_LOGGER)
        level = Level.INFO
        filter { call -> call.request.path() != "/health" }
        format { call -> requestLogLine(call) }
    }
}

internal fun requestLogLine(call: ApplicationCall): String {
    val status = call.response.status()?.value ?: "-"
    return "$status ${call.request.httpMethod.value} ${call.request.path()} in ${call.processingTimeMillis()} ms"
}
