package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.API_V1_PATH
import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
import io.github.rayzordragon.recipecatalog.DeviceRegistration
import io.github.rayzordragon.recipecatalog.DisplayName
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.INVALID_LANGUAGE_MESSAGE
import io.github.rayzordragon.recipecatalog.PreferredLanguage
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DeviceRepository
import io.github.rayzordragon.recipecatalog.data.EmailRepository
import io.github.rayzordragon.recipecatalog.data.ImageStore
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.data.UpdateResult
import io.github.rayzordragon.recipecatalog.data.UserRepository
import io.github.rayzordragon.recipecatalog.data.findLinkLoop
import io.github.rayzordragon.recipecatalog.data.findMissingVersions
import io.github.rayzordragon.recipecatalog.data.linksOf
import io.github.rayzordragon.recipecatalog.displayNameError
import io.github.rayzordragon.recipecatalog.displayNameMessage
import io.github.rayzordragon.recipecatalog.isDeviceToken
import io.github.rayzordragon.recipecatalog.isLanguageTag
import io.github.rayzordragon.recipecatalog.normalizeDisplayName
import io.github.rayzordragon.recipecatalog.normalizeTag
import io.github.rayzordragon.recipecatalog.service.RecipeTranslationService
import io.github.rayzordragon.recipecatalog.service.RecipeUpdateNotifier
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID

/** Everything the server answers: the API ([apiRoutes]), `/` and `/health`. */
fun Route.serverRoutes(
    recipes: RecipeRepository,
    users: UserRepository,
    devices: DeviceRepository,
    images: ImageStore?,
    auth: FirebaseAuthConfig,
    notifier: RecipeUpdateNotifier,
    emails: EmailRepository?,
    translations: RecipeTranslationService,
) {
    get("/") {
        call.respondText("Hello, Ktor!")
    }
    get("/health") {
        call.respondText("OK")
    }
    route(API_V1_PATH) { apiRoutes(recipes, users, devices, images, auth, notifier, emails, translations) }
    // The same routes without the version, for apps released before RC-111. The
    // request log shows whether any still call them; remove them once none do.
    apiRoutes(recipes, users, devices, images, auth, notifier, emails, translations)
}

/**
 * The API's routes: recipes and what the server keeps about the signed-in user.
 * `/health` isn't among them, so it stays unlimited: Docker's health check calls
 * it every few seconds.
 */
private fun Route.apiRoutes(
    recipes: RecipeRepository,
    users: UserRepository,
    devices: DeviceRepository,
    images: ImageStore?,
    auth: FirebaseAuthConfig,
    notifier: RecipeUpdateNotifier,
    emails: EmailRepository?,
    translations: RecipeTranslationService,
) {
    rateLimitImages { imageRoutes(images) }
    rateLimitReads {
        get("/recipes") {
            // ?tag= filters by one tag, matched like stored tags ("Dessert " finds "dessert").
            // A missing or blank tag lists everything.
            val tag = call.request.queryParameters["tag"]?.let(::normalizeTag)?.ifEmpty { null }
            // ?label= filters by one dietary label's code (RC-31); one that doesn't exist matches nothing.
            val label = call.request.queryParameters["label"]?.trim()?.lowercase()?.ifEmpty { null }
            call.respond(recipes.all(tag, label))
        }
        get("/recipes/{id}") {
            // The route only matches with an id, so the parameter is always there.
            val id = call.parameters["id"]!!
            // ?version= reads that version, older or not (RC-120); without it, the latest.
            val versionText = call.request.queryParameters["version"]
            val version = versionText?.toIntOrNull()
            if (versionText != null && version == null) {
                call.respond(HttpStatusCode.BadRequest, ApiError(ApiErrorCode.INVALID_REQUEST))
                return@get
            }
            val recipe = recipes.byId(id, version)
            if (recipe == null) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }
            // Reads are public; a valid token only adds canEdit for the owner (RC-46).
            val user = call.optionalFirebaseUser(auth)
            // An older version can't be changed, or translated: translations are of the latest.
            val latest = recipe.newerVersion == null
            val canEdit = latest && user != null && recipes.ownership(id)?.isOwnedBy(user) == true
            call.respond(
                recipe.copy(
                    canEdit = canEdit,
                    canTranslate = latest && translations.canTranslate(recipe),
                    olderVersions = if (canEdit) recipes.olderVersions(id) else emptyList(),
                ),
            )
        }
        storedTranslationRoute(translations)
    }
    // Reads above need no sign-in. Writes (RC-45, RC-46, RC-54) go inside requireSignIn { }.
    // Answers to recipe saves carry canEdit = true: only the owner gets this far.
    requireSignIn {
        post("/recipes") {
            // The server picks the id (RC-45): a new random UUID, whatever the app sent. A retry of a
            // save that was stored after all (RC-126) goes to the recipe it made.
            val ownerId = call.firebaseUser.uid
            val key = call.saveKey()
            val id = key?.let { recipes.createdId(ownerId, it) } ?: UUID.randomUUID().toString()
            val recipe = call.receiveValidRecipe(id) ?: return@post
            val linkErrors = recipes.linkErrors(recipe)
            if (linkErrors.isNotEmpty()) {
                call.respondInvalid(linkErrors)
                return@post
            }
            val result = recipes.create(recipe, ownerId, key)
            val stored = checkNotNull(recipes.byId(result.id)).copy(canEdit = true)
            // Stale: the retry's recipe has been edited since, from another form.
            if (result.stale) call.respondConflict(stored) else call.respond(HttpStatusCode.Created, stored)
        }
        put("/recipes/{id}") {
            // RC-46: the owner replaces the whole recipe, sending the version they started from.
            val id = call.parameters["id"]!!
            if (!call.requireOwner(recipes, id)) return@put
            val recipe = call.receiveValidRecipe(id) ?: return@put
            val linkErrors = recipes.linkErrors(recipe)
            if (linkErrors.isNotEmpty()) {
                call.respondInvalid(linkErrors)
                return@put
            }
            when (recipes.update(recipe, call.saveKey())) {
                UpdateResult.Saved -> {
                    val stored = checkNotNull(recipes.byId(id)).copy(canEdit = true)
                    notifier.recipeEdited(id, stored.title)
                    call.respond(stored)
                }
                // Saved since the app read it: send what's stored now, so the app can reload or overwrite.
                UpdateResult.Stale -> call.respondConflict(checkNotNull(recipes.byId(id)).copy(canEdit = true))
                // Deleted between the owner check and the update.
                UpdateResult.Missing -> call.respond(HttpStatusCode.NotFound)
            }
        }
        post("/recipes/{id}/copy") {
            // RC-43: the signed-in user's own copy of any recipe, as it is now, crediting the original.
            // Like POST /recipes, a retry with the same key gets the copy the first try made (RC-126).
            val copyId = recipes.copy(call.parameters["id"]!!, call.firebaseUser.uid, call.saveKey())
            if (copyId == null) {
                call.respond(HttpStatusCode.NotFound)
                return@post
            }
            call.respond(HttpStatusCode.Created, checkNotNull(recipes.byId(copyId)).copy(canEdit = true))
        }
        translateRoute(translations)
        imageUploadRoute(recipes, images)
        imageArrangementRoute(recipes, images)
        put("/me/preferred-language") {
            // RC-73: the app sends its language when the user sets or changes it.
            val language = call.receive<PreferredLanguage>().preferredLanguage
            if (!isLanguageTag(language)) {
                val error = FieldError("preferredLanguage", FieldErrorCode.INVALID_LANGUAGE, INVALID_LANGUAGE_MESSAGE)
                call.respond(HttpStatusCode.BadRequest, ApiError(ApiErrorCode.INVALID_REQUEST, errors = listOf(error)))
                return@put
            }
            users.savePreferredLanguage(call.firebaseUser.uid, language)
            call.respond(HttpStatusCode.NoContent)
        }
        // RC-129: the name others see on the signed-in user's recipes. Only the token says whose it is.
        get("/me/display-name") {
            call.respond(DisplayName(users.displayName(call.firebaseUser.uid)))
        }
        put("/me/display-name") {
            val name = call.receive<DisplayName>().displayName.orEmpty()
            val problem = displayNameError(name)
            if (problem != null) {
                val error = FieldError("displayName", problem, displayNameMessage(problem))
                call.respond(HttpStatusCode.BadRequest, ApiError(ApiErrorCode.INVALID_REQUEST, errors = listOf(error)))
                return@put
            }
            val stored = normalizeDisplayName(name)
            users.saveDisplayName(call.firebaseUser.uid, stored)
            call.respond(DisplayName(stored))
        }
        delete("/me/display-name") {
            users.saveDisplayName(call.firebaseUser.uid, null)
            call.respond(HttpStatusCode.NoContent)
        }
        if (emails != null) emailSettingsRoutes(emails)
        put("/me/device") {
            // RC-41: this phone wants the signed-in user's notifications.
            val token = call.receive<DeviceRegistration>().token
            if (!isDeviceToken(token)) {
                call.respond(HttpStatusCode.BadRequest, ApiError(ApiErrorCode.INVALID_REQUEST))
                return@put
            }
            devices.register(call.firebaseUser.uid, token)
            call.respond(HttpStatusCode.NoContent)
        }
    }
    rateLimitWrites {
        // Needs no sign-in: the app calls it after signing out, and again later if it was offline then.
        // Knowing the token is proof enough, and the answer doesn't say whether it was registered.
        post("/devices/unregister") {
            devices.unregister(call.receive<DeviceRegistration>().token)
            call.respond(HttpStatusCode.NoContent)
        }
    }
}

/** What's wrong with the recipes that [recipe]'s ingredients link to: a missing version (RC-120) or a loop (RC-45). */
private suspend fun RecipeRepository.linkErrors(recipe: Recipe): List<FieldError> =
    findMissingVersions(recipe) { byId(it.recipeId, it.version) != null }
        .ifEmpty { listOfNotNull(findLinkLoop(recipe) { linksOf(it) }) }
