package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.normalized
import io.github.rayzordragon.recipecatalog.validate
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive

/**
 * Reads a recipe from the request body and checks it with [validate], as
 * recipe [id], whatever id the body has.
 *
 * Returns the recipe if it's valid, as it will be stored ([normalized]):
 * duplicate equipment dropped and tags normalized. Otherwise responds 400 with
 * an [ApiError] naming each invalid field, and returns null.
 *
 * `POST /recipes` (RC-45) and `PUT /recipes/{id}` (RC-46) call this.
 */
suspend fun ApplicationCall.receiveValidRecipe(id: String): Recipe? {
    val recipe = receive<Recipe>().copy(id = id)
    val errors = recipe.validate()
    if (errors.isEmpty()) return recipe.normalized()
    respondInvalid(errors)
    return null
}
