package io.github.rayzordragon.recipecatalog

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond

/**
 * Reads a recipe from the request body and checks it with [validate].
 *
 * Returns the recipe if it's valid, as it will be stored ([normalized]):
 * duplicate equipment dropped and tags normalized. Otherwise responds 400 with
 * [ValidationErrors] naming each invalid field, and returns null.
 *
 * There's no write route yet: creating and editing recipes needs sign-in
 * first (RC-35, RC-45). Those routes call this.
 */
suspend fun ApplicationCall.receiveValidRecipe(): Recipe? {
    val recipe = receive<Recipe>()
    val errors = recipe.validate()
    if (errors.isEmpty()) return recipe.normalized()
    respond(HttpStatusCode.BadRequest, ValidationErrors(errors))
    return null
}
