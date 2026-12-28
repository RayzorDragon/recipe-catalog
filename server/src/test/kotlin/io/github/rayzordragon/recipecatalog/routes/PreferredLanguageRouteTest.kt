package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.HttpClient
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** `PUT /me/preferred-language` (RC-73). */
class PreferredLanguageRouteTest {

    private val keys = FakeFirebaseKeys()
    private val users = FakeUserRepository()

    private fun testApp(block: suspend (HttpClient) -> Unit) = testApplication {
        application { module(FakeRecipeRepository(), users, FakeDeviceRepository(), auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)) }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun HttpClient.putLanguage(body: String, token: String? = keys.token(uid = "ada")): HttpResponse =
        put("/api/v1/me/preferred-language") {
            if (token != null) bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private fun languageOf(uid: String) = runBlocking { users.preferredLanguage(uid) }

    @Test
    fun putPreferredLanguage_signedIn_storesItForThatUserOnly() = testApp { client ->
        val response = client.putLanguage("""{"preferredLanguage":"es-PR"}""")

        assertEquals(HttpStatusCode.NoContent, response.status)
        assertEquals("es-PR", languageOf("ada"))
        assertNull(languageOf("grace"))
    }

    @Test
    fun putPreferredLanguage_alreadySet_replacesIt() = testApp { client ->
        client.putLanguage("""{"preferredLanguage":"es"}""")

        client.putLanguage("""{"preferredLanguage":"fil"}""")

        assertEquals("fil", languageOf("ada"))
    }

    @Test
    fun putPreferredLanguage_signedOut_returns401() = testApp { client ->
        val response = client.putLanguage("""{"preferredLanguage":"es"}""", token = null)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun putPreferredLanguage_notALanguageTag_returns400NamingTheField() = testApp { client ->
        val response = client.putLanguage("""{"preferredLanguage":"Spanish"}""")

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val error = response.body<ApiError>()
        assertEquals("INVALID_REQUEST", error.code)
        assertEquals(listOf("preferredLanguage" to "INVALID_LANGUAGE"), error.errors.map { it.field to it.code })
        assertNull(languageOf("ada"))
    }

    @Test
    fun putPreferredLanguage_noLanguageInTheBody_returns400() = testApp { client ->
        val response = client.putLanguage("{}")

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals("INVALID_REQUEST", response.body<ApiError>().code)
    }
}
