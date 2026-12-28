package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.RecipeReference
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
     *
     * With [byEmail], people who get "Recipe updates" by email are told too
     * (RC-42), with or without a phone. Their emails go in the outbox in the
     * same step, so none is lost if the server stops right after.
     */
    suspend fun claimUpdateNotices(recipeId: String, byEmail: Boolean = false): List<UpdateNotice>
}

/**
 * One person to tell about an edited recipe.
 *
 * @property recipes their recipes that use it, by title.
 * @property tokens their phones; none for someone who only gets emails.
 */
data class UpdateNotice(val userId: String, val recipes: List<RecipeReference>, val tokens: List<String>)

/** [DeviceRepository] in PostgreSQL (V23). Plain SQL, since claiming is one statement Exposed can't write. */
class PostgresDeviceRepository(private val dataSource: DataSource) : DeviceRepository {

    override suspend fun register(userId: String, token: String) = dataSource.inTransaction { connection ->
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

    override suspend fun unregister(token: String) = dataSource.inTransaction { connection ->
        connection.prepareStatement("DELETE FROM user_devices WHERE token = ?").use {
            it.setString(1, token)
            it.executeUpdate()
        }
        Unit
    }

    override suspend fun claimUpdateNotices(recipeId: String, byEmail: Boolean): List<UpdateNotice> = dataSource.inTransaction { connection ->
        val recipes = LinkedHashMap<String, LinkedHashSet<RecipeReference>>()
        val tokens = HashMap<String, LinkedHashSet<String>>()
        connection.prepareStatement(CLAIM).use { statement ->
            statement.setString(1, recipeId)
            statement.setBoolean(2, byEmail)
            statement.setString(3, recipeId)
            statement.setString(4, recipeId)
            statement.executeQuery().use { rows ->
                while (rows.next()) {
                    val userId = rows.getString("user_id")
                    recipes.getOrPut(userId, ::LinkedHashSet) += RecipeReference(rows.getString("id"), rows.getString("title"))
                    val phones = tokens.getOrPut(userId, ::LinkedHashSet)
                    rows.getString("token")?.let { phones += it }
                }
            }
        }
        if (byEmail && recipes.isNotEmpty()) connection.queueEmails(recipeId, recipes)
        recipes.map { (userId, theirs) -> UpdateNotice(userId, theirs.toList(), tokens.getValue(userId).toList()) }
    }

    /** Queues an email for each user in [recipes] who gets them, about the edited recipe [editedId]. */
    private fun Connection.queueEmails(editedId: String, recipes: Map<String, Set<RecipeReference>>) {
        val title = prepareStatement("SELECT title FROM recipes WHERE id = ?").use {
            it.setString(1, editedId)
            it.executeQuery().use { rows -> if (rows.next()) rows.getString(1) else return }
        }
        // FOR SHARE: someone unsubscribing right now is either left out or has this email dropped too.
        val byEmail = prepareStatement("SELECT user_id FROM email_settings WHERE recipe_updates AND user_id = ANY (?) FOR SHARE").use {
            it.setArray(1, createArrayOf("text", recipes.keys.toTypedArray()))
            it.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
        }
        byEmail.forEach { queueRecipeUpdate(it, RecipeUpdateContent(title, recipes.getValue(it).toList())) }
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
                  AND (r.owner_id IN (SELECT user_id FROM user_devices)
                    OR (? AND r.owner_id IN (SELECT user_id FROM email_settings WHERE recipe_updates)))
                  AND r.owner_id IS DISTINCT FROM (SELECT owner_id FROM recipes WHERE id = ?)
            ), claimed AS (
                INSERT INTO recipe_update_notices AS notice (recipe_id, user_id, sent_at)
                SELECT DISTINCT ?, user_id, now() FROM affected
                ON CONFLICT (recipe_id, user_id) DO UPDATE SET sent_at = now()
                WHERE notice.sent_at <= now() - interval '1 hour'
                RETURNING user_id
            )
            SELECT a.user_id, a.id, a.title, d.token
            FROM affected a JOIN claimed USING (user_id) LEFT JOIN user_devices d USING (user_id)
            ORDER BY a.user_id, a.title, a.id, d.registered_at, d.token
        """
    }
}
