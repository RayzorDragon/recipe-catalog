package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.isLanguageTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.upsert
import javax.sql.DataSource

/** What the server keeps about its users, by Firebase uid. */
interface UserRepository {
    /** The language user [id] wants to be written to in, a BCP 47 tag, or null if their app never sent one. */
    suspend fun preferredLanguage(id: String): String?

    /** Stores [languageTag] ([isLanguageTag]) as user [id]'s language, over the one before. */
    suspend fun savePreferredLanguage(id: String, languageTag: String)
}

/** The `users` table, created by the V17 migration. */
private object UsersTable : Table("users") {
    val id = text("id")
    val preferredLanguage = text("preferred_language")
    override val primaryKey = PrimaryKey(id)
}

/** [UserRepository] in PostgreSQL. The schema must already be migrated ([openDatabase]). */
class PostgresUserRepository(dataSource: DataSource) : UserRepository {

    private val database = Database.connect(dataSource)

    override suspend fun preferredLanguage(id: String): String? = query {
        UsersTable.select(UsersTable.preferredLanguage)
            .where { UsersTable.id eq id }
            .singleOrNull()
            ?.get(UsersTable.preferredLanguage)
    }

    override suspend fun savePreferredLanguage(id: String, languageTag: String) {
        query {
            UsersTable.upsert {
                it[UsersTable.id] = id
                it[preferredLanguage] = languageTag
            }
        }
    }

    // JDBC blocks, so keep it off the server's request threads.
    private suspend fun <T> query(block: () -> T): T =
        withContext(Dispatchers.IO) { transaction(database) { block() } }
}
