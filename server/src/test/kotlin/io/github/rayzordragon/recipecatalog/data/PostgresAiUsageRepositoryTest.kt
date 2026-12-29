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
    fun emptyTables() = execute("TRUNCATE ai_usage, ai_spending_alerts")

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
}
