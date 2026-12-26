package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.UserRepository
import io.github.rayzordragon.recipecatalog.platform.AppLanguage
import io.github.rayzordragon.recipecatalog.platform.AuthService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

/**
 * Keeps the signed-in user's `preferredLanguage` on the server the same as the
 * app's language (RC-73). It belongs to no screen, so the app root runs it.
 */
class PreferredLanguageSync(
    private val authService: AuthService,
    private val appLanguage: AppLanguage,
    private val users: UserRepository,
) {
    /**
     * Sends the language now if someone is signed in, and whenever someone
     * signs in, until cancelled. The app runs it each time it comes to the
     * foreground: a language change restarts the app or its activity, or
     * happens in the phone's settings, so that also catches every change.
     */
    suspend fun run() {
        signedInUserIds().collectLatest { userId ->
            val language = languageTagOf(appLanguage.current())
            if (userId == null || language == null) return@collectLatest
            try {
                users.savePreferredLanguage(userId, language)
            } catch (_: DataException) {
                // The user didn't ask for this, so there's nothing to tell them.
                // It's sent the next time the app comes to the foreground.
            }
        }
    }

    private fun signedInUserIds() = callbackFlow {
        val subscription = authService.observeUser { trySend(it?.id) }
        awaitClose { subscription.cancel() }
    }.distinctUntilChanged()
}

/** Koin definitions of the app root itself (ADR 4). */
val appModule = module {
    singleOf(::PreferredLanguageSync)
}
