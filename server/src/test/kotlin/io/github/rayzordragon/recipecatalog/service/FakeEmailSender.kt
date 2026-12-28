package io.github.rayzordragon.recipecatalog.service

/** Remembers what was [sent], by key, and answers with [result]. */
class FakeEmailSender(var result: EmailResult = EmailResult.Sent) : EmailSender {
    val sent = mutableListOf<Pair<String, Email>>()

    override suspend fun send(email: Email, key: String): EmailResult {
        sent += key to email
        return result
    }
}
