package io.github.rayzordragon.recipecatalog.routes

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.request.header
import io.ktor.server.request.host
import io.ktor.server.request.httpMethod
import io.ktor.server.request.uri
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText

/**
 * Turns away requests that reached the proxy in front over plain HTTP (RC-38):
 * a read is redirected to HTTPS; anything else is refused with 403, since
 * whatever it carried has already crossed the network unprotected and a
 * redirect would hide that from the caller.
 *
 * The server itself only ever sees plain HTTP. Cloudflare's tunnel and Cloud
 * Run both say how the client connected in `X-Forwarded-Proto`, and replace
 * any value the client sent. A request without the header didn't come through
 * a proxy (local development, Docker's health check) and is let through.
 */
fun Application.installHttpsOnly() {
    install(HttpsOnly)
}

private val HttpsOnly = createApplicationPlugin("HttpsOnly") {
    onCall { call ->
        if (!call.cameOverPlainHttp()) return@onCall
        if (call.request.httpMethod == HttpMethod.Get || call.request.httpMethod == HttpMethod.Head) {
            call.respondRedirect("https://${call.request.host()}${call.request.uri}", permanent = true)
        } else {
            call.respondText("Use HTTPS.", status = HttpStatusCode.Forbidden)
        }
    }
}

private fun ApplicationCall.cameOverPlainHttp(): Boolean =
    request.header(HttpHeaders.XForwardedProto)?.trim().equals("http", ignoreCase = true)
