package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.data.RecipeOwnership
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond

/** Only the owner may change a recipe; nobody may change one without an owner. */
fun RecipeOwnership.isOwnedBy(user: FirebaseUser) = ownerId != null && ownerId == user.uid

/**
 * For routes inside [requireSignIn] that change recipe [id]: true if the
 * signed-in user owns it. Otherwise it has already answered, 404 if there's no
 * such recipe and 403 if someone else owns it or nobody does, and the route
 * should stop. The edit route (RC-46) starts with it; the delete route (RC-54) will too.
 */
suspend fun ApplicationCall.requireOwner(recipes: RecipeRepository, id: String): Boolean {
    val ownership = recipes.ownership(id)
    when {
        ownership == null -> respond(HttpStatusCode.NotFound)
        !ownership.isOwnedBy(firebaseUser) -> respond(HttpStatusCode.Forbidden)
        else -> return true
    }
    return false
}
