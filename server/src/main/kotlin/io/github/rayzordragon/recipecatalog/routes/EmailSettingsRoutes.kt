package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
import io.github.rayzordragon.recipecatalog.EmailSettings
import io.github.rayzordragon.recipecatalog.data.EmailRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.put

/**
 * Which emails the signed-in user gets (RC-42). Only on a server that can send
 * them: a 404 tells the app not to offer any. Goes inside [requireSignIn].
 */
fun Route.emailSettingsRoutes(emails: EmailRepository) {
    get("/me/email-settings") {
        val user = call.firebaseUser
        val on = emails.recipeUpdates(user.uid)
        // Their sign-in's address may have changed since they turned emails on.
        if (on && user.email != null) emails.updateAddress(user.uid, user.email)
        call.respond(EmailSettings(on, user.email))
    }
    put("/me/email-settings") {
        val user = call.firebaseUser
        val on = call.receive<EmailSettings>().recipeUpdates
        when {
            !on -> emails.turnOffRecipeUpdates(user.uid)
            // The app doesn't offer it without an address.
            user.email == null -> {
                call.respond(HttpStatusCode.BadRequest, ApiError(ApiErrorCode.INVALID_REQUEST))
                return@put
            }
            else -> emails.turnOnRecipeUpdates(user.uid, user.email)
        }
        call.respond(EmailSettings(on, user.email))
    }
}
