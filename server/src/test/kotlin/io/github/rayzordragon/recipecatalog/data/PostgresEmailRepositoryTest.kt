package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.RecipeReference
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.*
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** Runs against a real Postgres in Docker, emptied before each test. */
class PostgresEmailRepositoryTest {

    companion object {
        private val postgres = PostgreSQLContainer("postgres:18").apply { start() }
        private val dataSource = openDatabase(DatabaseConfig(postgres.jdbcUrl, postgres.username, postgres.password))

        @JvmStatic
        @AfterClass
        fun stopPostgres() {
            dataSource.close()
            postgres.stop()
        }
    }

    private val emails = PostgresEmailRepository(dataSource)
    private val content = RecipeUpdateContent("Pastry Cream", listOf(RecipeReference("tart", "Tart")))

    @BeforeTest
    fun emptyTables() = execute("TRUNCATE email_settings CASCADE")

    private fun execute(sql: String) {
        dataSource.connection.use { connection -> connection.createStatement().use { it.execute(sql) } }
    }

    private fun textOf(sql: String): String? = dataSource.connection.use { connection ->
        connection.createStatement().use { it.executeQuery(sql).use { rows -> if (rows.next()) rows.getString(1) else null } }
    }

    private suspend fun queueFor(userId: String) {
        emails.turnOnRecipeUpdates(userId, "$userId@example.com")
        dataSource.inTransaction { it.queueRecipeUpdate(userId, content) }
    }

    @Test
    fun turnOnRecipeUpdates_newUser_isOnForThemOnly() = runBlocking {
        emails.turnOnRecipeUpdates("ada", "ada@example.com")

        val on = listOf("ada", "grace").map { emails.recipeUpdates(it) }

        assertEquals(listOf(true, false), on)
    }

    @Test
    fun turnOffRecipeUpdates_emailWaiting_dropsItAndForgetsTheAddress() = runBlocking {
        queueFor("ada")

        emails.turnOffRecipeUpdates("ada")

        assertFalse(emails.recipeUpdates("ada"))
        assertNull(textOf("SELECT address FROM email_settings"))
        assertEquals("0", textOf("SELECT count(*) FROM email_outbox"))
    }

    @Test
    fun updateAddress_onlyOneGetsEmails_changesOnlyTheirs() = runBlocking {
        queueFor("ada")
        emails.turnOnRecipeUpdates("grace", "grace@example.com")
        emails.turnOffRecipeUpdates("grace")

        listOf("ada", "grace", "nobody").forEach { emails.updateAddress(it, "new@example.com") }

        assertEquals("new@example.com", emails.claimDue(1.minutes)?.address)
        assertEquals("1", textOf("SELECT count(address) FROM email_settings"))
    }

    @Test
    fun unsubscribeFromRecipeUpdates_tokenFromAnEarlierEmail_stillWorksAfterTurningOnAgain() = runBlocking {
        queueFor("ada")
        queueFor("grace")
        val token = checkNotNull(textOf("SELECT unsubscribe_token FROM email_settings WHERE user_id = 'ada'"))
        emails.turnOffRecipeUpdates("ada")
        emails.turnOnRecipeUpdates("ada", "ada@example.com")

        val found = emails.unsubscribeFromRecipeUpdates(token)

        assertTrue(found)
        assertEquals(listOf(false, true), listOf("ada", "grace").map { emails.recipeUpdates(it) })
    }

    @Test
    fun unsubscribeFromRecipeUpdates_unknownToken_changesNothing() = runBlocking {
        emails.turnOnRecipeUpdates("ada", "ada@example.com")

        val found = listOf("", "wrong").map { emails.unsubscribeFromRecipeUpdates(it) }

        assertEquals(listOf(false, false), found)
        assertTrue(emails.recipeUpdates("ada"))
    }

    @Test
    fun claimDue_serverStoppedWhileSending_returnsItAgainAfterTheWait() = runBlocking {
        queueFor("ada")
        val first = emails.claimDue(5.minutes)
        val meanwhile = emails.claimDue(5.minutes)
        execute("UPDATE email_outbox SET next_attempt_at = next_attempt_at - interval '5 minutes'")

        val second = emails.claimDue(5.minutes)

        assertNull(meanwhile)
        assertEquals(first?.copy(attempts = 2), second)
        assertEquals(content, second?.content)
    }

    @Test
    fun claimDue_severalAtOnce_returnsEachEmailOnce() = runBlocking {
        repeat(5) { queueFor("ada") }

        val claimed = List(8) { async { emails.claimDue(5.minutes) } }.awaitAll().filterNotNull()

        // Two at the same moment may pick the same one, and then one of them gets none.
        assertEquals(claimed.size, claimed.map { it.id }.toSet().size)
        assertTrue(claimed.isNotEmpty())
    }

    @Test
    fun markSent_claimedEmail_removesOnlyThatOne() = runBlocking {
        queueFor("ada")
        queueFor("grace")
        val sent = checkNotNull(emails.claimDue(0.minutes))

        emails.markSent(sent.id)

        assertEquals("1", textOf("SELECT count(*) FROM email_outbox"))
        assertNotEquals(sent.address, emails.claimDue(1.minutes)?.address)
    }

    @Test
    fun retryLater_anHour_waitsThatLong() = runBlocking {
        queueFor("ada")
        val email = checkNotNull(emails.claimDue(1.minutes))

        emails.retryLater(email.id, 1.hours)

        assertEquals("t", textOf("SELECT next_attempt_at BETWEEN now() + interval '59 minutes' AND now() + interval '61 minutes' FROM email_outbox"))
    }

    @Test
    fun giveUp_oldFailures_keepsThisOneAndDropsThose() = runBlocking {
        queueFor("ada")
        execute("UPDATE email_outbox SET failed_at = now() - interval '31 days'")
        queueFor("grace")
        val email = checkNotNull(emails.claimDue(0.minutes))

        emails.giveUp(email.id)

        assertNull(emails.claimDue(1.minutes))
        assertEquals("${email.id}", textOf("SELECT string_agg(id::text, ',') FROM email_outbox"))
    }
}
