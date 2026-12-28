package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.data.EmailRepository
import io.github.rayzordragon.recipecatalog.data.QueuedEmail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import java.net.URI
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * How long to wait after each failed try. Together they stay under the 24 hours
 * the provider remembers an email's key, so a repeat never arrives twice.
 */
internal val RETRY_DELAYS = listOf(1.minutes, 5.minutes, 15.minutes, 1.hours, 3.hours, 6.hours, 12.hours)

/**
 * What sending emails needs (RC-42).
 *
 * @param publicUrl the server's own address on the internet, for unsubscribe links.
 */
class EmailConfig(val sender: EmailSender, publicUrl: String) {
    private val publicUrl = publicUrl.trimEnd('/')

    /** Where [token]'s owner stops "Recipe updates" emails; `routes/UnsubscribeRoutes.kt` answers it. */
    fun unsubscribeUrl(token: String) = "$publicUrl/unsubscribe/recipe-updates?token=$token"

    companion object {
        private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.Email")

        /**
         * Reads `RESEND_API_KEY`, `EMAIL_FROM` and `PUBLIC_URL`. Null, so no
         * emails are sent or offered, unless all three are set: the rest of
         * the server works without it.
         */
        fun fromEnvironment(env: (String) -> String? = System::getenv): EmailConfig? {
            val names = listOf("RESEND_API_KEY", "EMAIL_FROM", "PUBLIC_URL")
            val values = names.map { env(it)?.trim()?.ifEmpty { null } }
            if (values.any { it == null }) {
                log.info("Emails are off: {} not set", names.filterIndexed { i, _ -> values[i] == null }.joinToString())
                return null
            }
            val (apiKey, from, publicUrl) = values.filterNotNull()
            if (runCatching { URI(publicUrl) }.getOrNull()?.let { it.scheme in listOf("https", "http") && it.host != null } != true) {
                log.warn("Emails are off: PUBLIC_URL must be an address like https://api.example.com")
                return null
            }
            log.info("Emails are on")
            return EmailConfig(ResendEmailSender(apiKey, from), publicUrl)
        }
    }
}

/**
 * Sends the emails waiting in [emails], retrying the ones that fail for about
 * a day. They wait in the database, so a restart or an outage loses none.
 */
class EmailOutbox(private val emails: EmailRepository, private val config: EmailConfig) {
    private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.Email")
    private val wakeUps = Channel<Unit>(Channel.CONFLATED)

    /** Sends what's due now and then keeps looking: at once after [wake], otherwise every minute, for retries. */
    fun start(scope: CoroutineScope): Job = scope.launch {
        while (isActive) {
            try {
                sendDue()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Such as the database being away. The emails are still in it.
                log.error("Couldn't go through the emails to send", e)
            }
            withTimeoutOrNull(1.minutes) { wakeUps.receive() }
        }
    }

    /** Something may have been queued. */
    fun wake() {
        wakeUps.trySend(Unit)
    }

    /** Tries every email that's due, once. */
    suspend fun sendDue() {
        while (true) {
            // Longer than a send can take; it only counts when the server stops halfway.
            val email = emails.claimDue(retryAfter = 5.minutes) ?: return
            when (config.sender.send(recipeUpdateEmail(email, config.unsubscribeUrl(email.unsubscribeToken)), key = "${email.id}")) {
                EmailResult.Sent -> emails.markSent(email.id)
                EmailResult.Rejected -> giveUp(email)
                EmailResult.Failed -> {
                    val delay = RETRY_DELAYS.getOrNull(email.attempts - 1)
                    if (delay == null) giveUp(email) else emails.retryLater(email.id, delay)
                }
            }
        }
    }

    private suspend fun giveUp(email: QueuedEmail) {
        emails.giveUp(email.id)
        log.error("Gave up on email {} after {} tries; it's kept in email_outbox", email.id, email.attempts)
    }
}
