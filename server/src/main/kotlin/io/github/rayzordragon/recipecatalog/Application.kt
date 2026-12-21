package io.github.rayzordragon.recipecatalog

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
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
        module(recipes, RateLimitConfig.fromEnvironment(), FirebaseAuthConfig.fromEnvironment())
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
    rateLimits: RateLimitConfig = RateLimitConfig(),
    auth: FirebaseAuthConfig = FirebaseAuthConfig(projectId = null),
) {
    install(ContentNegotiation) {
        json()
    }
    installRequestLogging()
    installRateLimits(rateLimits)
    installFirebaseAuth(auth)
    routing {
        get("/") {
            call.respondText("Hello, Ktor!")
        }
        get("/health") {
            call.respondText("OK")
        }
        // /health stays unlimited: Docker's health check calls it every few seconds.
        rateLimitReads {
            get("/recipes") {
                // ?tag= filters by one tag, matched like stored tags ("Dessert " finds "dessert").
                // A missing or blank tag lists everything.
                val tag = call.request.queryParameters["tag"]?.let(::normalizeTag)?.ifEmpty { null }
                call.respond(recipes.all(tag))
            }
            get("/recipes/{id}") {
                // The route only matches with an id, so the parameter is always there.
                val recipe = recipes.byId(call.parameters["id"]!!)
                if (recipe == null) call.respond(HttpStatusCode.NotFound) else call.respond(recipe)
            }
        }
        // Reads above need no sign-in. Writes (RC-45, RC-46, RC-54) go inside requireSignIn { }.
        requireSignIn {
            post("/recipes") {
                // The server picks the id (RC-45): a new random UUID, whatever the app sent.
                val recipe = call.receiveValidRecipe()?.copy(id = UUID.randomUUID().toString()) ?: return@post
                val loop = findLinkLoop(recipe) { recipes.linksOf(it) }
                if (loop != null) {
                    call.respond(HttpStatusCode.BadRequest, ValidationErrors(listOf(loop)))
                    return@post
                }
                recipes.save(recipe, ownerId = call.firebaseUser.uid)
                call.respond(HttpStatusCode.Created, checkNotNull(recipes.byId(recipe.id)))
            }
        }

    }
}
