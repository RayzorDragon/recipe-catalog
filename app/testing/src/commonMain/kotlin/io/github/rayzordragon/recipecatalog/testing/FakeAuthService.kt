package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.AuthSubscription
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.SignInResult
import io.github.rayzordragon.recipecatalog.platform.TestAccount

/**
 * Answers every sign-in with [result] and remembers the calls. A sign-in that
 * succeeds makes its user the current one; a sign-out clears it. Observers
 * hear every change, as Firebase's listeners do; [endSession] stands in for
 * Firebase ending the session itself.
 */
class FakeAuthService(
    user: AuthUser? = null,
    var result: suspend (AuthProvider) -> SignInResult = { SignInResult.Failed },
    /** What [refreshSession] does; by default nothing, as when the account is fine. */
    var refresh: suspend FakeAuthService.() -> Unit = {},
) : AuthService {
    val signIns = mutableListOf<AuthProvider>()
    var signOuts = 0
    var refreshes = 0
    private val observers = mutableListOf<(AuthUser?) -> Unit>()

    var user: AuthUser? = user
        private set(value) {
            field = value
            observers.toList().forEach { it(value) }
        }

    /** How many observers are still subscribed. */
    val observerCount get() = observers.size

    override fun currentUser(): AuthUser? = user

    override fun observeUser(onChange: (AuthUser?) -> Unit): AuthSubscription {
        observers += onChange
        onChange(user)
        return object : AuthSubscription {
            override fun cancel() {
                observers -= onChange
            }
        }
    }

    /** The token [idToken] gives while someone is signed in. */
    var token: String? = "fake-id-token"

    override suspend fun idToken(): String? = if (user != null) token else null

    override suspend fun refreshSession() {
        refreshes++
        refresh()
    }

    override suspend fun signIn(provider: AuthProvider): SignInResult {
        signIns += provider
        return result(provider).also { if (it is SignInResult.SignedIn) user = it.user }
    }

    /** The test accounts to offer; none by default, as in a normal launch. */
    override var testAccounts: List<TestAccount> = emptyList()
    val testSignIns = mutableListOf<TestAccount>()

    /** Signs in as [account] with its name and email; its email is the user id. */
    override suspend fun signInWithTestAccount(account: TestAccount): SignInResult {
        testSignIns += account
        return SignInResult.SignedIn(AuthUser(account.email, account.name, account.email)).also { user = it.user }
    }

    override suspend fun signOut() {
        signOuts++
        user = null
    }

    /** Firebase ending the session on its own, e.g. the account was disabled. */
    fun endSession() {
        user = null
    }
}
