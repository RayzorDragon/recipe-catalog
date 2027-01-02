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

    /**
     * The recipes that are going away (RC-40) and that nobody was told about
     * yet, with who to tell: the same people as for [claimUpdateNotices], but
     * without its hourly limit. They count as told, so each is returned once.
     * [byEmail] works as it does there.
     */
    suspend fun claimRemovalAnnouncements(byEmail: Boolean = false): List<RemovalAnnouncement>
}

/** That [recipe] goes away after [removalDate], such as `2027-01-31`, for the people in [notices]. */
data class RemovalAnnouncement(val recipe: RecipeReference, val removalDate: String, val notices: List<UpdateNotice>)

/**
 * One person to tell about an edited recipe, or one that's going away.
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
        connection.notices(CLAIM, recipeId, byEmail, recipeId, recipeId).also { notices ->
            if (byEmail && notices.isNotEmpty()) connection.titleOf(recipeId)?.let { connection.queueEmails(notices, it) }
        }
    }

    override suspend fun claimRemovalAnnouncements(byEmail: Boolean): List<RemovalAnnouncement> = dataSource.inTransaction { connection ->
        val removals = connection.prepareStatement(CLAIM_REMOVALS).use { statement ->
            statement.executeQuery().use { rows ->
                buildList { while (rows.next()) add(RecipeReference(rows.getString("id"), rows.getString("title")) to rows.getString("removal_date")) }
            }
        }
        removals.map { (recipe, date) ->
            val notices = connection.notices(AFFECTED_BY_REMOVAL, recipe.id, byEmail, recipe.id)
            if (byEmail) connection.queueEmails(notices, recipe.title, removalDate = date)
            RemovalAnnouncement(recipe, date, notices)
        }
    }

    /** The people [sql] finds, with their recipes and phones. */
    private fun Connection.notices(sql: String, vararg parameters: Any): List<UpdateNotice> {
        val recipes = LinkedHashMap<String, LinkedHashSet<RecipeReference>>()
        val tokens = HashMap<String, LinkedHashSet<String>>()
        prepareStatement(sql).use { statement ->
            parameters.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.executeQuery().use { rows ->
                while (rows.next()) {
                    val userId = rows.getString("user_id")
                    recipes.getOrPut(userId, ::LinkedHashSet) += RecipeReference(rows.getString("id"), rows.getString("title"))
                    val phones = tokens.getOrPut(userId, ::LinkedHashSet)
                    rows.getString("token")?.let { phones += it }
                }
            }
        }
        return recipes.map { (userId, theirs) -> UpdateNotice(userId, theirs.toList(), tokens.getValue(userId).toList()) }
    }

    private fun Connection.titleOf(recipeId: String): String? = prepareStatement("SELECT title FROM recipes WHERE id = ?").use {
        it.setString(1, recipeId)
        it.executeQuery().use { rows -> if (rows.next()) rows.getString(1) else null }
    }

    /** Queues an email for each person in [notices] who gets them, about the recipe [title]: edited, or going away after [removalDate]. */
    private fun Connection.queueEmails(notices: List<UpdateNotice>, title: String, removalDate: String? = null) {
        // FOR SHARE: someone unsubscribing right now is either left out or has this email dropped too.
        val byEmail = prepareStatement("SELECT user_id FROM email_settings WHERE recipe_updates AND user_id = ANY (?) FOR SHARE").use {
            it.setArray(1, createArrayOf("text", notices.map { notice -> notice.userId }.toTypedArray()))
            it.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
        }
        notices.filter { it.userId in byEmail }.forEach { queueRecipeUpdate(it.userId, RecipeUpdateContent(title, it.recipes, removalDate)) }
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

        /** Recipes that link to one, whose owners are someone else and get notifications. Takes its id, whether emails count, and its id again. */
        const val AFFECTED = """
            SELECT r.owner_id AS user_id, r.id, r.title
            FROM recipes r
            WHERE EXISTS (SELECT 1 FROM recipe_ingredients i WHERE i.recipe_id = r.id AND i.linked_recipe_id = ?)
              AND (r.owner_id IN (SELECT user_id FROM user_devices)
                OR (? AND r.owner_id IN (SELECT user_id FROM email_settings WHERE recipe_updates)))
              AND r.owner_id IS DISTINCT FROM (SELECT owner_id FROM recipes WHERE id = ?)
        """

        const val CLAIM = """
            WITH affected AS ($AFFECTED), claimed AS (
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

        const val CLAIM_REMOVALS = """
            UPDATE recipe_removals x SET announced = true
            FROM recipes r
            WHERE r.id = x.recipe_id AND NOT x.announced
            RETURNING r.id, r.title, x.removal_date::text AS removal_date
        """

        const val AFFECTED_BY_REMOVAL = """
            SELECT a.user_id, a.id, a.title, d.token
            FROM ($AFFECTED) a LEFT JOIN user_devices d USING (user_id)
            ORDER BY a.user_id, a.title, a.id, d.registered_at, d.token
        """
    }
}
