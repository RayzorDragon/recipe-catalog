package io.github.rayzordragon.recipecatalog.data

import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.*

/** Runs against a real Postgres in Docker, one database for the class: each test uses its own user. */
class PostgresUserRepositoryTest {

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

    private val users = PostgresUserRepository(dataSource)

    @Test
    fun preferredLanguage_neverSent_isNull() = runBlocking {
        val language = users.preferredLanguage("new-user")

        assertNull(language)
    }

    @Test
    fun savePreferredLanguage_firstTime_storesIt() = runBlocking {
        users.savePreferredLanguage("ada", "es-PR")

        assertEquals("es-PR", users.preferredLanguage("ada"))
    }

    @Test
    fun savePreferredLanguage_again_replacesOnlyThatUsers() = runBlocking {
        users.savePreferredLanguage("grace", "en")
        users.savePreferredLanguage("linus", "fil")

        users.savePreferredLanguage("grace", "fr")

        assertEquals(listOf("fr", "fil"), listOf("grace", "linus").map { users.preferredLanguage(it) })
    }
}
