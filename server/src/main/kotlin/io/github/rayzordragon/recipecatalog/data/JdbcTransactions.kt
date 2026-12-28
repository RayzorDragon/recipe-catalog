package io.github.rayzordragon.recipecatalog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection
import javax.sql.DataSource

/** Runs [block] in one transaction, off the server's request threads since JDBC blocks. */
internal suspend fun <T> DataSource.inTransaction(block: (Connection) -> T): T = withContext(Dispatchers.IO) {
    connection.use { connection ->
        connection.autoCommit = false
        try {
            block(connection).also { connection.commit() }
        } catch (e: Exception) {
            connection.rollback()
            throw e
        } finally {
            connection.autoCommit = true
        }
    }
}
