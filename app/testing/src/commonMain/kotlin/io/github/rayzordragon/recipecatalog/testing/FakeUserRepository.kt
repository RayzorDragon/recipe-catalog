package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.EmailSettings
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.UserRepository

/** Keeps the signed-in user's [displayName] in memory and remembers the calls. While [error] is set, each one fails with it. */
class FakeUserRepository(var displayName: String? = null, var error: DataError? = null) : UserRepository {

    /** Every language sent, with whose it is, including those that failed. */
    val languageSaves = mutableListOf<Pair<String, String>>()

    /** Every display name sent, including those that failed; null for each time it was cleared. */
    val nameSaves = mutableListOf<String?>()

    /** How often the display name was asked for. */
    var nameLoads = 0

    /** Runs before a display name or email call answers, such as to hold it back. */
    var beforeAnswer: suspend () -> Unit = {}

    override suspend fun savePreferredLanguage(userId: String, languageTag: String) {
        languageSaves += userId to languageTag
        failIfAsked()
    }

    override suspend fun displayName(): String? {
        nameLoads++
        beforeAnswer()
        failIfAsked()
        return displayName
    }

    override suspend fun saveDisplayName(name: String): String {
        nameSaves += name
        beforeAnswer()
        failIfAsked()
        return name.trim().also { displayName = it }
    }

    override suspend fun clearDisplayName() {
        nameSaves += null
        beforeAnswer()
        failIfAsked()
        displayName = null
    }

    /** The answer to [emailSettings]; null for a server that sends no emails. */
    var emails: EmailSettings? = null

    /** Every choice sent, including those that failed. */
    val emailSaves = mutableListOf<Boolean>()

    /** How often the email settings were asked for. */
    var emailLoads = 0

    override suspend fun emailSettings(): EmailSettings? {
        emailLoads++
        beforeAnswer()
        failIfAsked()
        return emails
    }

    override suspend fun setRecipeUpdateEmails(on: Boolean): EmailSettings {
        emailSaves += on
        beforeAnswer()
        failIfAsked()
        return (emails ?: EmailSettings()).copy(recipeUpdates = on).also { emails = it }
    }

    private fun failIfAsked() {
        error?.let { throw DataException(it) }
    }
}
