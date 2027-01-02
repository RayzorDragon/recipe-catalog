package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.service.LinkedCopyResult
import io.github.rayzordragon.recipecatalog.service.RecipeRemovalService
import io.github.rayzordragon.recipecatalog.service.RecipeUpdateNotifier
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

/** What the signed-in user can do about recipes that are going away (RC-40). Goes inside [requireSignIn]. */
fun Route.removalRoutes(recipes: RecipeRepository, removals: RecipeRemovalService, notifier: RecipeUpdateNotifier) {
    get("/me/removal-notices") {
        call.respond(recipes.removalNotices(call.firebaseUser.uid))
    }
    // "Save a copy": the user's own copy of the recipe going away, linked from their recipe {id} in its place.
    post("/recipes/{id}/links/{linkedId}/copy") {
        val id = call.parameters["id"]!!
        if (!call.requireOwner(recipes, id)) return@post
        when (val result = removals.saveLinkedCopy(id, call.parameters["linkedId"]!!, call.firebaseUser.uid)) {
            is LinkedCopyResult.Done -> {
                if (result.changed) notifier.recipeEdited(id, result.recipe.title)
                call.respond(result.recipe.copy(canEdit = true))
            }
            is LinkedCopyResult.Invalid -> call.respondInvalid(result.errors)
            LinkedCopyResult.Missing -> call.respond(HttpStatusCode.NotFound)
            LinkedCopyResult.Busy -> call.respond(HttpStatusCode.ServiceUnavailable)
        }
    }
}
