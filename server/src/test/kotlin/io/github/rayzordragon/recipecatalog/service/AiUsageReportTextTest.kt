package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.data.UserAiUsage
import java.time.YearMonth
import kotlin.test.*

class AiUsageReportTextTest {

    private val december = YearMonth.of(2026, 12)

    @Test
    fun aiUsageReport_severalUsers_listsEachAndTheTotal() {
        val report = aiUsageReport(
            december,
            listOf(
                UserAiUsage("ada", credits = 12, creditCostMicros = 50_400, otherCostMicros = 0),
                UserAiUsage(null, credits = 0, creditCostMicros = 0, otherCostMicros = 1_234_500),
            ),
        )

        val expected = """
            AI usage in 2026-12 (UTC)

            User       Credits     Cost  Cost without a credit
            ada             12  $0.0504                $0.0000
            (no user)        0  $0.0000                $1.2345
            Total           12  $0.0504                $1.2345
        """.trimIndent()
        assertEquals(expected, report)
    }

    @Test
    fun aiUsageReport_nothingUsed_showsATotalOfZero() {
        val report = aiUsageReport(december, emptyList())

        assertEquals(listOf("Total", "0", "$0.0000", "$0.0000"), report.lines().last().split(Regex(" +")))
    }
}
