package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.SHARED_RECIPE_PATH
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.origin
import io.ktor.server.request.header
import io.ktor.server.request.host
import io.ktor.server.request.port
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/**
 * The web page a shared recipe link opens for someone without the app (RC-44):
 * the recipe's latest version, to read only. A recipe that's gone, or never
 * was, gets a page saying so. With the app installed, the phone opens the app
 * instead and never asks for this ([appLinkRoutes]).
 */
fun Route.sharedRecipeRoute(recipes: RecipeRepository) = rateLimitReads {
    get("$SHARED_RECIPE_PATH/{id}") {
        val recipe = recipes.byId(call.parameters["id"]!!)
        if (recipe == null) {
            call.respondPage(missingRecipePage(), HttpStatusCode.NotFound)
        } else {
            call.respondPage(recipePage(recipe, call.siteAddress()), HttpStatusCode.OK)
        }
    }
}

private suspend fun ApplicationCall.respondPage(html: String, status: HttpStatusCode) {
    // Only people with the link should find it.
    response.header("X-Robots-Tag", "noindex")
    // An edit shows at the next visit.
    response.header(HttpHeaders.CacheControl, "no-cache")
    response.header("Referrer-Policy", "no-referrer")
    // Recipes are other people's text: even if some got past the escaping, no script would run.
    response.header(
        "Content-Security-Policy",
        "default-src 'none'; img-src 'self'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
    )
    respondText(html, ContentType.Text.Html, status)
}

/** This site as the visitor reached it, such as `https://recipes.example.com`. Link previews need whole addresses. */
private fun ApplicationCall.siteAddress(): String {
    // Behind the proxy the connection itself is always plain HTTP; see HttpsOnly.
    val scheme = request.header(HttpHeaders.XForwardedProto)?.trim()?.lowercase()?.takeIf { it == "https" }
    if (scheme != null) return "$scheme://${request.host()}"
    val port = request.port()
    return "${request.origin.scheme}://${request.host()}${if (port == 80) "" else ":$port"}"
}
