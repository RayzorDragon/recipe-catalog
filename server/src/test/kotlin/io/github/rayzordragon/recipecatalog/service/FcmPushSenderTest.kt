package io.github.rayzordragon.recipecatalog.service

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.net.InetSocketAddress
import kotlin.test.*

/** Sends to a small local server that stands in for Firebase. */
class FcmPushSenderTest {

    private var status = 200
    private var answer = "{}"
    private val requests = mutableListOf<Triple<String, String?, String>>()
    private val firebase = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().decodeToString()
            requests += Triple(exchange.requestURI.path, exchange.requestHeaders.getFirst("Authorization"), body)
            exchange.sendResponseHeaders(status, answer.length.toLong())
            exchange.responseBody.use { it.write(answer.toByteArray()) }
        }
        start()
    }
    private val sender = FcmPushSender("test-project", { "access" }, "http://127.0.0.1:${firebase.address.port}")
    private val message = PushMessage("Crème was updated", "Your recipe \"Tart\" uses it.", "tart")

    @AfterTest
    fun stopFirebase() = firebase.stop(0)

    @Test
    fun send_accepted_postsTheMessageWithTheAccessToken() = runBlocking {
        val result = sender.send("phone", message)

        val (path, authorization, body) = requests.single()
        assertEquals(PushResult.Sent, result)
        assertEquals("/v1/projects/test-project/messages:send", path)
        assertEquals("Bearer access", authorization)
        assertEquals(
            Json.parseToJsonElement(
                """{"message":{"token":"phone",
                "notification":{"title":"Crème was updated","body":"Your recipe \"Tart\" uses it."},
                "data":{"recipeId":"tart"},
                "android":{"notification":{"channel_id":"recipe_updates"}},
                "apns":{"payload":{"aps":{"sound":"default"}}}}}""",
            ),
            Json.parseToJsonElement(body),
        )
    }

    @Test
    fun send_appUninstalled_saysTheTokenIsGone() = runBlocking {
        status = 404
        answer = """{"error":{"code":404,"status":"NOT_FOUND","details":[{"errorCode":"UNREGISTERED"}]}}"""

        val result = sender.send("phone", message)

        assertEquals(PushResult.TokenGone, result)
    }

    @Test
    fun send_otherErrors_keepTheToken() = runBlocking {
        val answers = listOf(
            400 to """{"error":{"status":"INVALID_ARGUMENT"}}""",
            404 to """{"error":{"status":"NOT_FOUND"}}""",
            503 to "not json",
        )

        val results = answers.map { (code, body) ->
            status = code
            answer = body
            sender.send("phone", message)
        }

        assertEquals(List(3) { PushResult.Failed }, results)
    }

    @Test
    fun send_firebaseUnreachable_failsWithoutThrowing() = runBlocking {
        firebase.stop(0)

        val result = sender.send("phone", message)

        assertEquals(PushResult.Failed, result)
    }

    @Test
    fun fromEnvironment_notSetOrUnreadable_isOff() {
        val environments = listOf(
            emptyMap(),
            mapOf("FCM_CREDENTIALS" to "/no/such/file.json"),
            mapOf("FCM_CREDENTIALS" to "/no/such/file.json", "FIREBASE_PROJECT_ID" to "test-project"),
        )

        val senders = environments.map { FcmPushSender.fromEnvironment(it::get) }

        assertEquals(listOf(null, null, null), senders)
    }
}
