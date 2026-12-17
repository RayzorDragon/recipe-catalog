package io.github.rayzordragon.recipecatalog

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond

/** Who owns a recipe that exists; [ownerId] is null for recipes from before sign-in. */
data class RecipeOwnership(val ownerId: String?) {
    /** Only the owner may change a recipe; nobody may change one without an owner. */
    fun isOwnedBy(user: FirebaseUser) = ownerId != null && ownerId == user.uid
}

/**
 * For routes inside [requireSignIn] that change recipe [id]: true if the
 * signed-in user owns it. Otherwise it has already answered, 404 if there's no
 * such recipe and 403 if someone else owns it or nobody does, and the route
 * should stop. The edit and delete routes (RC-46, RC-54) start with it.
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
