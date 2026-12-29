package io.github.rayzordragon.recipecatalog.service

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.net.InetSocketAddress
import kotlin.test.*

/** Sends to a small local server that stands in for Resend. */
class ResendEmailSenderTest {

    private class Received(val method: String, val path: String, val headers: Map<String, String?>, val body: String)

    private var status = 200
    private var answer = """{"id":"1"}"""
    private val requests = mutableListOf<Received>()
    private val resend = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val headers = listOf("Authorization", "Idempotency-Key").associateWith(exchange.requestHeaders::getFirst)
            val body = exchange.requestBody.readBytes().decodeToString()
            requests += Received(exchange.requestMethod, exchange.requestURI.path, headers, body)
            exchange.sendResponseHeaders(status, answer.length.toLong())
            exchange.responseBody.use { it.write(answer.toByteArray()) }
        }
        start()
    }
    private val sender = ResendEmailSender("key", "Recipes <a@example.com>", "http://127.0.0.1:${resend.address.port}")
    private val email = Email("grace@example.com", "Crème was updated", "text", "<p>html</p>", "https://api.example.com/u?token=t")

    @AfterTest
    fun stopResend() = resend.stop(0)

    @Test
    fun send_accepted_postsTheEmailWithItsKeyAndUnsubscribeHeaders() = runBlocking {
        val result = sender.send(email, key = "id-1")

        val request = requests.single()
        assertEquals(EmailResult.Sent, result)
        assertEquals("POST /emails", "${request.method} ${request.path}")
        assertEquals(mapOf<String, String?>("Authorization" to "Bearer key", "Idempotency-Key" to "id-1"), request.headers)
        assertEquals(
            Json.parseToJsonElement(
                """{"from":"Recipes <a@example.com>","to":["grace@example.com"],"subject":"Crème was updated",
                "text":"text","html":"<p>html</p>",
                "headers":{"List-Unsubscribe":"<https://api.example.com/u?token=t>",
                "List-Unsubscribe-Post":"List-Unsubscribe=One-Click"}}""",
            ),
            Json.parseToJsonElement(request.body),
        )
    }

    @Test
    fun send_alertToTheOwner_hasNoUnsubscribeHeaders() = runBlocking {
        sender.send(email.copy(unsubscribeUrl = null), key = "id-1")

        assertNull(Json.parseToJsonElement(requests.single().body).jsonObject["headers"])
    }

    @Test
    fun send_emailItselfIsWrong_isRejected() = runBlocking {
        answer = """{"name":"validation_error"}"""

        val results = listOf(400, 422).map {
            status = it
            sender.send(email, "id")
        }

        assertEquals(List(2) { EmailResult.Rejected }, results)
    }

    @Test
    fun send_wrongKeyLimitOrOutage_failsForNow() = runBlocking {
        answer = "not json"

        val results = listOf(401, 403, 409, 429, 500, 503).map {
            status = it
            sender.send(email, "id")
        }

        assertEquals(List(6) { EmailResult.Failed }, results)
    }

    @Test
    fun send_providerUnreachable_failsWithoutThrowing() = runBlocking {
        resend.stop(0)

        val result = sender.send(email, "id")

        assertEquals(EmailResult.Failed, result)
    }
}
