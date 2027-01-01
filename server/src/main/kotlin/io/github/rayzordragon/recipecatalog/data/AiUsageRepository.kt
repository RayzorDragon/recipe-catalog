package io.github.rayzordragon.recipecatalog.data

import java.sql.Connection
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID
import javax.sql.DataSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** Whether something that costs money may start. */
sealed interface UsageDecision {
    /** It may, and counts from now on as use [id]. */
    data class Allowed(val id: UUID) : UsageDecision

    /** This user had as many in the last 24 hours as one may. */
    data object DailyLimitReached : UsageDecision

    /** This month's spending reached the limit, so nobody may. */
    data object MonthlyLimitReached : UsageDecision
}

/**
 * What one user used the AI model for in a month (RC-95).
 *
 * @param userId null for developers' commands and deleted users, together.
 * @param creditCostMicros what the uses that cost a credit cost the app's owner, in millionths of a US dollar.
 * @param otherCostMicros what the rest cost, such as translations that failed.
 */
data class UserAiUsage(val userId: String?, val credits: Long, val creditCostMicros: Long, val otherCostMicros: Long)

/** What the AI model was asked for and what it cost (RC-81). Months are in UTC, like the provider's bills. */
interface AiUsageRepository {
    /**
     * Records that user [userId] starts a translation, unless a limit is
     * reached. Requests at the same moment can't get past a limit together.
     *
     * @param userId null for a developer's command, which has no daily limit.
     * @param estimateMicros what it counts for until [setCost], in millionths of a US dollar.
     */
    suspend fun startTranslation(userId: String?, estimateMicros: Long, dailyLimit: Int, monthlyLimitMicros: Long): UsageDecision

    /** What use [id] cost after all. */
    suspend fun setCost(id: UUID, costMicros: Long)

    /** Use [id] cost nothing: it no longer counts. */
    suspend fun forget(id: UUID)

    /**
     * Use [id] gave its user what they asked for, which costs 1 credit (RC-95).
     * It comes from their free credits, or from the purchased ones when those
     * are gone (RC-97). With neither it's only counted. Charging the same use
     * again changes nothing.
     */
    suspend fun chargeCredit(id: UUID)

    /** What was used in [month], one entry per user, the one with the most credits first. */
    suspend fun usageIn(month: YearMonth): List<UserAiUsage>

    /**
     * The current month when its spending has reached [limitMicros] and the
     * owner should be told now. Null when it hasn't, when they know already,
     * or when telling them was tried less than [ALERT_RETRY] ago.
     */
    suspend fun claimAlert(limitMicros: Long): YearMonth?

    /** The owner has been told about [month]. */
    suspend fun markAlertSent(month: YearMonth, limitMicros: Long)
}

/** How long to wait before trying again to send an alert. */
val ALERT_RETRY: Duration = 10.minutes

/** [AiUsageRepository] in PostgreSQL (V25, V29). */
class PostgresAiUsageRepository(private val dataSource: DataSource) : AiUsageRepository {

    override suspend fun startTranslation(
        userId: String?,
        estimateMicros: Long,
        dailyLimit: Int,
        monthlyLimitMicros: Long,
    ): UsageDecision = dataSource.inTransaction { connection ->
        // One at a time, on every instance of the server, until this transaction ends.
        connection.prepareStatement("SELECT pg_advisory_xact_lock(hashtext('ai_usage'))").use { it.executeQuery().close() }
        when {
            connection.spentThisMonth() >= monthlyLimitMicros -> UsageDecision.MonthlyLimitReached
            userId != null && connection.translationsToday(userId) >= dailyLimit -> UsageDecision.DailyLimitReached
            else -> UsageDecision.Allowed(connection.addTranslation(userId, estimateMicros))
        }
    }

    override suspend fun setCost(id: UUID, costMicros: Long) {
        dataSource.inTransaction { connection ->
            connection.prepareStatement("UPDATE ai_usage SET cost_micros = ? WHERE id = ?").use {
                it.setLong(1, costMicros)
                it.setObject(2, id)
                it.executeUpdate()
            }
        }
    }

    override suspend fun forget(id: UUID) {
        dataSource.inTransaction { connection ->
            connection.prepareStatement("DELETE FROM ai_usage WHERE id = ?").use {
                it.setObject(1, id)
                it.executeUpdate()
            }
        }
    }

    override suspend fun chargeCredit(id: UUID) {
        dataSource.inTransaction { connection ->
            // The row lock makes a second charge of the same use wait, and then find it charged.
            val userId = connection.prepareStatement(CHARGE_USE).use {
                it.setObject(1, id)
                it.executeQuery().use { rows -> if (rows.next()) rows.getString("user_id") else null }
            } ?: return@inTransaction
            connection.prepareStatement(SPEND_CREDIT).use {
                it.setString(1, userId)
                it.executeUpdate()
            }
        }
    }

    override suspend fun usageIn(month: YearMonth): List<UserAiUsage> = dataSource.inTransaction { connection ->
        connection.prepareStatement(USAGE_BY_USER).use {
            it.setObject(1, month.startInUtc())
            it.setObject(2, month.plusMonths(1).startInUtc())
            it.executeQuery().use { rows ->
                buildList {
                    while (rows.next()) {
                        add(
                            UserAiUsage(
                                userId = rows.getString("user_id"),
                                credits = rows.getLong("credits"),
                                creditCostMicros = rows.getLong("credit_cost"),
                                otherCostMicros = rows.getLong("other_cost"),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun YearMonth.startInUtc() = atDay(1).atStartOfDay().atOffset(ZoneOffset.UTC)

    override suspend fun claimAlert(limitMicros: Long): YearMonth? = dataSource.inTransaction { connection ->
        if (connection.spentThisMonth() < limitMicros) return@inTransaction null
        connection.prepareStatement(CLAIM_ALERT).use {
            it.setLong(1, limitMicros)
            it.setLong(2, ALERT_RETRY.inWholeSeconds)
            it.executeQuery().use { rows ->
                if (rows.next()) YearMonth.from(rows.getObject("month", LocalDate::class.java)) else null
            }
        }
    }

    override suspend fun markAlertSent(month: YearMonth, limitMicros: Long) {
        dataSource.inTransaction { connection ->
            connection.prepareStatement("UPDATE ai_spending_alerts SET sent_at = now() WHERE month = ? AND limit_micros = ?").use {
                it.setObject(1, month.atDay(1))
                it.setLong(2, limitMicros)
                it.executeUpdate()
            }
        }
    }

    private fun Connection.spentThisMonth(): Long = prepareStatement(SPENT_THIS_MONTH).use {
        it.executeQuery().use { rows ->
            rows.next()
            rows.getLong(1)
        }
    }

    private fun Connection.translationsToday(userId: String): Int = prepareStatement(TRANSLATIONS_TODAY).use {
        it.setString(1, userId)
        it.executeQuery().use { rows ->
            rows.next()
            rows.getInt(1)
        }
    }

    private fun Connection.addTranslation(userId: String?, costMicros: Long): UUID =
        prepareStatement("INSERT INTO ai_usage (user_id, kind, cost_micros) VALUES (?, 'translation', ?) RETURNING id").use {
            it.setString(1, userId)
            it.setLong(2, costMicros)
            it.executeQuery().use { rows ->
                rows.next()
                rows.getObject("id", UUID::class.java)
            }
        }

    private companion object {
        const val SPENT_THIS_MONTH = """
            SELECT coalesce(sum(cost_micros), 0) FROM ai_usage
            WHERE created_at >= date_trunc('month', now(), 'UTC')
        """

        const val TRANSLATIONS_TODAY = """
            SELECT count(*) FROM ai_usage
            WHERE user_id = ? AND kind = 'translation' AND created_at > now() - interval '24 hours'
        """

        const val CHARGE_USE = "UPDATE ai_usage SET credits = 1 WHERE id = ? AND credits = 0 RETURNING user_id"

        /** One statement, so two charges at once can't both take the last free credit. */
        const val SPEND_CREDIT = """
            UPDATE credit_balances SET
                free_credits = CASE WHEN free_credits > 0 THEN free_credits - 1 ELSE 0 END,
                purchased_credits = CASE WHEN free_credits > 0 THEN purchased_credits ELSE purchased_credits - 1 END
            WHERE user_id = ? AND (free_credits > 0 OR purchased_credits > 0)
        """

        const val USAGE_BY_USER = """
            SELECT user_id, sum(credits) AS credits,
                coalesce(sum(cost_micros) FILTER (WHERE credits > 0), 0) AS credit_cost,
                coalesce(sum(cost_micros) FILTER (WHERE credits = 0), 0) AS other_cost
            FROM ai_usage
            WHERE created_at >= ? AND created_at < ?
            GROUP BY user_id
            ORDER BY sum(credits) DESC, user_id
        """

        const val CLAIM_ALERT = """
            INSERT INTO ai_spending_alerts AS alert (month, limit_micros, last_tried_at)
            VALUES ((date_trunc('month', now(), 'UTC') AT TIME ZONE 'UTC')::date, ?, now())
            ON CONFLICT (month, limit_micros) DO UPDATE SET last_tried_at = now()
            WHERE alert.sent_at IS NULL AND alert.last_tried_at <= now() - ? * interval '1 second'
            RETURNING month
        """
    }
}
