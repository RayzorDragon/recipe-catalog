package io.github.rayzordragon.recipecatalog

import java.time.YearMonth
import kotlin.test.*

class AiUsageReportTest {

    @Test
    fun monthFrom_yearAndMonth_isThatMonth() {
        val month = monthFrom(" 2026-12 ")

        assertEquals(YearMonth.of(2026, 12), month)
    }

    @Test
    fun monthFrom_somethingElse_isNull() {
        val months = listOf("", "2026", "2026-13", "2026-12-01", "December").map(::monthFrom)

        assertEquals(List<YearMonth?>(5) { null }, months)
    }
}
