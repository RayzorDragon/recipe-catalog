package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.data.DatabaseConfig
import io.github.rayzordragon.recipecatalog.data.PostgresAiUsageRepository
import io.github.rayzordragon.recipecatalog.data.openDatabase
import io.github.rayzordragon.recipecatalog.service.aiUsageReport
import kotlinx.coroutines.runBlocking
import java.time.YearMonth
import java.time.format.DateTimeParseException
import kotlin.system.exitProcess

/**
 * A developer's command (RC-95) that prints the credits used in a month and
 * what they cost, per user and overall:
 * `./gradlew :server:aiUsageReport --args="2026-12"`. It only reads, so it
 * doesn't bring the database up to date either. See docs/recipe-translations.md.
 */
fun main(args: Array<String>) {
    val month = args.singleOrNull()?.let(::monthFrom)
    if (month == null) {
        System.err.println("Usage: aiUsageReport --args=\"<month>\", such as \"2026-12\"")
        exitProcess(2)
    }
    val usage = openDatabase(DatabaseConfig.fromEnvironment(), migrate = false).use { database ->
        runBlocking { PostgresAiUsageRepository(database).usageIn(month) }
    }
    println(aiUsageReport(month, usage))
}

/** The month [value] names, such as `2026-12`, or null. */
internal fun monthFrom(value: String): YearMonth? = try {
    YearMonth.parse(value.trim())
} catch (_: DateTimeParseException) {
    null
}
