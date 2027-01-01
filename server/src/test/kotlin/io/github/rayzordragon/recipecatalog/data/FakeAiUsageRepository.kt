package io.github.rayzordragon.recipecatalog.data

import java.time.YearMonth
import java.util.UUID

/** Keeps uses in memory and has no limits of its own: [refusal] says who is refused, and why. */
class FakeAiUsageRepository(var refusal: (userId: String?) -> UsageDecision? = { null }) : AiUsageRepository {
    data class Use(val userId: String?, val costMicros: Long, val credits: Int = 0)

    val uses = linkedMapOf<UUID, Use>()

    /** The alert that's due, until it's marked sent. */
    var alert: YearMonth? = null

    /** Whether recording a cost fails, as when the database is away. */
    var broken = false

    override suspend fun startTranslation(userId: String?, estimateMicros: Long, dailyLimit: Int, monthlyLimitMicros: Long): UsageDecision =
        refusal(userId) ?: UsageDecision.Allowed(UUID.randomUUID().also { uses[it] = Use(userId, estimateMicros) })

    override suspend fun setCost(id: UUID, costMicros: Long) {
        check(!broken) { "Broken" }
        uses[id] = uses.getValue(id).copy(costMicros = costMicros)
    }

    override suspend fun forget(id: UUID) {
        uses -= id
    }

    override suspend fun chargeCredit(id: UUID) {
        check(!broken) { "Broken" }
        uses[id] = uses.getValue(id).copy(credits = 1)
    }

    /** Every use, as if all were in [month]. */
    override suspend fun usageIn(month: YearMonth): List<UserAiUsage> = uses.values.groupBy { it.userId }.map { (userId, uses) ->
        val (charged, free) = uses.partition { it.credits > 0 }
        UserAiUsage(userId, charged.sumOf { it.credits }.toLong(), charged.sumOf { it.costMicros }, free.sumOf { it.costMicros })
    }

    override suspend fun claimAlert(limitMicros: Long): YearMonth? = alert

    override suspend fun markAlertSent(month: YearMonth, limitMicros: Long) {
        alert = null
    }
}
