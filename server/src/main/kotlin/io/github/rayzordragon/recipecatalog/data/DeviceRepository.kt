package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.RecipeReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection
import javax.sql.DataSource

/** The most phones kept per user; registering another drops the one registered longest ago. */
const val MAX_DEVICES_PER_USER = 20

/** The phones that get notifications (RC-41), and who is due one. */
interface DeviceRepository {
    /** Sends user [userId]'s notifications to the phone with [token], and no longer anyone else's. */
    suspend fun register(userId: String, token: String)

    /** Stops notifications to the phone with [token]; does nothing if it isn't registered. */
    suspend fun unregister(token: String)

    /**
     * Who to tell that recipe [recipeId] was edited: the owners of recipes that
     * use it as an ingredient, except the edited recipe's own owner and people
     * without a registered phone. Someone told about the same recipe less than
     * an hour ago is left out, and the ones returned count as told, so two
     * calls at once never return the same person.
     */
    suspend fun claimUpdateNotices(recipeId: String): List<UpdateNotice>
}

/**
 * One person to tell about an edited recipe.
 *
 * @property recipes their recipes that use it, by title.
 * @property tokens their phones.
 */
data class UpdateNotice(val userId: String, val recipes: List<RecipeReference>, val tokens: List<String>)

/** [DeviceRepository] in PostgreSQL (V23). Plain SQL, since claiming is one statement Exposed can't write. */
class PostgresDeviceRepository(private val dataSource: DataSource) : DeviceRepository {

    override suspend fun register(userId: String, token: String) = transaction { connection ->
        connection.prepareStatement(REGISTER).use {
            it.setString(1, token)
            it.setString(2, userId)
            it.executeUpdate()
        }
        connection.prepareStatement(DROP_OLDEST).use {
            it.setString(1, userId)
            it.setInt(2, MAX_DEVICES_PER_USER)
            it.executeUpdate()
        }
        Unit
    }

    override suspend fun unregister(token: String) = transaction { connection ->
        connection.prepareStatement("DELETE FROM user_devices WHERE token = ?").use {
            it.setString(1, token)
            it.executeUpdate()
        }
        Unit
    }

    override suspend fun claimUpdateNotices(recipeId: String): List<UpdateNotice> = transaction { connection ->
        connection.prepareStatement(CLAIM).use { statement ->
            statement.setString(1, recipeId)
            statement.setString(2, recipeId)
            statement.setString(3, recipeId)
            statement.executeQuery().use { rows ->
                val recipes = LinkedHashMap<String, LinkedHashSet<RecipeReference>>()
                val tokens = HashMap<String, LinkedHashSet<String>>()
                while (rows.next()) {
                    val userId = rows.getString("user_id")
                    recipes.getOrPut(userId, ::LinkedHashSet) += RecipeReference(rows.getString("id"), rows.getString("title"))
                    tokens.getOrPut(userId, ::LinkedHashSet) += rows.getString("token")
                }
                recipes.map { (userId, theirs) -> UpdateNotice(userId, theirs.toList(), tokens.getValue(userId).toList()) }
            }
        }
    }

    // JDBC blocks, so keep it off the server's request threads.
    private suspend fun <T> transaction(block: (Connection) -> T): T = withContext(Dispatchers.IO) {
        dataSource.connection.use { connection ->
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

    private companion object {
        const val REGISTER = """
            INSERT INTO user_devices (token, user_id) VALUES (?, ?)
            ON CONFLICT (token) DO UPDATE SET user_id = EXCLUDED.user_id, registered_at = now()
        """

        const val DROP_OLDEST = """
            DELETE FROM user_devices WHERE token IN (
                SELECT token FROM user_devices WHERE user_id = ? ORDER BY registered_at DESC, token OFFSET ?
            )
        """

        const val CLAIM = """
            WITH affected AS (
                SELECT r.owner_id AS user_id, r.id, r.title
                FROM recipes r
                WHERE EXISTS (SELECT 1 FROM recipe_ingredients i WHERE i.recipe_id = r.id AND i.linked_recipe_id = ?)
                  AND r.owner_id IN (SELECT user_id FROM user_devices)
                  AND r.owner_id IS DISTINCT FROM (SELECT owner_id FROM recipes WHERE id = ?)
            ), claimed AS (
                INSERT INTO recipe_update_notices AS notice (recipe_id, user_id, sent_at)
                SELECT DISTINCT ?, user_id, now() FROM affected
                ON CONFLICT (recipe_id, user_id) DO UPDATE SET sent_at = now()
                WHERE notice.sent_at <= now() - interval '1 hour'
                RETURNING user_id
            )
            SELECT a.user_id, a.id, a.title, d.token
            FROM affected a JOIN claimed USING (user_id) JOIN user_devices d USING (user_id)
            ORDER BY a.user_id, a.title, a.id, d.registered_at, d.token
        """
    }
}
