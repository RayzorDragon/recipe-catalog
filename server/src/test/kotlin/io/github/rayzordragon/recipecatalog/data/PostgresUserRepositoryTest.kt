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

    @Test
    fun displayName_neverSet_isNull() = runBlocking {
        val name = users.displayName("nameless")

        assertNull(name)
    }

    @Test
    fun saveDisplayName_noLanguageSent_storesOnlyTheName() = runBlocking {
        users.saveDisplayName("maria", "Maria")

        assertEquals("Maria", users.displayName("maria"))
        assertNull(users.preferredLanguage("maria"))
    }

    @Test
    fun saveDisplayName_nameSomeoneElseHas_storesItForBoth() = runBlocking {
        users.saveDisplayName("first", "Chef")

        users.saveDisplayName("second", "Chef")

        assertEquals(listOf("Chef", "Chef"), listOf("first", "second").map { users.displayName(it) })
    }

    @Test
    fun saveDisplayName_null_clearsItAndKeepsTheLanguage() = runBlocking {
        users.savePreferredLanguage("ken", "es")
        users.saveDisplayName("ken", "Ken")

        users.saveDisplayName("ken", null)

        assertNull(users.displayName("ken"))
        assertEquals("es", users.preferredLanguage("ken"))
    }

    @Test
    fun savePreferredLanguage_nameAlreadySet_keepsTheName() = runBlocking {
        users.saveDisplayName("rosa", "Rosa")

        users.savePreferredLanguage("rosa", "es")

        assertEquals("Rosa", users.displayName("rosa"))
    }

    @Test
    fun saveDisplayName_fiftyEmoji_fits() = runBlocking {
        val name = "🍰".repeat(50)

        users.saveDisplayName("baker", name)

        assertEquals(name, users.displayName("baker"))
    }
}
