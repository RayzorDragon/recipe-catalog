package io.github.rayzordragon.recipecatalog.routes

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.data.sampleRecipes
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.request.*
import io.ktor.server.testing.*
import org.slf4j.LoggerFactory
import kotlin.test.*

class RequestLoggingTest {

    private val logger = LoggerFactory.getLogger(REQUEST_LOGGER) as Logger
    private val appender = ListAppender<ILoggingEvent>().apply { start() }

    @BeforeTest
    fun attachAppender() {
        logger.addAppender(appender)
    }

    @AfterTest
    fun detachAppender() {
        logger.detachAppender(appender)
    }

    private fun testApp(block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application { module(FakeRecipeRepository(sampleRecipes), FakeUserRepository(), FakeDeviceRepository()) }
        block()
    }

    private fun loggedLines() = appender.list.map { it.formattedMessage }

    @Test
    fun getRecipe_answered_logsStatusMethodPathAndTime() = testApp {
        val id = sampleRecipes.first().id

        client.get("/api/v1/recipes/$id?tag=secret")

        val line = loggedLines().single()
        assertTrue(Regex("""200 GET /api/v1/recipes/$id in \d+ ms""").matches(line), line)
    }

    @Test
    fun getHealth_answered_logsNothing() = testApp {
        client.get("/health")

        assertEquals(emptyList(), loggedLines())
    }
}
