package io.github.rayzordragon.recipecatalog.service

/**
 * An email to one person (RC-42).
 *
 * @property unsubscribeUrl stops this kind of email. Email apps show their own
 *   unsubscribe button for it, which calls it with POST.
 */
data class Email(val to: String, val subject: String, val text: String, val html: String, val unsubscribeUrl: String)

/** How sending an [Email] went. */
enum class EmailResult {
    /** The provider has it and delivers it. */
    Sent,

    /** The provider will never take this email, so trying again is no use. */
    Rejected,

    /** Anything else, such as the provider being down: worth trying again. */
    Failed,
}

/** Hands emails to an email provider. */
fun interface EmailSender {
    /**
     * Sends [email]. Reports failures instead of throwing. Calls with the same
     * [key] within a day send it once, so one without an answer can be repeated.
     */
    suspend fun send(email: Email, key: String): EmailResult
}
