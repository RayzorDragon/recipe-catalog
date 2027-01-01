package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.data.UserAiUsage
import java.time.YearMonth
import java.util.Locale

/** Who a use belongs to that has no user: a developer's command or someone who deleted their account. */
private const val NO_USER = "(no user)"

/**
 * What was used in [month] as a table, one line per user and one for everyone
 * together (RC-95). Costs without a credit are apart, so the two add up to
 * what the month's spending limit counts.
 */
fun aiUsageReport(month: YearMonth, usage: List<UserAiUsage>): String {
    val header = listOf("User", "Credits", "Cost", "Cost without a credit")
    val users = usage.map { listOf(it.userId ?: NO_USER, "${it.credits}", dollars(it.creditCostMicros), dollars(it.otherCostMicros)) }
    val total = listOf(
        "Total",
        "${usage.sumOf { it.credits }}",
        dollars(usage.sumOf { it.creditCostMicros }),
        dollars(usage.sumOf { it.otherCostMicros }),
    )
    val lines = listOf(header) + users + listOf(total)
    val widths = header.indices.map { column -> lines.maxOf { it[column].length } }
    return lines.joinToString("\n", prefix = "AI usage in $month (UTC)\n\n") { line ->
        line.mapIndexed { column, text -> if (column == 0) text.padEnd(widths[column]) else text.padStart(widths[column]) }
            .joinToString("  ")
    }
}

/** Such as `$0.0042`: most translations cost less than a cent. */
private fun dollars(micros: Long): String = "$" + String.format(Locale.US, "%.4f", micros.toDouble() / MICROS_PER_DOLLAR)
