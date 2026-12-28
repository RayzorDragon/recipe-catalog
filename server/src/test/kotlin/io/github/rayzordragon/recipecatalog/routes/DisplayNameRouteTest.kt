package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.DisplayName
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

/** `/me/display-name` (RC-129). */
class DisplayNameRouteTest {

    private val keys = FakeFirebaseKeys()
    private val users = FakeUserRepository()

    private fun testApp(block: suspend (HttpClient) -> Unit) = testApplication {
        application { module(FakeRecipeRepository(), users, FakeDeviceRepository(), auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys)) }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun HttpClient.putName(name: String, token: String? = keys.token(uid = "ada")): HttpResponse =
        put(PATH) {
            if (token != null) bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(DisplayName(name))
        }

    private fun nameOf(uid: String) = runBlocking { users.displayName(uid) }

    @Test
    fun getDisplayName_neverSet_returnsNone() = testApp { client ->
        val response = client.get(PATH) { bearerAuth(keys.token(uid = "ada")) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(DisplayName(null), response.body<DisplayName>())
    }

    @Test
    fun getDisplayName_set_returnsOnlyTheSignedInUsers() = testApp { client ->
        users.saveDisplayName("ada", "Chef Ada")
        users.saveDisplayName("grace", "Grace")

        val response = client.get(PATH) { bearerAuth(keys.token(uid = "ada")) }

        assertEquals(DisplayName("Chef Ada"), response.body<DisplayName>())
    }

    @Test
    fun putDisplayName_signedIn_storesItForThatUserOnly() = testApp { client ->
        val response = client.putName("  Chef   Ada ")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(DisplayName("Chef Ada"), response.body<DisplayName>())
        assertEquals(listOf("Chef Ada", null), listOf("ada", "grace").map(::nameOf))
    }

    @Test
    fun putDisplayName_invalidNames_return400AndKeepTheOldName() = testApp { client ->
        users.saveDisplayName("ada", "Chef Ada")

        val responses = listOf(" ", "a".repeat(51), "Ada\nLovelace").map { client.putName(it) }

        assertEquals(List(3) { HttpStatusCode.BadRequest }, responses.map { it.status })
        assertEquals(
            listOf("DISPLAY_NAME_REQUIRED", "DISPLAY_NAME_TOO_LONG", "INVALID_DISPLAY_NAME").map { "displayName" to it },
            responses.map { response -> response.body<ApiError>().errors.single().let { it.field to it.code } },
        )
        assertEquals("Chef Ada", nameOf("ada"))
    }

    @Test
    fun deleteDisplayName_set_clearsOnlyTheSignedInUsers() = testApp { client ->
        users.saveDisplayName("ada", "Chef Ada")
        users.saveDisplayName("grace", "Grace")

        val response = client.delete(PATH) { bearerAuth(keys.token(uid = "ada")) }

        assertEquals(HttpStatusCode.NoContent, response.status)
        assertEquals(listOf(null, "Grace"), listOf("ada", "grace").map(::nameOf))
    }

    @Test
    fun displayName_signedOut_returns401ForEveryMethod() = testApp { client ->
        val responses = listOf(client.get(PATH), client.putName("Ada", token = null), client.delete(PATH))

        assertEquals(List(3) { HttpStatusCode.Unauthorized }, responses.map { it.status })
    }

    private companion object {
        const val PATH = "/api/v1/me/display-name"
    }
}
