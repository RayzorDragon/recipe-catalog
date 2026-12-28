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

    /** The name user [id] chose to show others (RC-129), or null if they haven't set one. */
    suspend fun displayName(id: String): String?

    /** Stores [name] (already checked and normalized) as user [id]'s display name, or clears it when null. */
    suspend fun saveDisplayName(id: String, name: String?)
}

/** The `users` table, created by the V17 migration; V22 added the display name. */
internal object UsersTable : Table("users") {
    val id = text("id")
    val preferredLanguage = text("preferred_language").nullable()
    val displayName = text("display_name").nullable()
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
            UsersTable.upsert(onUpdateExclude = listOf(UsersTable.displayName)) {
                it[UsersTable.id] = id
                it[preferredLanguage] = languageTag
            }
        }
    }

    override suspend fun displayName(id: String): String? = query { displayNameOf(id) }

    override suspend fun saveDisplayName(id: String, name: String?) {
        query {
            UsersTable.upsert(onUpdateExclude = listOf(UsersTable.preferredLanguage)) {
                it[UsersTable.id] = id
                it[displayName] = name
            }
        }
    }

    // JDBC blocks, so keep it off the server's request threads.
    private suspend fun <T> query(block: () -> T): T =
        withContext(Dispatchers.IO) { transaction(database) { block() } }
}

/** User [id]'s display name (RC-129), or null. Call it inside a transaction. */
internal fun displayNameOf(id: String): String? =
    UsersTable.select(UsersTable.displayName)
        .where { UsersTable.id eq id }
        .singleOrNull()
        ?.get(UsersTable.displayName)
