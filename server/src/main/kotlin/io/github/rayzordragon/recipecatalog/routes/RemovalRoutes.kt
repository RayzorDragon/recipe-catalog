package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.data.RemovalResult
import io.github.rayzordragon.recipecatalog.service.LinkedCopyResult
import io.github.rayzordragon.recipecatalog.service.RecipeRemovalService
import io.github.rayzordragon.recipecatalog.service.RecipeUpdateNotifier
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post

/**
 * Deleting one's own recipe (RC-54), and what the signed-in user can do about
 * recipes that are going away (RC-40). Goes inside [requireSignIn].
 */
fun Route.removalRoutes(recipes: RecipeRepository, removals: RecipeRemovalService, notifier: RecipeUpdateNotifier) {
    // 204: it's gone. 200 with the recipe: other people's recipes use it, so it goes after its removalDate.
    // ?notice=true: the app promised that notice, so give it even if nobody uses the recipe any more.
    delete("/recipes/{id}") {
        val id = call.parameters["id"]!!
        if (!call.requireOwner(recipes, id)) return@delete
        when (removals.remove(id, alwaysNotice = call.request.queryParameters["notice"] == "true")) {
            is RemovalResult.Deleted -> call.respond(HttpStatusCode.NoContent)
            is RemovalResult.Pending -> call.respondOwnRecipe(recipes, id)
            // Deleted since the owner check.
            RemovalResult.Missing -> call.respond(HttpStatusCode.NotFound)
        }
    }
    // "Keep recipe": cancels the removal. Doing it again, or to a recipe that stays, changes nothing.
    delete("/recipes/{id}/removal") {
        val id = call.parameters["id"]!!
        if (!call.requireOwner(recipes, id)) return@delete
        if (recipes.keep(id)) call.respondOwnRecipe(recipes, id) else call.respond(HttpStatusCode.NotFound)
    }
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

/** Answers with the signed-in user's own recipe [id] as stored, or 404 if it was deleted just now. */
private suspend fun ApplicationCall.respondOwnRecipe(recipes: RecipeRepository, id: String) {
    val recipe = recipes.byId(id)
    if (recipe == null) respond(HttpStatusCode.NotFound) else respond(recipe.copy(canEdit = true))
}
