package io.github.rayzordragon.recipecatalog.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.Email")

/**
 * Sends through Resend's HTTP API. Addresses and texts stay out of the log.
 *
 * @param from who the emails are from: an address on a domain Resend has
 *   verified, or `Name <address>`.
 */
class ResendEmailSender(
    private val apiKey: String,
    private val from: String,
    apiUrl: String = "https://api.resend.com",
) : EmailSender {

    private val url = URI("$apiUrl/emails")
    private val client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()

    override suspend fun send(email: Email, key: String): EmailResult = withContext(Dispatchers.IO) {
        try {
            val request = HttpRequest.newBuilder(url)
                .timeout(TIMEOUT)
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json; charset=utf-8")
                .header("User-Agent", "recipe-catalog-server")
                .header("Idempotency-Key", key)
                .POST(HttpRequest.BodyPublishers.ofString(emailJson(from, email).toString()))
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofString())
            resultOf(response.statusCode(), response.body())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only the kind of failure: a message could repeat the request.
            log.warn("Couldn't reach the email provider: {}", e.javaClass.simpleName)
            EmailResult.Failed
        }
    }

    private fun resultOf(status: Int, body: String): EmailResult {
        if (status in 200..299) return EmailResult.Sent
        log.warn("The email provider turned down an email: {} {}", status, errorName(body))
        // 400 and 422 are about this email. The rest can pass or be fixed: a wrong key, a domain
        // that isn't verified yet, the day's limit, an outage.
        return if (status == 400 || status == 422) EmailResult.Rejected else EmailResult.Failed
    }

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}

/** The request body for Resend's `POST /emails`. */
internal fun emailJson(from: String, email: Email): JsonObject = buildJsonObject {
    put("from", from)
    putJsonArray("to") { add(email.to) }
    put("subject", email.subject)
    put("text", email.text)
    put("html", email.html)
    if (email.unsubscribeUrl != null) {
        putJsonObject("headers") {
            // RFC 8058: what email apps need to offer unsubscribing with one tap.
            put("List-Unsubscribe", "<${email.unsubscribeUrl}>")
            put("List-Unsubscribe-Post", "List-Unsubscribe=One-Click")
        }
    }
}

/** Resend's name for an error, such as `daily_quota_exceeded`, or null. Its message can quote an address. */
private fun errorName(body: String): String? =
    runCatching { Json.parseToJsonElement(body).jsonObject["name"]?.jsonPrimitive?.content }.getOrNull()
