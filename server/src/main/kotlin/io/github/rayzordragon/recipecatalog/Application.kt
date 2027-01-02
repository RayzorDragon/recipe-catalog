package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.data.AiUsageRepository
import io.github.rayzordragon.recipecatalog.data.DatabaseConfig
import io.github.rayzordragon.recipecatalog.data.DeviceRepository
import io.github.rayzordragon.recipecatalog.data.EmailRepository
import io.github.rayzordragon.recipecatalog.data.FolderImageStore
import io.github.rayzordragon.recipecatalog.data.ImageStore
import io.github.rayzordragon.recipecatalog.data.PostgresAiUsageRepository
import io.github.rayzordragon.recipecatalog.data.PostgresDeviceRepository
import io.github.rayzordragon.recipecatalog.data.PostgresEmailRepository
import io.github.rayzordragon.recipecatalog.data.PostgresRecipeRepository
import io.github.rayzordragon.recipecatalog.data.PostgresUserRepository
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.data.UserRepository
import io.github.rayzordragon.recipecatalog.data.openDatabase
import io.github.rayzordragon.recipecatalog.routes.AppLinksConfig
import io.github.rayzordragon.recipecatalog.routes.FirebaseAuthConfig
import io.github.rayzordragon.recipecatalog.routes.RateLimitConfig
import io.github.rayzordragon.recipecatalog.routes.appLinkRoutes
import io.github.rayzordragon.recipecatalog.routes.installErrorResponses
import io.github.rayzordragon.recipecatalog.routes.installFirebaseAuth
import io.github.rayzordragon.recipecatalog.routes.installHttpsOnly
import io.github.rayzordragon.recipecatalog.routes.installRateLimits
import io.github.rayzordragon.recipecatalog.routes.installRequestLogging
import io.github.rayzordragon.recipecatalog.routes.serverRoutes
import io.github.rayzordragon.recipecatalog.routes.sharedRecipeRoute
import io.github.rayzordragon.recipecatalog.routes.unsubscribeRoutes
import io.github.rayzordragon.recipecatalog.service.AiBudget
import io.github.rayzordragon.recipecatalog.service.AiBudgetConfig
import io.github.rayzordragon.recipecatalog.service.ClaudeRecipeTranslator
import io.github.rayzordragon.recipecatalog.service.EmailConfig
import io.github.rayzordragon.recipecatalog.service.EmailOutbox
import io.github.rayzordragon.recipecatalog.service.FcmPushSender
import io.github.rayzordragon.recipecatalog.service.PushSender
import io.github.rayzordragon.recipecatalog.service.RecipeRemovalService
import io.github.rayzordragon.recipecatalog.service.RecipeTranslationService
import io.github.rayzordragon.recipecatalog.service.RecipeTranslator
import io.github.rayzordragon.recipecatalog.service.RecipeUpdateNotifier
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
            PostgresDeviceRepository(dataSource),
            RateLimitConfig.fromEnvironment(),
            FirebaseAuthConfig.fromEnvironment(),
            FolderImageStore.fromEnvironment(),
            FcmPushSender.fromEnvironment(),
            PostgresEmailRepository(dataSource),
            EmailConfig.fromEnvironment(),
            ClaudeRecipeTranslator.fromEnvironment(),
            PostgresAiUsageRepository(dataSource),
            AiBudgetConfig.fromEnvironment(),
            AppLinksConfig.fromEnvironment(),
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
    devices: DeviceRepository,
    rateLimits: RateLimitConfig = RateLimitConfig(),
    auth: FirebaseAuthConfig = FirebaseAuthConfig(projectId = null),
    images: ImageStore? = null,
    push: PushSender? = null,
    emails: EmailRepository? = null,
    emailConfig: EmailConfig? = null,
    translator: RecipeTranslator? = null,
    aiUsage: AiUsageRepository? = null,
    aiBudget: AiBudgetConfig = AiBudgetConfig(),
    appLinks: AppLinksConfig = AppLinksConfig(),
) {
    install(ContentNegotiation) {
        json()
    }
    installRequestLogging()
    installHttpsOnly()
    installErrorResponses()
    installRateLimits(rateLimits)
    installFirebaseAuth(auth)
    // The application's scope: sending outlives the request, and stops with the server.
    val outbox = if (emails != null && emailConfig != null) EmailOutbox(emails, emailConfig).also { it.start(this) } else null
    val notifier = RecipeUpdateNotifier(devices, push, outbox, scope = this)
    val removals = RecipeRemovalService(recipes, images, notifier).also { it.start(this) }
    val budget = aiUsage?.let { AiBudget(it, aiBudget, emailConfig?.sender, scope = this) }
    val translations = RecipeTranslationService(recipes, translator, budget, scope = this)
    routing {
        serverRoutes(recipes, users, devices, images, auth, notifier, emails.takeIf { outbox != null }, translations, removals)
        sharedRecipeRoute(recipes)
        appLinkRoutes(appLinks)
        // Also while emails are off: links in the ones already sent keep working.
        if (emails != null) unsubscribeRoutes(emails)
    }
}
