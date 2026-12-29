package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.data.FakeAiUsageRepository
import io.github.rayzordragon.recipecatalog.data.UsageDecision
import kotlinx.coroutines.runBlocking
import java.time.YearMonth
import kotlin.test.*

class AiBudgetTest {

    private val december = YearMonth.of(2026, 12)
    private val usage = FakeAiUsageRepository()
    private val emails = FakeEmailSender()

    /** Runs [block] and waits for the alert it may have started. */
    private fun withBudget(
        config: AiBudgetConfig = AiBudgetConfig(alertEmail = "owner@example.com"),
        block: suspend AiBudget.() -> Unit,
    ) = runBlocking { AiBudget(usage, config, emails, scope = this).block() }

    private suspend fun AiBudget.useOnce(costMicros: Long) = finish(assertIs<UsageDecision.Allowed>(startTranslation("ada")).id, costMicros)

    @Test
    fun startTranslation_allowed_countsTheEstimateUntilFinished() = withBudget {
        startTranslation("ada")

        assertEquals(listOf(FakeAiUsageRepository.Use("ada", ESTIMATED_COST_MICROS)), usage.uses.values.toList())
    }

    @Test
    fun finish_recordingFails_keepsTheEstimateWithoutThrowing() = withBudget {
        usage.broken = true

        useOnce(costMicros = 400)

        assertEquals(listOf(ESTIMATED_COST_MICROS), usage.uses.values.map { it.costMicros })
    }

    @Test
    fun finish_reachesTheMonthsLimit_emailsTheOwnerOnce() {
        usage.alert = december

        withBudget { useOnce(costMicros = 400) }
        withBudget { useOnce(costMicros = 400) }

        val (key, email) = emails.sent.single()
        assertEquals("ai-limit-2026-12-5000000", key)
        assertEquals("owner@example.com", email.to)
        assertNull(email.unsubscribeUrl)
    }

    @Test
    fun startTranslation_pausedAndEmailFailedBefore_triesAgain() {
        usage.alert = december
        usage.refusal = { UsageDecision.MonthlyLimitReached }
        emails.result = EmailResult.Failed
        withBudget { startTranslation("ada") }
        emails.result = EmailResult.Sent

        withBudget { startTranslation("ada") }

        assertEquals(2, emails.sent.size)
        assertNull(usage.alert)
    }

    @Test
    fun startTranslation_usersOwnLimit_doesNotTellTheOwner() {
        usage.alert = december
        usage.refusal = { UsageDecision.DailyLimitReached }

        withBudget { startTranslation("ada") }

        assertEquals(emptyList(), emails.sent)
    }

    @Test
    fun startTranslation_noAlertAddressOrTurnedOff_sendsNothing() {
        usage.alert = december
        usage.refusal = { UsageDecision.MonthlyLimitReached }
        val configs = listOf(AiBudgetConfig(alertEmail = null), AiBudgetConfig(monthlyLimitMicros = 0, alertEmail = "owner@example.com"))

        configs.forEach { withBudget(it) { startTranslation("ada") } }

        assertEquals(emptyList(), emails.sent)
    }

    @Test
    fun spendingLimitEmail_december_saysTheLimitAndWhenItResumes() {
        val email = spendingLimitEmail("owner@example.com", december, limitMicros = 7_500_000)

        listOf(email.text, email.html).forEach {
            assertContains(it, "$7.50")
            assertContains(it, "January 1, 2027 (UTC)")
        }
    }

    private fun limitFor(value: String?) =
        AiBudgetConfig.fromEnvironment { if (it == "AI_MONTHLY_LIMIT_USD") value else null }.monthlyLimitMicros

    @Test
    fun fromEnvironment_amounts_becomeTheLimit() {
        val limits = listOf(null, " ", "10", " 7.50 ", "0").map(::limitFor)

        assertEquals(listOf<Long>(5_000_000, 5_000_000, 10_000_000, 7_500_000, 0), limits)
    }

    @Test
    fun fromEnvironment_notAnAmount_usesTheDefault() {
        val limits = listOf("$10", "ten", "-1", "5,00", "1e9").map(::limitFor)

        assertEquals(List(5) { AiBudgetConfig.DEFAULT_LIMIT_MICROS }, limits)
    }

    @Test
    fun fromEnvironment_alertEmail_isTrimmedOrNull() {
        val addresses = listOf(" owner@example.com ", " ", null).map { value ->
            AiBudgetConfig.fromEnvironment { if (it == "ALERT_EMAIL") value else null }.alertEmail
        }

        assertEquals(listOf("owner@example.com", null, null), addresses)
    }
}
