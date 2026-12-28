package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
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
import kotlinx.serialization.json.Json
import kotlin.test.*

class RateLimitsTest {

    private val behindCloudflare = RateLimitConfig(clientIpHeader = "CF-Connecting-IP")

    /** The app with a stand-in write route, since the real ones arrive with sign-in. */
    private fun testApp(config: RateLimitConfig = behindCloudflare, block: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application {
                module(FakeRecipeRepository(sampleRecipes), FakeUserRepository(), FakeDeviceRepository(), config)
                routing {
                    rateLimitWrites {
                        post("/write") { call.respondText("saved") }
                    }
                }
            }
            block()
        }

    private suspend fun ApplicationTestBuilder.read(ip: String): HttpResponse =
        client.get("/api/v1/recipes") { header("CF-Connecting-IP", ip) }

    private suspend fun ApplicationTestBuilder.write(ip: String): HttpResponse =
        client.post("/write") { header("CF-Connecting-IP", ip) }

    @Test
    fun getRecipes_readsUpToTheLimit_allSucceed() = testApp {
        val statuses = (1..300).map { read("203.0.113.1").status }

        assertEquals(listOf(HttpStatusCode.OK), statuses.distinct())
    }

    @Test
    fun getRecipes_oneReadOverTheLimit_returnsTooManyRequests() = testApp {
        repeat(300) { read("203.0.113.1") }

        val response = read("203.0.113.1")

        assertEquals(HttpStatusCode.TooManyRequests, response.status)
    }

    @Test
    fun getRecipe_readsUsedUp_returnsTooManyRequests() = testApp {
        repeat(300) { read("203.0.113.1") }

        val response = client.get("/api/v1/recipes/${sampleRecipes[0].id}") { header("CF-Connecting-IP", "203.0.113.1") }

        assertEquals(HttpStatusCode.TooManyRequests, response.status)
    }

    @Test
    fun getRecipes_anotherClientOverItsLimit_stillSucceeds() = testApp {
        repeat(301) { read("203.0.113.1") }

        val response = read("203.0.113.2")

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun write_oneWriteOverTheLimit_returnsTooManyRequestsWithRetryAfterAndACode() = testApp {
        repeat(60) { assertEquals(HttpStatusCode.OK, write("203.0.113.1").status) }

        val response = write("203.0.113.1")

        assertEquals(HttpStatusCode.TooManyRequests, response.status)
        val retryAfter = assertNotNull(response.headers[HttpHeaders.RetryAfter]?.toIntOrNull(), "Retry-After in seconds")
        assertTrue(retryAfter in 1..60, "Retry-After was $retryAfter")
        assertEquals(ApiError(ApiErrorCode.TOO_MANY_REQUESTS), Json.decodeFromString<ApiError>(response.bodyAsText()))
    }

    @Test
    fun write_readsUsedUp_stillSucceeds() = testApp {
        repeat(301) { read("203.0.113.1") }

        val response = write("203.0.113.1")

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun getHealth_readsUsedUp_stillReturnsOk() = testApp(RateLimitConfig(readsPerMinute = 1)) {
        repeat(2) { client.get("/api/v1/recipes") }

        val response = client.get("/health")

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun getRecipes_noClientIpHeaderConfigured_ignoresTheHeader() = testApp(RateLimitConfig(readsPerMinute = 1)) {
        read("203.0.113.1")

        val response = read("203.0.113.2")

        assertEquals(HttpStatusCode.TooManyRequests, response.status)
    }

    @Test
    fun fromEnvironment_clientIpHeaderSet_usesIt() {
        val env = mapOf("CLIENT_IP_HEADER" to " CF-Connecting-IP ")

        val config = RateLimitConfig.fromEnvironment(env::get)

        assertEquals("CF-Connecting-IP", config.clientIpHeader)
    }

    @Test
    fun fromEnvironment_clientIpHeaderBlank_usesTheConnectionAddress() {
        val env = mapOf("CLIENT_IP_HEADER" to " ")

        val config = RateLimitConfig.fromEnvironment(env::get)

        assertNull(config.clientIpHeader)
    }
}
