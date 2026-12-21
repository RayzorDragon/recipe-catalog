package io.github.rayzordragon.recipecatalog.platform

/**
 * Signs the user in with Apple or Google through Firebase Auth (ADR 1, tier 1).
 * Each platform implements it with its own SDKs: Kotlin with Credential
 * Manager on Android (`androidMain`), Swift with AuthenticationServices and
 * GoogleSignIn on iOS (`app/iosApp/iosApp/Platform/`). The platform entry
 * point passes it to `App`.
 *
 * Implementations report failures as a [SignInResult] instead of throwing.
 */
interface AuthService {
    /**
     * The signed-in user, or null. Firebase keeps the session between launches
     * itself (the Keychain on iOS, app-private storage on Android); this code
     * never stores or logs a token.
     */
    fun currentUser(): AuthUser?

    /**
     * Calls [onChange] with the current user now and again whenever someone
     * signs in or out, including when Firebase ends the session itself. Call
     * [AuthSubscription.cancel] to stop.
     */
    fun observeUser(onChange: (AuthUser?) -> Unit): AuthSubscription

    /**
     * Checks the account with Firebase. If it was deleted or disabled, or its
     * sign-in revoked, signs out (observers hear about it). Offline, or if
     * Firebase can't be reached, it keeps the session as it is.
     */
    suspend fun refreshSession()

    /**
     * The signed-in user's Firebase ID token, to send to the server on writes
     * (RC-45). Firebase refreshes it when it's about to expire. Null when
     * signed out, or when a fresh token can't be had (offline with an expired
     * one); the server then answers 401. Never stored or logged.
     */
    suspend fun idToken(): String?

    /** Shows the provider's sign-in sheet and signs in to Firebase with the result. */
    suspend fun signIn(provider: AuthProvider): SignInResult

    /**
     * The Auth Emulator's [TEST_ACCOUNTS] when a debug build was started with
     * the emulator flag (RC-122), otherwise none. Release builds never offer any.
     */
    val testAccounts: List<TestAccount>

    /** Signs in to the Auth Emulator as [account], one of [testAccounts]. */
    suspend fun signInWithTestAccount(account: TestAccount): SignInResult

    /** Signs out of Firebase and clears the provider's saved credential state. */
    suspend fun signOut()
}

/** Stops the updates from [AuthService.observeUser]. */
interface AuthSubscription {
    fun cancel()
}

/** A sign-in method offered on the Account screen. */
enum class AuthProvider { Apple, Google }

/**
 * Who is signed in, as far as the app needs to know. Apple shares the name only
 * on the first sign-in and may hide the email behind a relay address, so
 * either can be missing.
 *
 * @param id the Firebase user id. Stays on the device: it keeps each user's
 *   unsaved drafts apart (RC-53) and is never shown or sent.
 */
data class AuthUser(val id: String, val name: String?, val email: String?)

/** How a sign-in attempt ended. */
sealed interface SignInResult {
    data class SignedIn(val user: AuthUser) : SignInResult

    /** The user closed the sign-in sheet; not an error. */
    data object Cancelled : SignInResult

    /** The device is offline, or the provider or Firebase couldn't be reached. */
    data object NoConnection : SignInResult

    /** Anything else went wrong; trying again may help. */
    data object Failed : SignInResult
}
