package io.github.rayzordragon.recipecatalog.routes

import com.auth0.jwk.JwkProvider
import com.auth0.jwk.JwkProviderBuilder
import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.interfaces.Payload
import io.ktor.http.auth.HttpAuthHeader
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.parseAuthorizationHeader
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import java.net.URI
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.TimeUnit

/** Name of the Ktor authentication provider for Firebase ID tokens. */
private const val FIREBASE = "firebase"

/** Google's public keys for Firebase ID tokens, rotated every few hours. */
private const val FIREBASE_KEYS_URL =
    "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"

/**
 * Who sent a request, taken from a verified Firebase ID token.
 *
 * @property email their sign-in's address, only when Firebase says it's
 *   verified. Personal: never log it or show it to others.
 */
data class FirebaseUser(val uid: String, val email: String? = null)

/** The user these claims name, or null if they don't. */
private fun Payload.toFirebaseUser(): FirebaseUser? {
    val uid = subject?.takeIf { it.isNotBlank() } ?: return null
    val verified = getClaim("email_verified").asBoolean() == true
    return FirebaseUser(uid, getClaim("email").asString()?.takeIf { verified && it.isNotBlank() })
}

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
 * @param acceptEmulatorTokens also accept the unsigned tokens of the local
 *   Firebase Auth Emulator (RC-122), for development and end-to-end tests.
 *   Anyone can make such a token, so this must never be on for the NAS or
 *   Cloud Run. Set by `FIREBASE_AUTH_EMULATOR_HOST`.
 */
class FirebaseAuthConfig(
    val projectId: String?,
    val keys: JwkProvider = googleKeys(),
    val acceptEmulatorTokens: Boolean = false,
) {
    /** The `iss` claim Firebase puts in this project's tokens. */
    val issuer: String? get() = projectId?.let { "https://securetoken.google.com/$it" }

    /**
     * The check for [token]: Google's key for its `kid`, RS256, issued by and
     * for [projectId], unexpired with a minute of leeway. Null when there's no
     * project or no such key, so the token can't pass. Both [installFirebaseAuth]
     * and [optionalFirebaseUser] use it, so they accept the same tokens.
     *
     * With [acceptEmulatorTokens], an unsigned token (`alg: none`, as the Auth
     * Emulator issues) gets the same checks except the signature.
     */
    fun verifierFor(token: String): JWTVerifier? {
        val projectId = projectId ?: return null
        val header = runCatching { JWT.decode(token) }.getOrNull() ?: return null
        val algorithm = if (header.algorithm == "none") {
            if (!acceptEmulatorTokens) return null
            Algorithm.none()
        } else {
            val keyId = header.keyId ?: return null
            val key = runCatching { keys.get(keyId).publicKey as RSAPublicKey }.getOrNull() ?: return null
            Algorithm.RSA256(key, null)
        }
        return JWT.require(algorithm)
            .withIssuer(issuer)
            .withAudience(projectId)
            .acceptLeeway(60)
            .build()
    }

    companion object {
        /**
         * Reads `FIREBASE_PROJECT_ID`; unset or blank means sign-in is off.
         * `FIREBASE_AUTH_EMULATOR_HOST` (the name Firebase's own tools use)
         * set to anything turns on [acceptEmulatorTokens].
         */
        fun fromEnvironment(env: (String) -> String? = System::getenv) = FirebaseAuthConfig(
            projectId = env("FIREBASE_PROJECT_ID")?.trim()?.ifEmpty { null },
            acceptEmulatorTokens = !env("FIREBASE_AUTH_EMULATOR_HOST").isNullOrBlank(),
        )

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
 * passes only if Google's key for its `kid` signed it with RS256 (or, with
 * [FirebaseAuthConfig.acceptEmulatorTokens], it is an emulator token), it was
 * issued by and for [FirebaseAuthConfig.projectId], it hasn't expired (a
 * minute of clock leeway) and it names a user.
 */
fun Application.installFirebaseAuth(config: FirebaseAuthConfig) {
    val projectId = config.projectId
    if (projectId == null) {
        log.warn("FIREBASE_PROJECT_ID is not set: routes that need sign-in will answer 401")
    }
    if (config.acceptEmulatorTokens) {
        log.warn(
            "FIREBASE_AUTH_EMULATOR_HOST is set: accepting UNSIGNED Auth Emulator tokens. " +
                "Anyone can sign in as anyone. Only for development and tests, never in production."
        )
    }
    install(Authentication) {
        jwt(FIREBASE) {
            verifier { header -> (header as? HttpAuthHeader.Single)?.blob?.let(config::verifierFor) }
            validate { credential ->
                credential.payload.toFirebaseUser()
            }
            challenge { _, _ -> call.respond(HttpStatusCode.Unauthorized) }
        }
    }
}

/**
 * The user a valid `Authorization: Bearer` token names, or null when there's
 * no token or it doesn't pass [FirebaseAuthConfig.verifierFor]. For public
 * reads that answer more to a signed-in user (`canEdit`, RC-46): a missing,
 * expired or bad token never fails the read, unlike [requireSignIn].
 */
fun ApplicationCall.optionalFirebaseUser(config: FirebaseAuthConfig): FirebaseUser? {
    val header = runCatching { request.parseAuthorizationHeader() }.getOrNull() as? HttpAuthHeader.Single
    if (header == null || !header.authScheme.equals("Bearer", ignoreCase = true)) return null
    val verified = runCatching { config.verifierFor(header.blob)?.verify(header.blob) }.getOrNull()
    return verified?.toFirebaseUser()
}

/**
 * Routes inside need a valid Firebase ID token (401 otherwise), get the user
 * from [firebaseUser], and count against the [WRITES] limit per user. The add,
 * edit and delete routes (RC-45, RC-46, RC-54) go here.
 */
fun Route.requireSignIn(build: Route.() -> Unit): Route =
    authenticate(FIREBASE) { rateLimitWrites(build) }
