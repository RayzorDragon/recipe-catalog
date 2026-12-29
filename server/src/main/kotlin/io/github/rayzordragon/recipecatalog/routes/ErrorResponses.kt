package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.Recipe
import io.ktor.http.HttpStatusCode
import io.ktor.server.http.content.HttpStatusCodeContent
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond

/**
 * Gives the errors Ktor answers by itself an [ApiError] body, so the app has a
 * code to translate (RC-68): 400 for a body that can't be read, and 429 from
 * the rate limits, which keeps its `Retry-After` header.
 */
fun Application.installErrorResponses() {
    install(StatusPages) {
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError(ApiErrorCode.INVALID_REQUEST))
        }
        status(HttpStatusCode.TooManyRequests) { status ->
            // A route's own 429 already says which limit it was.
            if (content is HttpStatusCodeContent) call.respond(status, ApiError(ApiErrorCode.TOO_MANY_REQUESTS))
        }
    }
}

/** Answers 400, naming each invalid field in [errors]. */
suspend fun ApplicationCall.respondInvalid(errors: List<FieldError>) =
    respond(HttpStatusCode.BadRequest, ApiError(ApiErrorCode.INVALID_RECIPE, errors = errors))

/** Answers 409 with the recipe as it's stored now, so the app can load it or save over it. */
suspend fun ApplicationCall.respondConflict(current: Recipe) =
    respond(HttpStatusCode.Conflict, ApiError(ApiErrorCode.EDIT_CONFLICT, current = current))
