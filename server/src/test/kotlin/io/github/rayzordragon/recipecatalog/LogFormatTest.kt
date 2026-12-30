package io.github.rayzordragon.recipecatalog

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.joran.JoranConfigurator
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.LoggingEvent
import ch.qos.logback.core.ConsoleAppender
import org.slf4j.Logger
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks the lines that the server's own `logback.xml` writes. A pattern with the week's year
 * (`YYYY`) is wrong on December 28, 2026 where weeks start on Sunday, as in the United States, and
 * on January 1, 2027 with ISO weeks, so one of the two tests catches it in either locale.
 */
class LogFormatTest {
    private val context = LoggerContext()

    @AfterTest
    fun stopLogging() {
        context.stop()
    }

    @Test
    fun logLine_lastWeekOfDecember_hasThatCalendarYear() {
        val writtenAt = LocalDateTime.of(2026, 12, 28, 9, 5, 7, 42_000_000)

        val line = logLine(writtenAt)

        assertEquals("2026-12-28 09:05:07.042 [main] INFO  recipes.Server - Started\n", line)
    }

    @Test
    fun logLine_firstOfJanuary_hasTheNewYear() {
        val writtenAt = LocalDateTime.of(2027, 1, 1, 0, 0)

        val line = logLine(writtenAt)

        assertEquals("2027-01-01 00:00:00.000 [main] INFO  recipes.Server - Started\n", line)
    }

    /** The line `logback.xml` writes for a message logged at [writtenAt], local time. */
    private fun logLine(writtenAt: LocalDateTime): String {
        JoranConfigurator().also { it.context = context }
            .doConfigure(checkNotNull(javaClass.getResource("/logback.xml")))
        val root = context.getLogger(Logger.ROOT_LOGGER_NAME)
        val appender = root.getAppender("STDOUT") as ConsoleAppender<ILoggingEvent>
        val event = LoggingEvent().apply {
            setLoggerContext(context)
            loggerName = "recipes.Server"
            threadName = "main"
            level = Level.INFO
            message = "Started"
            instant = writtenAt.atZone(ZoneId.systemDefault()).toInstant()
        }
        return appender.encoder.encode(event).decodeToString().replace(System.lineSeparator(), "\n")
    }
}
