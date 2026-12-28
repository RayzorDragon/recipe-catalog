package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.DeviceRegistration
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.data.UpdateNotice
import io.github.rayzordragon.recipecatalog.data.sampleRecipes
import io.github.rayzordragon.recipecatalog.module
import io.github.rayzordragon.recipecatalog.service.FakePushSender
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*

/** Registering phones for notifications, and the edit that sends one (RC-41). */
class DeviceRoutesTest {

    private val keys = FakeFirebaseKeys()
    private val recipes = FakeRecipeRepository()
    private val devices = FakeDeviceRepository()
    private val push = FakePushSender()
    private val cream = sampleRecipes.first().copy(id = "cream", title = "Pastry Cream")

    private fun testApp(block: suspend (HttpClient) -> Unit) = testApplication {
        application {
            module(recipes, FakeUserRepository(), devices, auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys), push = push)
        }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private suspend fun HttpClient.register(token: String, uid: String? = "ada") = put("/api/v1/me/device") {
        if (uid != null) bearerAuth(keys.token(uid = uid))
        contentType(ContentType.Application.Json)
        setBody(DeviceRegistration(token))
    }

    @Test
    fun putDevice_signedIn_registersItForThatUser() = testApp { client ->
        val response = client.register("phone")

        assertEquals(HttpStatusCode.NoContent, response.status)
        assertEquals(mapOf("phone" to "ada"), devices.owners.toMap())
    }

    @Test
    fun putDevice_signedOut_returns401AndRegistersNothing() = testApp { client ->
        val response = client.register("phone", uid = null)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(emptyMap(), devices.owners.toMap())
    }

    @Test
    fun putDevice_notAToken_returns400() = testApp { client ->
        val responses = listOf("", "two words").map { client.register(it) }

        assertEquals(List(2) { HttpStatusCode.BadRequest }, responses.map { it.status })
        assertEquals(emptyMap(), devices.owners.toMap())
    }

    @Test
    fun unregisterDevice_signedOut_removesOnlyThatPhone() = testApp { client ->
        devices.register("ada", "phone")
        devices.register("ada", "tablet")

        val statuses = listOf("phone", "never-registered").map {
            client.post("/api/v1/devices/unregister") {
                contentType(ContentType.Application.Json)
                setBody(DeviceRegistration(it))
            }.status
        }

        assertEquals(List(2) { HttpStatusCode.NoContent }, statuses)
        assertEquals(setOf("tablet"), devices.owners.keys)
    }

    @Test
    fun putRecipe_othersUseIt_notifiesThem() {
        runBlocking { recipes.save(cream, ownerId = "ada") }
        devices.notices["cream"] = listOf(UpdateNotice("grace", listOf(RecipeReference("tart", "Tart")), listOf("phone")))

        testApp { client ->
            val response = client.put("/api/v1/recipes/cream") {
                bearerAuth(keys.token(uid = "ada"))
                contentType(ContentType.Application.Json)
                setBody(cream.copy(title = "Vanilla Cream", version = 1))
            }
            assertEquals(HttpStatusCode.OK, response.status)
            withTimeout(10_000) { push.firstSent.await() }
        }

        assertEquals(listOf("phone" to "Vanilla Cream was updated"), push.sent.map { (token, message) -> token to message.title })
    }

    @Test
    fun putRecipe_staleVersion_notifiesNobody() {
        runBlocking { repeat(2) { recipes.save(cream, ownerId = "ada") } }
        devices.notices["cream"] = listOf(UpdateNotice("grace", listOf(RecipeReference("tart", "Tart")), listOf("phone")))

        testApp { client ->
            val response = client.put("/api/v1/recipes/cream") {
                bearerAuth(keys.token(uid = "ada"))
                contentType(ContentType.Application.Json)
                setBody(cream.copy(version = 1))
            }
            assertEquals(HttpStatusCode.Conflict, response.status)
        }

        assertEquals(emptyList(), push.sent)
    }
}
