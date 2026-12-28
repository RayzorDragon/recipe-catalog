package io.github.rayzordragon.recipecatalog.routes

import com.auth0.jwt.algorithms.Algorithm
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.data.sampleRecipes
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import kotlin.test.*

class FirebaseAuthTest {

    private val keys = FakeFirebaseKeys()
    private val signInOn = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)
    private val emulatorOn = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys, acceptEmulatorTokens = true)

    /** The app with stand-in guarded routes, since the real writes arrive with RC-45, RC-46 and RC-54. */
    private fun testApp(
        auth: FirebaseAuthConfig = signInOn,
        rateLimits: RateLimitConfig = RateLimitConfig(),
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application {
            module(FakeRecipeRepository(sampleRecipes), FakeUserRepository(), FakeDeviceRepository(), rateLimits, auth)
            routing {
                requireSignIn {
                    post("/guarded") { call.respondText("saved by ${call.firebaseUser.uid}") }
                    put("/guarded") { call.respondText("updated") }
                    delete("/guarded") { call.respondText("deleted") }
                }
            }
        }
        block()
    }

    private suspend fun ApplicationTestBuilder.post(token: String?): HttpResponse =
        client.post("/guarded") { if (token != null) bearerAuth(token) }

    @Test
    fun getRecipes_noToken_returnsOk() = testApp {
        val response = client.get("/api/v1/recipes")

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun getRecipe_noToken_returnsOk() = testApp {
        val response = client.get("/api/v1/recipes/${sampleRecipes.first().id}")

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun guardedPost_noToken_returnsUnauthorized() = testApp {
        val response = post(token = null)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPut_noToken_returnsUnauthorized() = testApp {
        val response = client.put("/guarded")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedDelete_noToken_returnsUnauthorized() = testApp {
        val response = client.delete("/guarded")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_malformedToken_returnsUnauthorized() = testApp {
        val response = post(token = "not-a-jwt")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_expiredToken_returnsUnauthorized() = testApp {
        val response = post(keys.token(expiresAt = Instant.now().minusSeconds(300)))

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_validToken_letsThroughWithUid() = testApp {
        val response = post(keys.token(uid = "ada"))

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("saved by ada", response.bodyAsText())
    }

    @Test
    fun guardedPut_validToken_letsThrough() = testApp {
        val response = client.put("/guarded") { bearerAuth(keys.token()) }

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun guardedDelete_validToken_letsThrough() = testApp {
        val response = client.delete("/guarded") { bearerAuth(keys.token()) }

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun guardedPost_tokenFromAnotherProject_returnsUnauthorized() = testApp {
        val response = post(keys.token(projectId = "someone-elses-project"))

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_wrongIssuerRightAudience_returnsUnauthorized() = testApp {
        val response = post(keys.token(issuer = "https://securetoken.google.com/someone-elses-project"))

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_signedByAnotherKey_returnsUnauthorized() = testApp {
        val other = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val forged = keys.token(signWith = Algorithm.RSA256(other.public as RSAPublicKey, other.private as RSAPrivateKey))

        val response = post(forged)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_unknownKeyId_returnsUnauthorized() = testApp {
        val response = post(keys.token(keyId = "retired-key"))

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_symmetricallySignedToken_returnsUnauthorized() = testApp {
        val response = post(keys.token(signWith = Algorithm.HMAC256("guessable")))

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_tokenWithoutUser_returnsUnauthorized() = testApp {
        val response = post(keys.token(uid = null))

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_noProjectConfigured_returnsUnauthorized() = testApp(auth = FirebaseAuthConfig(projectId = null, keys)) {
        val response = post(keys.token())

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun getRecipes_noProjectConfigured_returnsOk() = testApp(auth = FirebaseAuthConfig(projectId = null, keys)) {
        val response = client.get("/api/v1/recipes")

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun guardedPost_oneUserOverWriteLimit_otherUserOnSameAddressStillSucceeds() =
        testApp(rateLimits = RateLimitConfig(writesPerMinute = 1)) {
            post(keys.token(uid = "ada"))
            assertEquals(HttpStatusCode.TooManyRequests, post(keys.token(uid = "ada")).status)

            val response = post(keys.token(uid = "grace"))

            assertEquals(HttpStatusCode.OK, response.status)
        }

    @Test
    fun guardedPost_emulatorTokenWithEmulatorOff_returnsUnauthorized() = testApp {
        val response = post(token = keys.emulatorToken())

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_emulatorTokenWithEmulatorOn_letsThroughWithUid() = testApp(auth = emulatorOn) {
        val response = post(token = keys.emulatorToken(uid = "test-cook-2"))

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("saved by test-cook-2", response.bodyAsText())
    }

    @Test
    fun guardedPost_emulatorTokenFromAnotherProject_returnsUnauthorized() = testApp(auth = emulatorOn) {
        val response = post(token = keys.emulatorToken(projectId = "someone-elses-project"))

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun guardedPost_signedTokenWithEmulatorOn_stillLetsThrough() = testApp(auth = emulatorOn) {
        val response = post(token = keys.token(uid = "user-7"))

        assertEquals("saved by user-7", response.bodyAsText())
    }

    @Test
    fun fromEnvironment_emulatorHostSet_acceptsEmulatorTokens() {
        val env = mapOf("FIREBASE_PROJECT_ID" to "my-project", "FIREBASE_AUTH_EMULATOR_HOST" to "127.0.0.1:9099")

        val config = FirebaseAuthConfig.fromEnvironment(env::get)

        assertTrue(config.acceptEmulatorTokens)
    }

    @Test
    fun fromEnvironment_emulatorHostUnset_rejectsEmulatorTokens() {
        val env = mapOf("FIREBASE_PROJECT_ID" to "my-project")

        val config = FirebaseAuthConfig.fromEnvironment(env::get)

        assertFalse(config.acceptEmulatorTokens)
    }

    @Test
    fun fromEnvironment_projectIdSet_usesItForIssuer() {
        val env = mapOf("FIREBASE_PROJECT_ID" to " my-project ")

        val config = FirebaseAuthConfig.fromEnvironment(env::get)

        assertEquals("my-project", config.projectId)
        assertEquals("https://securetoken.google.com/my-project", config.issuer)
    }

    @Test
    fun fromEnvironment_projectIdBlank_turnsSignInOff() {
        val env = mapOf("FIREBASE_PROJECT_ID" to "  ")

        val config = FirebaseAuthConfig.fromEnvironment(env::get)

        assertNull(config.projectId)
    }
}
