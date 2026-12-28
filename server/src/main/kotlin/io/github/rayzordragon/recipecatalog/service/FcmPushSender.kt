package io.github.rayzordragon.recipecatalog.service

import com.google.auth.oauth2.GoogleCredentials
import com.google.auth.oauth2.ServiceAccountCredentials
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** The Android notification channel the message goes to; `RecipeCatalogApplication` creates it. */
private const val RECIPE_UPDATES_CHANNEL = "recipe_updates"

private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.Push")

/**
 * Sends through Firebase Cloud Messaging's HTTP v1 API, which reaches Android
 * phones itself and iPhones through Apple's APNs.
 *
 * @param projectId the Firebase project the apps are built for.
 * @param accessToken gives a current OAuth token of an account that may send messages; blocking.
 */
class FcmPushSender(
    projectId: String,
    private val accessToken: () -> String,
    apiUrl: String = "https://fcm.googleapis.com",
) : PushSender {

    private val url = URI("$apiUrl/v1/projects/$projectId/messages:send")
    private val client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()

    override suspend fun send(token: String, message: PushMessage): PushResult = withContext(Dispatchers.IO) {
        try {
            val request = HttpRequest.newBuilder(url)
                .timeout(TIMEOUT)
                .header("Authorization", "Bearer ${accessToken()}")
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(messageJson(token, message).toString()))
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofString())
            resultOf(response.statusCode(), response.body())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only the kind of failure: a message could repeat the request.
            log.warn("Couldn't send a notification: {}", e.javaClass.simpleName)
            PushResult.Failed
        }
    }

    private fun resultOf(status: Int, body: String): PushResult {
        if (status == 200) return PushResult.Sent
        val code = errorCode(body)
        if (code == "UNREGISTERED") return PushResult.TokenGone
        log.warn("Firebase turned down a notification: {} {}", status, code)
        return PushResult.Failed
    }

    companion object {
        private val TIMEOUT: Duration = Duration.ofSeconds(10)
        private const val SCOPE = "https://www.googleapis.com/auth/firebase.messaging"

        /**
         * A sender for the service account in `FCM_CREDENTIALS`: the path of
         * its key file, or `default` for the account the server runs as (Cloud
         * Run). Null, so nothing is sent, when that isn't set or the key can't
         * be read: the rest of the server works without it.
         *
         * The project is the key's own, so messages still go out from a local
         * server whose `FIREBASE_PROJECT_ID` is the Auth Emulator's; without a
         * key file it's `FIREBASE_PROJECT_ID`.
         */
        fun fromEnvironment(env: (String) -> String? = System::getenv): FcmPushSender? {
            val source = env("FCM_CREDENTIALS")?.trim()?.ifEmpty { null }
            if (source == null) {
                log.info("Notifications are off: FCM_CREDENTIALS is not set")
                return null
            }
            val credentials = try {
                val account = if (source == "default") {
                    GoogleCredentials.getApplicationDefault()
                } else {
                    File(source).inputStream().use { GoogleCredentials.fromStream(it) }
                }
                account.createScoped(SCOPE)
            } catch (e: Exception) {
                // The message can quote the file, so only its kind is logged.
                log.warn("Notifications are off: can't read the key in FCM_CREDENTIALS ({})", e.javaClass.simpleName)
                return null
            }
            val projectId = (credentials as? ServiceAccountCredentials)?.projectId
                ?: env("FIREBASE_PROJECT_ID")?.trim()?.ifEmpty { null }
            if (projectId == null) {
                log.warn("Notifications are off: FIREBASE_PROJECT_ID is not set")
                return null
            }
            log.info("Notifications are on")
            return FcmPushSender(projectId, accessToken = {
                credentials.refreshIfExpired()
                checkNotNull(credentials.accessToken).tokenValue
            })
        }
    }
}

/** The request body for FCM's `messages:send`. */
internal fun messageJson(token: String, message: PushMessage): JsonObject = buildJsonObject {
    putJsonObject("message") {
        put("token", token)
        putJsonObject("notification") {
            put("title", message.title)
            put("body", message.body)
        }
        putJsonObject("data") { put("recipeId", message.recipeId) }
        putJsonObject("android") {
            putJsonObject("notification") { put("channel_id", RECIPE_UPDATES_CHANNEL) }
        }
        putJsonObject("apns") {
            putJsonObject("payload") {
                putJsonObject("aps") { put("sound", "default") }
            }
        }
    }
}

/** FCM's own code in an error answer, such as `UNREGISTERED`, otherwise Google's general one, or null. */
private fun errorCode(body: String): String? = runCatching {
    val error = Json.parseToJsonElement(body).jsonObject.getValue("error").jsonObject
    val details = error["details"]?.jsonArray.orEmpty()
    val fcmCode = details.firstNotNullOfOrNull { detail: JsonElement -> detail.jsonObject["errorCode"] as? JsonPrimitive }
    (fcmCode ?: error["status"]?.jsonPrimitive)?.content
}.getOrNull()
