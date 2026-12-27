package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.data.DatabaseConfig
import io.github.rayzordragon.recipecatalog.data.FolderImageStore
import io.github.rayzordragon.recipecatalog.data.ImageStore
import io.github.rayzordragon.recipecatalog.data.PostgresRecipeRepository
import io.github.rayzordragon.recipecatalog.data.PostgresUserRepository
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.data.UserRepository
import io.github.rayzordragon.recipecatalog.data.openDatabase
import io.github.rayzordragon.recipecatalog.routes.FirebaseAuthConfig
import io.github.rayzordragon.recipecatalog.routes.RateLimitConfig
import io.github.rayzordragon.recipecatalog.routes.installErrorResponses
import io.github.rayzordragon.recipecatalog.routes.installFirebaseAuth
import io.github.rayzordragon.recipecatalog.routes.installRateLimits
import io.github.rayzordragon.recipecatalog.routes.installRequestLogging
import io.github.rayzordragon.recipecatalog.routes.serverRoutes
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.routing.*

const val DEFAULT_PORT = 8080

fun main() {
    val port = portFrom(System.getenv("PORT"))
    val dataSource = openDatabase(DatabaseConfig.fromEnvironment())
    val recipes = PostgresRecipeRepository(dataSource)
    embeddedServer(Netty, port = port, host = "0.0.0.0") {
        monitor.subscribe(ApplicationStopped) { dataSource.close() }
        module(
            recipes,
            PostgresUserRepository(dataSource),
            RateLimitConfig.fromEnvironment(),
            FirebaseAuthConfig.fromEnvironment(),
            FolderImageStore.fromEnvironment(),
        )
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
    images: ImageStore? = null,
) {
    install(ContentNegotiation) {
        json()
    }
    installRequestLogging()
    installErrorResponses()
    installRateLimits(rateLimits)
    installFirebaseAuth(auth)
    routing { serverRoutes(recipes, users, images, auth) }
}
