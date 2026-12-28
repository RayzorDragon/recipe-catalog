package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.data.EmailRepository
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.util.escapeHTML

/**
 * The links in emails that stop them (RC-42). They need no sign-in, only the
 * token in the query string, which the request log leaves out. Not part of the
 * API: people and email apps open them.
 *
 * Only POST unsubscribes. Email apps send one for their own unsubscribe button
 * (RFC 8058). The link in the text opens the page below, which sends it by
 * itself, so that's one tap too, while programs that open every link in an
 * email to check it don't unsubscribe anyone.
 */
fun Route.unsubscribeRoutes(emails: EmailRepository) = rateLimitWrites {
    get("/unsubscribe/recipe-updates") {
        val token = call.request.queryParameters["token"].orEmpty()
        call.respondPage(
            "Unsubscribe",
            """
            <form method="post" action="?token=${token.escapeHTML()}">
            <p>Stop emails about recipe updates?</p>
            <button>Unsubscribe</button>
            </form>
            <script>document.forms[0].submit()</script>
            """.trimIndent(),
        )
    }
    post("/unsubscribe/recipe-updates") {
        if (emails.unsubscribeFromRecipeUpdates(call.request.queryParameters["token"].orEmpty())) {
            call.respondPage(
                "You’re unsubscribed",
                "<p>You won’t get emails about recipe updates any more. Notifications on your phone stay as they were.</p>" +
                    "<p>To get the emails again, turn them on in Recipe Catalog’s settings.</p>",
            )
        } else {
            call.respondPage(
                "This link doesn’t work",
                "<p>You can turn the emails off in Recipe Catalog’s settings.</p>",
                HttpStatusCode.NotFound,
            )
        }
    }
}

private suspend fun ApplicationCall.respondPage(title: String, body: String, status: HttpStatusCode = HttpStatusCode.OK) {
    // The address holds the token: keep it out of caches and other sites' logs.
    response.header(HttpHeaders.CacheControl, "no-store")
    response.header("Referrer-Policy", "no-referrer")
    response.header("X-Robots-Tag", "noindex")
    respondText(
        """
        |<!DOCTYPE html>
        |<html lang="en">
        |<head>
        |<meta charset="utf-8">
        |<meta name="viewport" content="width=device-width, initial-scale=1">
        |<meta name="color-scheme" content="light dark">
        |<title>$title - Recipe Catalog</title>
        |<style>body { font: 1.125rem/1.5 system-ui, sans-serif; max-width: 32rem; margin: 3rem auto; padding: 0 1rem }
        |button { font: inherit; padding: .75rem 1.5rem }</style>
        |</head>
        |<body>
        |<h1>$title</h1>
        |$body
        |</body>
        |</html>
        """.trimMargin(),
        ContentType.Text.Html,
        status,
    )
}
