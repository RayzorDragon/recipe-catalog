package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.RecipeReference
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.sql.Connection
import java.util.Base64
import java.util.UUID
import javax.sql.DataSource
import kotlin.time.Duration

/** Who gets notifications by email, and the emails waiting to be sent (RC-42). */
interface EmailRepository {
    /** Whether user [userId] gets "Recipe updates" by email. */
    suspend fun recipeUpdates(userId: String): Boolean

    /** Sends user [userId]'s "Recipe updates" to [address], also when they went to another one before. */
    suspend fun turnOnRecipeUpdates(userId: String, address: String)

    /** Sends user [userId]'s emails to [address] from now on; does nothing if they get none. */
    suspend fun updateAddress(userId: String, address: String)

    /** Stops them, drops the ones still waiting, and forgets the address. */
    suspend fun turnOffRecipeUpdates(userId: String)

    /** Like [turnOffRecipeUpdates], for whoever's emails carry [token]. False when it's nobody's. */
    suspend fun unsubscribeFromRecipeUpdates(token: String): Boolean

    /**
     * The next email that's due, or null when none is. It counts as tried, and
     * no other call returns it for [retryAfter], so an email isn't lost when
     * the server stops while sending it.
     */
    suspend fun claimDue(retryAfter: Duration): QueuedEmail?

    /** The provider has email [id]: forgets it. */
    suspend fun markSent(id: UUID)

    /** Has [claimDue] return email [id] again after [delay]. */
    suspend fun retryLater(id: UUID, delay: Duration)

    /** Stops trying to send email [id], and keeps it for [KEEP_FAILED_DAYS] days to look into. */
    suspend fun giveUp(id: UUID)
}

/** How long emails that couldn't be sent are kept. */
const val KEEP_FAILED_DAYS = 30

/**
 * An email to send.
 *
 * @property attempts how often it has been tried, this time included.
 */
data class QueuedEmail(
    val id: UUID,
    val address: String,
    val unsubscribeToken: String,
    val content: RecipeUpdateContent,
    val attempts: Int,
)

/**
 * What a "Recipe updates" email is about: the edited recipe's [title] and the
 * person's recipes that use it, by title. With a [removalDate] the recipe
 * wasn't edited but goes away after that day, such as `2027-01-31` (RC-40).
 */
@Serializable
data class RecipeUpdateContent(val title: String, val usedBy: List<RecipeReference>, val removalDate: String? = null)

/** Puts a "Recipe updates" email for user [userId] in the outbox, in the caller's transaction. */
internal fun Connection.queueRecipeUpdate(userId: String, content: RecipeUpdateContent) {
    prepareStatement("INSERT INTO email_outbox (user_id, kind, content) VALUES (?, 'recipe-updates', ?::jsonb)").use {
        it.setString(1, userId)
        it.setString(2, Json.encodeToString(content))
        it.executeUpdate()
    }
}

/** [EmailRepository] in PostgreSQL (V24). */
class PostgresEmailRepository(private val dataSource: DataSource) : EmailRepository {

    override suspend fun recipeUpdates(userId: String): Boolean = dataSource.inTransaction { connection ->
        connection.prepareStatement("SELECT 1 FROM email_settings WHERE user_id = ? AND recipe_updates").use {
            it.setString(1, userId)
            it.executeQuery().use { rows -> rows.next() }
        }
    }

    override suspend fun turnOnRecipeUpdates(userId: String, address: String) {
        dataSource.inTransaction { connection ->
            connection.prepareStatement(TURN_ON).use {
                it.setString(1, userId)
                it.setString(2, address)
                it.setString(3, newToken())
                it.executeUpdate()
            }
        }
    }

    override suspend fun updateAddress(userId: String, address: String) {
        dataSource.inTransaction { connection ->
            connection.prepareStatement("UPDATE email_settings SET address = ? WHERE user_id = ? AND address <> ?").use {
                it.setString(1, address)
                it.setString(2, userId)
                it.setString(3, address)
                it.executeUpdate()
            }
        }
    }

    override suspend fun turnOffRecipeUpdates(userId: String) {
        dataSource.inTransaction { it.turnOff(userId) }
    }

    override suspend fun unsubscribeFromRecipeUpdates(token: String): Boolean = dataSource.inTransaction { connection ->
        val userId = connection.prepareStatement("SELECT user_id FROM email_settings WHERE unsubscribe_token = ?").use {
            it.setString(1, token)
            it.executeQuery().use { rows -> if (rows.next()) rows.getString(1) else null }
        }
        if (userId != null) connection.turnOff(userId)
        userId != null
    }

    override suspend fun claimDue(retryAfter: Duration): QueuedEmail? = dataSource.inTransaction { connection ->
        connection.prepareStatement(CLAIM).use {
            it.setLong(1, retryAfter.inWholeSeconds)
            it.executeQuery().use { rows ->
                if (!rows.next()) return@use null
                QueuedEmail(
                    id = rows.getObject("id", UUID::class.java),
                    address = rows.getString("address"),
                    unsubscribeToken = rows.getString("unsubscribe_token"),
                    content = Json.decodeFromString(rows.getString("content")),
                    attempts = rows.getInt("attempts"),
                )
            }
        }
    }

    override suspend fun markSent(id: UUID) {
        dataSource.inTransaction { connection ->
            connection.prepareStatement("DELETE FROM email_outbox WHERE id = ?").use {
                it.setObject(1, id)
                it.executeUpdate()
            }
        }
    }

    override suspend fun retryLater(id: UUID, delay: Duration) {
        dataSource.inTransaction { connection ->
            connection.prepareStatement("UPDATE email_outbox SET next_attempt_at = now() + ? * interval '1 second' WHERE id = ?").use {
                it.setLong(1, delay.inWholeSeconds)
                it.setObject(2, id)
                it.executeUpdate()
            }
        }
    }

    override suspend fun giveUp(id: UUID) {
        dataSource.inTransaction { connection ->
            connection.prepareStatement("UPDATE email_outbox SET failed_at = now() WHERE id = ?").use {
                it.setObject(1, id)
                it.executeUpdate()
            }
            connection.prepareStatement("DELETE FROM email_outbox WHERE failed_at < now() - ? * interval '1 day'").use {
                it.setInt(1, KEEP_FAILED_DAYS)
                it.executeUpdate()
            }
        }
    }

    private fun Connection.turnOff(userId: String) {
        // Another kind of email would keep the address for as long as it's on.
        prepareStatement("UPDATE email_settings SET recipe_updates = false, address = NULL WHERE user_id = ?").use {
            it.setString(1, userId)
            it.executeUpdate()
        }
        prepareStatement("DELETE FROM email_outbox WHERE user_id = ? AND kind = 'recipe-updates'").use {
            it.setString(1, userId)
            it.executeUpdate()
        }
    }

    /** 256 random bits, so nobody can guess someone else's. */
    private fun newToken(): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))

    private companion object {
        val random = SecureRandom()

        const val TURN_ON = """
            INSERT INTO email_settings (user_id, address, recipe_updates, unsubscribe_token) VALUES (?, ?, true, ?)
            ON CONFLICT (user_id) DO UPDATE SET address = EXCLUDED.address, recipe_updates = true
        """

        // SKIP LOCKED: two servers at once each get their own email instead of waiting for each other.
        const val CLAIM = """
            WITH due AS (
                SELECT o.id FROM email_outbox o JOIN email_settings s USING (user_id)
                WHERE o.failed_at IS NULL AND o.next_attempt_at <= now() AND s.address IS NOT NULL
                ORDER BY o.next_attempt_at
                LIMIT 1
                FOR UPDATE OF o SKIP LOCKED
            )
            UPDATE email_outbox o
            SET attempts = o.attempts + 1, next_attempt_at = now() + ? * interval '1 second'
            FROM due, email_settings s
            WHERE o.id = due.id AND s.user_id = o.user_id
            RETURNING o.id, o.content, o.attempts, s.address, s.unsubscribe_token
        """
    }
}
