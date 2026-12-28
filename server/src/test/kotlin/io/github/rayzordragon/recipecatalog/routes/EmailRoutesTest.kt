package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.EmailSettings
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeEmailRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.module
import io.github.rayzordragon.recipecatalog.service.EmailConfig
import io.github.rayzordragon.recipecatalog.service.FakeEmailSender
import io.ktor.client.HttpClient
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlin.test.*

/** `/me/email-settings` and the links in emails that stop them (RC-42). */
class EmailRoutesTest {

    private val keys = FakeFirebaseKeys()
    private val emails = FakeEmailRepository()

    private fun testApp(setUp: Boolean = true, block: suspend (HttpClient) -> Unit) = testApplication {
        application {
            module(
                FakeRecipeRepository(),
                FakeUserRepository(),
                FakeDeviceRepository(),
                auth = FirebaseAuthConfig(FakeFirebaseKeys.PROJECT_ID, keys),
                emails = emails,
                emailConfig = if (setUp) EmailConfig(FakeEmailSender(), "https://api.example.com") else null,
            )
        }
        block(createClient { install(ContentNegotiation) { json() } })
    }

    private fun tokenFor(email: String?, verified: Boolean = true) = keys.token(uid = "ada", email = email, emailVerified = verified)

    private suspend fun HttpClient.getSettings(token: String) = get(SETTINGS) { bearerAuth(token) }

    private suspend fun HttpClient.putSettings(token: String?, settings: EmailSettings) = put(SETTINGS) {
        if (token != null) bearerAuth(token)
        contentType(ContentType.Application.Json)
        setBody(settings)
    }

    @Test
    fun getEmailSettings_neverTurnedOn_returnsOffWithTheAddress() = testApp { client ->
        val response = client.getSettings(tokenFor("ada@example.com"))

        assertEquals(EmailSettings(recipeUpdates = false, address = "ada@example.com"), response.body<EmailSettings>())
        assertEquals(emptyMap(), emails.addresses)
    }

    @Test
    fun getEmailSettings_addressNotVerified_returnsNone() = testApp { client ->
        val response = client.getSettings(tokenFor("ada@example.com", verified = false))

        assertEquals(EmailSettings(), response.body<EmailSettings>())
    }

    @Test
    fun getEmailSettings_onAndAddressChanged_sendsToTheNewOne() = testApp { client ->
        emails.addresses["ada"] = "old@example.com"

        val response = client.getSettings(tokenFor("new@example.com"))

        assertTrue(response.body<EmailSettings>().recipeUpdates)
        assertEquals("new@example.com", emails.addresses["ada"])
    }

    @Test
    fun putEmailSettings_on_usesTheSignInsAddressNotTheSentOne() = testApp { client ->
        val response = client.putSettings(tokenFor("ada@example.com"), EmailSettings(true, "someone@example.com"))

        assertEquals(EmailSettings(true, "ada@example.com"), response.body<EmailSettings>())
        assertEquals(mapOf("ada" to "ada@example.com"), emails.addresses)
    }

    @Test
    fun putEmailSettings_off_turnsThemOff() = testApp { client ->
        emails.addresses["ada"] = "ada@example.com"

        val response = client.putSettings(tokenFor("ada@example.com"), EmailSettings(false))

        assertFalse(response.body<EmailSettings>().recipeUpdates)
        assertEquals(emptyMap(), emails.addresses)
    }

    @Test
    fun putEmailSettings_onWithoutVerifiedAddress_returns400() = testApp { client ->
        val responses = listOf(tokenFor(null), tokenFor("ada@example.com", verified = false))
            .map { client.putSettings(it, EmailSettings(true)) }

        assertEquals(List(2) { HttpStatusCode.BadRequest }, responses.map { it.status })
        assertEquals(emptyMap(), emails.addresses)
    }

    @Test
    fun emailSettings_signedOut_returns401() = testApp { client ->
        val responses = listOf(client.get(SETTINGS), client.putSettings(null, EmailSettings(true)))

        assertEquals(List(2) { HttpStatusCode.Unauthorized }, responses.map { it.status })
    }

    @Test
    fun emailSettings_emailsNotSetUp_returns404() = testApp(setUp = false) { client ->
        val response = client.getSettings(tokenFor("ada@example.com"))

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun getUnsubscribe_opened_showsAFormAndChangesNothing() = testApp { client ->
        emails.addresses["ada"] = "ada@example.com"

        val response = client.get("$UNSUBSCRIBE?token=token-ada")

        assertEquals(HttpStatusCode.OK, response.status)
        assertContains(response.bodyAsText(), """<form method="post" action="?token=token-ada">""")
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
        assertEquals(setOf("ada"), emails.addresses.keys)
    }

    @Test
    fun getUnsubscribe_tokenWithHtml_isEscaped() = testApp { client ->
        val response = client.get(UNSUBSCRIBE) { parameter("token", "\"><script>alert(1)</script>") }

        assertFalse("<script>alert" in response.bodyAsText())
    }

    @Test
    fun postUnsubscribe_emailAppsOneTap_unsubscribesWithoutSignIn() = testApp { client ->
        emails.addresses += mapOf("ada" to "ada@example.com", "grace" to "grace@example.com")

        val response = client.post("$UNSUBSCRIBE?token=token-ada") {
            contentType(ContentType.Application.FormUrlEncoded)
            setBody("List-Unsubscribe=One-Click")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(setOf("grace"), emails.addresses.keys)
    }

    @Test
    fun postUnsubscribe_emailsNotSetUpAnyMore_stillWorks() = testApp(setUp = false) { client ->
        emails.addresses["ada"] = "ada@example.com"

        val response = client.post("$UNSUBSCRIBE?token=token-ada")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(emptyMap(), emails.addresses)
    }

    @Test
    fun postUnsubscribe_wrongOrMissingToken_returns404() = testApp { client ->
        val responses = listOf("$UNSUBSCRIBE?token=wrong", UNSUBSCRIBE).map { client.post(it) }

        assertEquals(List(2) { HttpStatusCode.NotFound }, responses.map { it.status })
    }

    private companion object {
        const val SETTINGS = "/api/v1/me/email-settings"
        const val UNSUBSCRIBE = "/unsubscribe/recipe-updates"
    }
}
