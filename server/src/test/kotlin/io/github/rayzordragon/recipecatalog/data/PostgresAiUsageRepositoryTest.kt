package io.github.rayzordragon.recipecatalog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.*

/** Runs against a real Postgres in Docker, emptied before each test. */
class PostgresAiUsageRepositoryTest {

    companion object {
        private const val LIMIT = 1_000L

        private val postgres = PostgreSQLContainer("postgres:18").apply { start() }
        private val dataSource = openDatabase(DatabaseConfig(postgres.jdbcUrl, postgres.username, postgres.password))

        @JvmStatic
        @AfterClass
        fun stopPostgres() {
            dataSource.close()
            postgres.stop()
        }
    }

    private val usage = PostgresAiUsageRepository(dataSource)

    @BeforeTest
    fun emptyTables() = execute("TRUNCATE ai_usage, ai_spending_alerts, credit_balances")

    private fun execute(sql: String) {
        dataSource.connection.use { connection -> connection.createStatement().use { it.execute(sql) } }
    }

    private suspend fun start(userId: String? = "ada", cost: Long = 1, dailyLimit: Int = 2) =
        usage.startTranslation(userId, cost, dailyLimit, LIMIT)

    private suspend fun allowed(userId: String? = "ada", cost: Long = 1) = assertIs<UsageDecision.Allowed>(start(userId, cost)).id

    private fun thisMonth() = YearMonth.now(ZoneOffset.UTC)

    @Test
    fun startTranslation_dailyLimitReached_refusesOnlyThatUser() = runBlocking<Unit> {
        repeat(2) { allowed("ada") }

        val decisions = listOf(start("ada"), start("grace"))

        assertEquals(UsageDecision.DailyLimitReached, decisions.first())
        assertIs<UsageDecision.Allowed>(decisions.last())
    }

    @Test
    fun startTranslation_earlierOnesOverADayAgo_allowsItAgain() = runBlocking<Unit> {
        repeat(2) { allowed("ada") }
        execute("UPDATE ai_usage SET created_at = now() - interval '25 hours'")

        val decision = start("ada")

        assertIs<UsageDecision.Allowed>(decision)
    }

    @Test
    fun startTranslation_developersCommand_hasNoDailyLimit() = runBlocking<Unit> {
        repeat(3) { allowed(userId = null) }

        val decision = start(userId = null)

        assertIs<UsageDecision.Allowed>(decision)
    }

    @Test
    fun startTranslation_monthlyLimitReached_refusesEveryone() = runBlocking<Unit> {
        usage.setCost(allowed("ada"), LIMIT)

        val decisions = listOf(start("grace"), start(userId = null))

        assertEquals(List<UsageDecision>(2) { UsageDecision.MonthlyLimitReached }, decisions)
    }

    @Test
    fun startTranslation_spentLastMonth_doesNotCount() = runBlocking<Unit> {
        usage.setCost(allowed("ada"), LIMIT)
        execute("UPDATE ai_usage SET created_at = date_trunc('month', now(), 'UTC') - interval '1 second'")

        val decision = start("grace")

        assertIs<UsageDecision.Allowed>(decision)
    }

    @Test
    fun startTranslation_manyAtOnce_neverPassesTheDailyLimit() = runBlocking<Unit> {
        val decisions = List(8) { async(Dispatchers.IO) { start("ada") } }.awaitAll()

        assertEquals(2, decisions.count { it is UsageDecision.Allowed })
    }

    @Test
    fun forget_freeUse_noLongerCounts() = runBlocking<Unit> {
        val ids = List(2) { allowed("ada") }

        usage.forget(ids.first())

        assertIs<UsageDecision.Allowed>(start("ada"))
        assertEquals(UsageDecision.DailyLimitReached, start("ada"))
    }

    @Test
    fun claimAlert_underTheLimit_isNull() = runBlocking<Unit> {
        usage.setCost(allowed(), LIMIT - 1)

        val alert = usage.claimAlert(LIMIT)

        assertNull(alert)
    }

    @Test
    fun claimAlert_limitReached_isGivenOnceUntilTheRetryIsDue() = runBlocking<Unit> {
        usage.setCost(allowed(), LIMIT)

        val claims = List(2) { usage.claimAlert(LIMIT) }
        execute("UPDATE ai_spending_alerts SET last_tried_at = now() - interval '11 minutes'")
        val retry = usage.claimAlert(LIMIT)

        assertEquals(listOf(thisMonth(), null), claims)
        assertEquals(thisMonth(), retry)
    }

    @Test
    fun claimAlert_alreadySent_isNullUntilAHigherLimitIsReached() = runBlocking<Unit> {
        usage.setCost(allowed(), LIMIT * 2)
        usage.claimAlert(LIMIT)
        usage.markAlertSent(thisMonth(), LIMIT)
        execute("UPDATE ai_spending_alerts SET last_tried_at = now() - interval '1 day'")

        val claims = listOf(usage.claimAlert(LIMIT), usage.claimAlert(LIMIT * 2))

        assertEquals(listOf(null, thisMonth()), claims)
    }

    // Credits (RC-95).

    @Test
    fun usageIn_severalUsers_addsUpCreditsAndCostsForEach() = runBlocking<Unit> {
        listOf("grace" to 10L, "ada" to 20L, "ada" to 30L).forEach { (user, cost) -> usage.chargeCredit(allowed(user, cost)) }
        allowed("grace", cost = 5)
        allowed(userId = null, cost = 7)

        val report = usage.usageIn(thisMonth())

        val expected = listOf(
            UserAiUsage("ada", credits = 2, creditCostMicros = 50, otherCostMicros = 0),
            UserAiUsage("grace", credits = 1, creditCostMicros = 10, otherCostMicros = 5),
            UserAiUsage(null, credits = 0, creditCostMicros = 0, otherCostMicros = 7),
        )
        assertEquals(expected, report)
    }

    @Test
    fun usageIn_edgesOfTheMonth_countsOnlyThatMonthInUtc() = runBlocking<Unit> {
        listOf("2026-11-30T23:59:59Z", "2026-12-01T00:00:00Z", "2026-12-31T23:59:59Z", "2027-01-01T00:00:00Z").forEach {
            execute("INSERT INTO ai_usage (user_id, kind, cost_micros, credits, created_at) VALUES ('ada', 'translation', 1, 1, '$it')")
        }

        val report = usage.usageIn(YearMonth.of(2026, 12))

        assertEquals(listOf(UserAiUsage("ada", credits = 2, creditCostMicros = 2, otherCostMicros = 0)), report)
    }

    @Test
    fun chargeCredit_sameUseTwice_countsOnce() = runBlocking<Unit> {
        val id = allowed("ada")

        repeat(2) { usage.chargeCredit(id) }

        assertEquals(listOf(1L), usage.usageIn(thisMonth()).map { it.credits })
    }

    // Which balance a credit comes from (RC-97).

    private fun giveCredits(userId: String, free: Int, purchased: Int) =
        execute("INSERT INTO credit_balances (user_id, free_credits, purchased_credits) VALUES ('$userId', $free, $purchased)")

    /** The free and purchased credits [userId] has left, or null without a balance. */
    private fun balances(userId: String): Pair<Int, Int>? = dataSource.connection.use { connection ->
        connection.prepareStatement("SELECT free_credits, purchased_credits FROM credit_balances WHERE user_id = ?").use {
            it.setString(1, userId)
            it.executeQuery().use { rows -> if (rows.next()) rows.getInt(1) to rows.getInt(2) else null }
        }
    }

    @Test
    fun chargeCredit_freeAndPurchasedCredits_takesAFreeOneOfThatUser() = runBlocking<Unit> {
        listOf("ada", "grace").forEach { giveCredits(it, free = 2, purchased = 5) }

        usage.chargeCredit(allowed("ada"))

        assertEquals(listOf<Pair<Int, Int>?>(1 to 5, 2 to 5), listOf("ada", "grace").map(::balances))
    }

    @Test
    fun chargeCredit_freeCreditsRunOut_goesOnWithPurchasedOnes() = runBlocking<Unit> {
        giveCredits("ada", free = 1, purchased = 5)
        val ids = List(2) { allowed("ada") }

        val left = ids.map { id ->
            usage.chargeCredit(id)
            balances("ada")
        }

        assertEquals(listOf<Pair<Int, Int>?>(0 to 5, 0 to 4), left)
    }

    @Test
    fun chargeCredit_noCreditsLeft_isOnlyCounted() = runBlocking<Unit> {
        giveCredits("ada", free = 0, purchased = 0)

        listOf("ada", "grace").forEach { usage.chargeCredit(allowed(it)) }

        assertEquals(listOf(0 to 0, null), listOf("ada", "grace").map(::balances))
        assertEquals(listOf(1L, 1L), usage.usageIn(thisMonth()).map { it.credits })
    }

    @Test
    fun chargeCredit_sameUseManyTimesAtOnce_takesOneCredit() = runBlocking<Unit> {
        giveCredits("ada", free = 1, purchased = 5)
        val id = allowed("ada")

        List(8) { async(Dispatchers.IO) { usage.chargeCredit(id) } }.awaitAll()

        assertEquals(0 to 5, balances("ada"))
    }

    @Test
    fun chargeCredit_severalUsesAtOnce_takesEachFromTheRightBalance() = runBlocking<Unit> {
        giveCredits("ada", free = 3, purchased = 9)
        val ids = List(8) { assertIs<UsageDecision.Allowed>(start("ada", dailyLimit = 8)).id }

        ids.map { async(Dispatchers.IO) { usage.chargeCredit(it) } }.awaitAll()

        assertEquals(0 to 4, balances("ada"))
    }

    @Test
    fun creditBalances_freeOnesReset_keepsThePurchasedOnes() {
        giveCredits("ada", free = 3, purchased = 50)

        execute("UPDATE credit_balances SET free_credits = 30")

        assertEquals(30 to 50, balances("ada"))
    }

    @Test
    fun creditBalances_belowZero_areRefused() {
        val failures = listOf("free_credits", "purchased_credits").map { column ->
            runCatching { execute("INSERT INTO credit_balances (user_id, $column) VALUES ('ada', -1)") }
        }

        assertTrue(failures.all { it.isFailure })
    }
}
