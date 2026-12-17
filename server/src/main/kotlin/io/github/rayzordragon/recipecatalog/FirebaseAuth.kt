package io.github.rayzordragon.recipecatalog

import com.auth0.jwk.JwkProvider
import com.auth0.jwk.JwkProviderBuilder
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import java.net.URI
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/** Name of the Ktor authentication provider for Firebase ID tokens. */
private const val FIREBASE = "firebase"

/** Google's public keys for Firebase ID tokens, rotated every few hours. */
private const val FIREBASE_KEYS_URL =
    "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"

/** Who sent a request, taken from a verified Firebase ID token. */
data class FirebaseUser(val uid: String)

/** The signed-in user. Only inside [requireSignIn], where a request without one never arrives. */
val ApplicationCall.firebaseUser: FirebaseUser
    get() = checkNotNull(principal<FirebaseUser>()) { "Only call firebaseUser inside requireSignIn" }

/**
 * How to check Firebase ID tokens.
 *
 * @param projectId the Firebase project the apps sign in to, from
 *   `FIREBASE_PROJECT_ID`. It isn't a secret: it is in every app build. When
 *   null, every route inside [requireSignIn] answers 401, and reads still work.
 * @param keys where the token signing keys come from; Google's, cached.
 */
class FirebaseAuthConfig(
    val projectId: String?,
    val keys: JwkProvider = googleKeys(),
) {
    /** The `iss` claim Firebase puts in this project's tokens. */
    val issuer: String? get() = projectId?.let { "https://securetoken.google.com/$it" }

    companion object {
        /** Reads `FIREBASE_PROJECT_ID`; unset or blank means sign-in is off. */
        fun fromEnvironment(env: (String) -> String? = System::getenv) =
            FirebaseAuthConfig(projectId = env("FIREBASE_PROJECT_ID")?.trim()?.ifEmpty { null })

        /**
         * Google's keys, cached for a day by key id (a token with a new key
         * id fetches again) and fetched at most ten times a minute, so a
         * flood of made-up key ids can't flood Google.
         */
        fun googleKeys(): JwkProvider = JwkProviderBuilder(URI(FIREBASE_KEYS_URL).toURL())
            .cached(10, 24, TimeUnit.HOURS)
            .rateLimited(10, 1, TimeUnit.MINUTES)
            .build()
    }
}

/**
 * Installs the check for `Authorization: Bearer <Firebase ID token>`. A token
 * passes only if Google's key for its `kid` signed it with RS256, it was
 * issued by and for [FirebaseAuthConfig.projectId], it hasn't expired (a
 * minute of clock leeway) and it names a user.
 */
fun Application.installFirebaseAuth(config: FirebaseAuthConfig) {
    val projectId = config.projectId
    if (projectId == null) {
        log.warn("FIREBASE_PROJECT_ID is not set: routes that need sign-in will answer 401")
    }
    install(Authentication) {
        jwt(FIREBASE) {
            if (projectId == null) {
                // No project to trust: a key nobody has, so no token verifies.
                verifier(JWT.require(Algorithm.HMAC256(SecureRandom().generateSeed(32))).build())
            } else {
                verifier(config.keys, config.issuer!!) {
                    withAudience(projectId)
                    acceptLeeway(60)
                }
            }
            validate { credential ->
                credential.subject?.takeIf { it.isNotBlank() }?.let(::FirebaseUser)
            }
            challenge { _, _ -> call.respond(HttpStatusCode.Unauthorized) }
        }
    }
}

/**
 * Routes inside need a valid Firebase ID token (401 otherwise), get the user
 * from [firebaseUser], and count against the [WRITES] limit per user. The add,
 * edit and delete routes (RC-45, RC-46, RC-54) go here.
 */
fun Route.requireSignIn(build: Route.() -> Unit): Route =
    authenticate(FIREBASE) { rateLimitWrites(build) }
