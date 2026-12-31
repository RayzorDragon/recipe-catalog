package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import kotlin.test.*

class AppLinkRoutesTest {

    private val fingerprint = List(32) { "AB" }.joinToString(":")

    private fun testApp(config: AppLinksConfig = AppLinksConfig(), block: suspend (HttpClient) -> Unit) = testApplication {
        application { module(FakeRecipeRepository(), FakeUserRepository(), FakeDeviceRepository(), appLinks = config) }
        block(createClient { followRedirects = false })
    }

    @Test
    fun getAppleFile_always_letsTheAppOpenRecipeLinksOnly() = testApp { client ->
        val response = client.get("/.well-known/apple-app-site-association")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Application.Json, response.contentType()?.withoutParameters())
        val details = Json.parseToJsonElement(response.bodyAsText()).jsonObject["applinks"]!!.jsonObject["details"]!!.jsonArray.single().jsonObject
        assertEquals(IOS_APP_ID, details["appIDs"]!!.jsonArray.single().jsonPrimitive.content)
        assertEquals("/r/*", details["components"]!!.jsonArray.single().jsonObject["/"]!!.jsonPrimitive.content)
    }

    @Test
    fun getAndroidFile_fingerprintsSet_listsThem() = testApp(AppLinksConfig(listOf(fingerprint))) { client ->
        val response = client.get("/.well-known/assetlinks.json")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Application.Json, response.contentType()?.withoutParameters())
        val target = Json.parseToJsonElement(response.bodyAsText()).jsonArray.single().jsonObject["target"]!!.jsonObject
        assertEquals(ANDROID_PACKAGE, target["package_name"]!!.jsonPrimitive.content)
        assertEquals(listOf(fingerprint), target["sha256_cert_fingerprints"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun getAndroidFile_noFingerprints_isNotFound() = testApp { client ->
        val response = client.get("/.well-known/assetlinks.json")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun fromEnvironment_severalFingerprints_readsEach() {
        val config = AppLinksConfig.fromEnvironment { "$fingerprint, ${fingerprint.lowercase()}," }

        assertEquals(listOf(fingerprint, fingerprint), config.androidFingerprints)
    }

    @Test
    fun fromEnvironment_unset_hasNone() {
        val config = AppLinksConfig.fromEnvironment { null }

        assertEquals(emptyList(), config.androidFingerprints)
    }

    @Test
    fun fromEnvironment_sha1Fingerprint_fails() {
        val sha1 = List(20) { "AB" }.joinToString(":")

        assertFailsWith<IllegalArgumentException> { AppLinksConfig.fromEnvironment { sha1 } }
    }
}
