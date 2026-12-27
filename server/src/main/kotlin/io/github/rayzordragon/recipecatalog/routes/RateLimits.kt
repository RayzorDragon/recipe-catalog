package io.github.rayzordragon.recipecatalog.routes

import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.auth.principal
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.routing.Route
import kotlin.time.Duration.Companion.minutes

/** Limit for reading routes (`GET /recipes`), per client IP. */
val READS = RateLimitName("reads")

/**
 * Limit for routes that change data: per signed-in user inside [requireSignIn],
 * per client IP otherwise. `POST /recipes` and the later edit and delete
 * routes go inside [requireSignIn], which applies it.
 */
val WRITES = RateLimitName("writes")

/** Limit for loading photos (RC-29), per client IP: apart from [READS], since one screen of recipes loads many. */
val IMAGES = RateLimitName("images")

/**
 * How many requests one client may make a minute, and how to tell clients apart.
 * The limits are placeholders to tune once real traffic shows what's normal.
 *
 * Counts are kept in memory, so each server instance counts on its own and a
 * restart starts over. That keeps the server stateless: with several Cloud Run
 * instances a client gets up to that many times the limit, which is fine for
 * stopping floods.
 *
 * @param clientIpHeader the request header holding the client's address, set by
 *   the proxy in front of the server (`CF-Connecting-IP` behind the Cloudflare
 *   Tunnel). Behind a proxy every request comes from the proxy's own address,
 *   so without this all clients would share one limit. Only set it when the
 *   proxy is the only way in: a client that reaches the server directly can
 *   put any address in it. When null, or the header is missing, the
 *   connection's address is used.
 */
data class RateLimitConfig(
    val readsPerMinute: Int = 300,
    val writesPerMinute: Int = 60,
    val imagesPerMinute: Int = 1200,
    val clientIpHeader: String? = null,
) {
    companion object {
        /** Reads `CLIENT_IP_HEADER`; unset or blank means none. */
        fun fromEnvironment(env: (String) -> String? = System::getenv) =
            RateLimitConfig(clientIpHeader = env("CLIENT_IP_HEADER")?.trim()?.ifEmpty { null })
    }
}

/**
 * Installs the [READS], [IMAGES] and [WRITES] limits. A client over a limit gets
 * 429 Too Many Requests with a `Retry-After` header (seconds until it may
 * try again).
 */
fun Application.installRateLimits(config: RateLimitConfig) {
    install(RateLimit) {
        register(READS) {
            rateLimiter(limit = config.readsPerMinute, refillPeriod = 1.minutes)
            requestKey { call -> call.clientIp(config.clientIpHeader) }
        }
        register(IMAGES) {
            rateLimiter(limit = config.imagesPerMinute, refillPeriod = 1.minutes)
            requestKey { call -> call.clientIp(config.clientIpHeader) }
        }
        register(WRITES) {
            rateLimiter(limit = config.writesPerMinute, refillPeriod = 1.minutes)
            // A user keeps one budget across networks, and people sharing an
            // address (a household behind one router) don't share theirs.
            requestKey { call -> call.principal<FirebaseUser>()?.let { "user:${it.uid}" } ?: call.clientIp(config.clientIpHeader) }
        }
    }
}

/** Routes inside count against [READS]. */
fun Route.rateLimitReads(build: Route.() -> Unit): Route = rateLimit(READS, build)

/** Routes inside count against [IMAGES]. */
fun Route.rateLimitImages(build: Route.() -> Unit): Route = rateLimit(IMAGES, build)

/** Routes inside count against [WRITES]. */
fun Route.rateLimitWrites(build: Route.() -> Unit): Route = rateLimit(WRITES, build)

private fun ApplicationCall.clientIp(header: String?): String =
    header?.let { request.headers[it]?.trim()?.ifEmpty { null } } ?: request.origin.remoteAddress
