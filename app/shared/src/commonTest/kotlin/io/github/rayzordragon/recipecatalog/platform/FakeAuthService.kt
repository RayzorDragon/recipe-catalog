package io.github.rayzordragon.recipecatalog.platform

/**
 * Answers every sign-in with [result] and remembers the calls. A sign-in that
 * succeeds makes its user the current one; a sign-out clears it.
 */
class FakeAuthService(
    var user: AuthUser? = null,
    var result: suspend (AuthProvider) -> SignInResult = { SignInResult.Failed },
) : AuthService {
    val signIns = mutableListOf<AuthProvider>()
    var signOuts = 0

    override fun currentUser(): AuthUser? = user

    override suspend fun signIn(provider: AuthProvider): SignInResult {
        signIns += provider
        return result(provider).also { if (it is SignInResult.SignedIn) user = it.user }
    }

    override suspend fun signOut() {
        signOuts++
        user = null
    }
}
