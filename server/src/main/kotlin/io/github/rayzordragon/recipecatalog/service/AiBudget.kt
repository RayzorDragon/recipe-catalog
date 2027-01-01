package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.data.AiUsageRepository
import io.github.rayzordragon.recipecatalog.data.UsageDecision
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.math.BigDecimal
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** How many new translations one user may ask for in 24 hours. */
const val DAILY_TRANSLATIONS = 20

/** One US dollar in the unit costs are kept in, millionths of a dollar. */
const val MICROS_PER_DOLLAR = 1_000_000L

/**
 * What a request counts for until its cost is known, and for good when it never
 * is, such as when the connection drops: 1 cent, more than most translations cost.
 */
const val ESTIMATED_COST_MICROS = MICROS_PER_DOLLAR / 100

private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.AiBudget")

/**
 * @param monthlyLimitMicros what the AI model may cost in a month, in millionths of a US dollar.
 * @param alertEmail where the app's owner is told that it was reached. Never log it.
 */
class AiBudgetConfig(val monthlyLimitMicros: Long = DEFAULT_LIMIT_MICROS, val alertEmail: String? = null) {
    companion object {
        const val DEFAULT_LIMIT_MICROS = 5 * MICROS_PER_DOLLAR

        /** The most `AI_MONTHLY_LIMIT_USD` can be: more is surely a typing mistake. */
        private val MAX_DOLLARS = BigDecimal(1_000)

        /** Reads `AI_MONTHLY_LIMIT_USD`, such as `5` or `7.50`, and `ALERT_EMAIL`. */
        fun fromEnvironment(env: (String) -> String? = System::getenv) = AiBudgetConfig(
            monthlyLimitMicros = limitFrom(env("AI_MONTHLY_LIMIT_USD")),
            alertEmail = env("ALERT_EMAIL")?.trim()?.ifEmpty { null },
        )

        /** Something else than an amount gives the default, so a typing mistake neither lifts the limit nor stops the server. */
        private fun limitFrom(value: String?): Long {
            if (value.isNullOrBlank()) return DEFAULT_LIMIT_MICROS
            val dollars = value.trim().toBigDecimalOrNull()?.takeIf { it >= BigDecimal.ZERO && it <= MAX_DOLLARS }
            if (dollars == null) {
                log.warn("AI_MONTHLY_LIMIT_USD must be a number of dollars from 0 to {}, such as 5; using {}", MAX_DOLLARS, dollars(DEFAULT_LIMIT_MICROS))
                return DEFAULT_LIMIT_MICROS
            }
            return dollars.multiply(BigDecimal(MICROS_PER_DOLLAR)).toLong()
        }
    }
}

/**
 * Keeps what the AI model costs within bounds (RC-81): [DAILY_TRANSLATIONS] per
 * user, and a month's limit for everyone together. The app's owner gets an
 * email when that one is reached.
 *
 * A request is let through while spending is under the limit, so the ones
 * running at that moment can take it a little over.
 *
 * @param emails null when the server sends no emails; it's then only logged.
 * @param scope where the alert is sent, so nobody waits for it.
 */
class AiBudget(
    private val usage: AiUsageRepository,
    private val config: AiBudgetConfig,
    private val emails: EmailSender?,
    private val scope: CoroutineScope,
) {
    /** Asks whether user [userId] may start a translation; if so, [finish] must follow. */
    suspend fun startTranslation(userId: String?): UsageDecision {
        val decision = usage.startTranslation(userId, ESTIMATED_COST_MICROS, DAILY_TRANSLATIONS, config.monthlyLimitMicros)
        // Also here, in case telling the owner failed before or the limit was lowered.
        if (decision == UsageDecision.MonthlyLimitReached) alertOwner()
        return decision
    }

    /** Use [id] is over and cost [costMicros]. One that was free doesn't count towards the user's limit either. */
    suspend fun finish(id: UUID, costMicros: Long) {
        try {
            if (costMicros == 0L) usage.forget(id) else usage.setCost(id, costMicros)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // It keeps counting as the estimate. The translation is paid for, so it's still saved.
            log.error("Couldn't record what a request to the AI model cost: {} micros", costMicros, e)
        }
        alertOwner()
    }

    /** Use [id] gave its user a new translation, which costs them 1 credit, a free one first (RC-97). Nobody is refused for lack of credits yet. */
    suspend fun chargeCredit(id: UUID) {
        try {
            usage.chargeCredit(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The user has their translation; it's then free for them.
            log.error("Couldn't record the credit for a request to the AI model", e)
        }
    }

    /** Tells the owner if the month's limit is reached and they haven't been told. */
    private fun alertOwner() {
        // No spending allowed at all: they turned it off themselves.
        if (config.monthlyLimitMicros == 0L) return
        scope.launch {
            try {
                val month = usage.claimAlert(config.monthlyLimitMicros) ?: return@launch
                log.warn("AI spending reached this month's limit of {}: new translations are paused", dollars(config.monthlyLimitMicros))
                if (emails == null || config.alertEmail == null) return@launch
                val email = spendingLimitEmail(config.alertEmail, month, config.monthlyLimitMicros)
                if (emails.send(email, key = "ai-limit-$month-${config.monthlyLimitMicros}") == EmailResult.Sent) {
                    usage.markAlertSent(month, config.monthlyLimitMicros)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Couldn't tell the owner about the AI spending limit", e)
            }
        }
    }
}

/**
 * The email to the app's owner. It says the same every time for one month and
 * limit: the provider refuses a repeat that differs from the first.
 */
internal fun spendingLimitEmail(to: String, month: YearMonth, limitMicros: Long): Email {
    val resumes = month.plusMonths(1).atDay(1).format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US))
    val paragraphs = listOf(
        "New recipe translations are paused. This month's AI spending reached the limit of ${dollars(limitMicros)}.",
        "They start again on $resumes (UTC). Translations that were already made can still be read.",
        "To allow more this month, raise AI_MONTHLY_LIMIT_USD on the server and restart it.",
    )
    return Email(
        to = to,
        subject = "Recipe Catalog: new translations are paused",
        text = paragraphs.joinToString("\n\n", postfix = "\n"),
        html = paragraphs.joinToString("", "<!DOCTYPE html><html lang=\"en\"><body>", "</body></html>") { "<p>$it</p>" },
        // Not a subscription: whoever runs the server set the address.
        unsubscribeUrl = null,
    )
}

/** Such as `$5.00`. */
private fun dollars(micros: Long): String = "$" + String.format(Locale.US, "%.2f", micros.toDouble() / MICROS_PER_DOLLAR)
