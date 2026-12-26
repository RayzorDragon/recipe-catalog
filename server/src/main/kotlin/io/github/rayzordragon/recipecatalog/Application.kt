package io.github.rayzordragon.recipecatalog

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID

const val DEFAULT_PORT = 8080

fun main() {
    val port = portFrom(System.getenv("PORT"))
    val dataSource = openDatabase(DatabaseConfig.fromEnvironment())
    val recipes = PostgresRecipeRepository(dataSource)
    embeddedServer(Netty, port = port, host = "0.0.0.0") {
        monitor.subscribe(ApplicationStopped) { dataSource.close() }
        module(recipes, PostgresUserRepository(dataSource), RateLimitConfig.fromEnvironment(), FirebaseAuthConfig.fromEnvironment())
    }.start(wait = true)
}

/**
 * The port to listen on: the `PORT` environment variable if set (the NAS and
 * Cloud Run both set it this way), otherwise [DEFAULT_PORT].
 */
fun portFrom(value: String?): Int {
    if (value.isNullOrBlank()) return DEFAULT_PORT
    val port = value.trim().toIntOrNull()
    require(port != null && port in 1..65535) { "PORT must be a number from 1 to 65535, but was \"$value\"" }
    return port
}

fun Application.module(
    recipes: RecipeRepository,
    users: UserRepository,
    rateLimits: RateLimitConfig = RateLimitConfig(),
    auth: FirebaseAuthConfig = FirebaseAuthConfig(projectId = null),
) {
    install(ContentNegotiation) {
        json()
    }
    installRequestLogging()
    installErrorResponses()
    installRateLimits(rateLimits)
    installFirebaseAuth(auth)
    routing {
        get("/") {
            call.respondText("Hello, Ktor!")
        }
        get("/health") {
            call.respondText("OK")
        }
        route(API_V1_PATH) { apiRoutes(recipes, users, auth) }
        // The same routes without the version, for apps released before RC-111. The
        // request log shows whether any still call them; remove them once none do.
        apiRoutes(recipes, users, auth)
    }
}

/**
 * The API's routes: recipes and what the server keeps about the signed-in user.
 * `/health` isn't among them, so it stays unlimited: Docker's health check calls
 * it every few seconds.
 */
private fun Route.apiRoutes(recipes: RecipeRepository, users: UserRepository, auth: FirebaseAuthConfig) {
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
            val recipe = recipes.byId(id)
            if (recipe == null) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }
            // Reads are public; a valid token only adds canEdit for the owner (RC-46).
            val user = call.optionalFirebaseUser(auth)
            val canEdit = user != null && recipes.ownership(id)?.isOwnedBy(user) == true
            call.respond(recipe.copy(canEdit = canEdit))
        }
    }
    // Reads above need no sign-in. Writes (RC-45, RC-46, RC-54) go inside requireSignIn { }.
    // Their answers carry canEdit = true: only the owner gets this far.
    requireSignIn {
        post("/recipes") {
            // The server picks the id (RC-45): a new random UUID, whatever the app sent. A retry of a
            // save that was stored after all (RC-126) goes to the recipe it made.
            val ownerId = call.firebaseUser.uid
            val key = call.saveKey()
            val id = key?.let { recipes.createdId(ownerId, it) } ?: UUID.randomUUID().toString()
            val recipe = call.receiveValidRecipe()?.copy(id = id) ?: return@post
            val loop = findLinkLoop(recipe) { recipes.linksOf(it) }
            if (loop != null) {
                call.respondInvalid(listOf(loop))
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
            val recipe = call.receiveValidRecipe()?.copy(id = id) ?: return@put
            val loop = findLinkLoop(recipe) { recipes.linksOf(it) }
            if (loop != null) {
                call.respondInvalid(listOf(loop))
                return@put
            }
            when (recipes.update(recipe, call.saveKey())) {
                UpdateResult.Saved -> call.respond(checkNotNull(recipes.byId(id)).copy(canEdit = true))
                // Saved since the app read it: send what's stored now, so the app can reload or overwrite.
                UpdateResult.Stale -> call.respondConflict(checkNotNull(recipes.byId(id)).copy(canEdit = true))
                // Deleted between the owner check and the update.
                UpdateResult.Missing -> call.respond(HttpStatusCode.NotFound)
            }
        }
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
    }
}
