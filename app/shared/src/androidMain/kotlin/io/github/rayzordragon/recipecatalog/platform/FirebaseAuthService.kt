package io.github.rayzordragon.recipecatalog.platform

import android.app.Activity
import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.tasks.await
import java.lang.ref.WeakReference
import kotlin.coroutines.cancellation.CancellationException

/**
 * [AuthService] for Android: Google through Credential Manager, Apple through
 * Firebase's web flow in a Custom Tab, both signed in to Firebase Auth.
 *
 * Create one per process (in the `Application`): it follows the resumed
 * activity itself, because the sign-in sheets need one and Koin keeps the
 * first instance it was given.
 *
 * @param webClientId the Firebase project's web OAuth client, which Google
 * puts in the ID token's audience; `default_web_client_id` from google-services.json.
 */
class FirebaseAuthService(
    private val application: Application,
    private val webClientId: String,
) : AuthService {

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val credentials = CredentialManager.create(application)
    private var resumedActivity = WeakReference<Activity>(null)
    private var usingEmulator = false

    init {
        application.registerActivityLifecycleCallbacks(ResumedActivityTracker())
    }

    /**
     * Sends sign-ins to the local Auth Emulator at [host]:[port] instead of
     * Firebase (RC-122). Only the debug build's `AuthEmulator.kt` calls it,
     * when the app is started with the emulator flag. Firebase allows it only
     * before its first use, so call it before the UI starts; later calls in
     * the same process do nothing.
     */
    fun useEmulator(host: String, port: Int) {
        if (usingEmulator) return
        auth.useEmulator(host, port)
        usingEmulator = true
    }

    override val testAccounts: List<TestAccount>
        get() = if (usingEmulator) TEST_ACCOUNTS else emptyList()

    override suspend fun signInWithTestAccount(account: TestAccount): SignInResult {
        if (!usingEmulator) return SignInResult.Failed
        return try {
            val user = checkNotNull(auth.signInWithEmailAndPassword(account.email, account.password).await().user)
            SignInResult.SignedIn(user.toAuthUser())
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseNetworkException) {
            // Usually the emulator isn't running.
            SignInResult.NoConnection
        } catch (e: Exception) {
            SignInResult.Failed
        }
    }

    override fun currentUser(): AuthUser? = auth.currentUser?.toAuthUser()

    override fun observeUser(onChange: (AuthUser?) -> Unit): AuthSubscription {
        // Firebase calls it on the main thread: now, and on every sign-in and sign-out.
        val listener = FirebaseAuth.AuthStateListener { onChange(it.currentUser?.toAuthUser()) }
        auth.addAuthStateListener(listener)
        return object : AuthSubscription {
            override fun cancel() = auth.removeAuthStateListener(listener)
        }
    }

    override suspend fun refreshSession() {
        val user = auth.currentUser ?: return
        try {
            user.reload().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            // Deleted, disabled, or its sign-in revoked.
            signOut()
        } catch (e: Exception) {
            // Offline or Firebase unreachable: keep the session.
        }
    }

    override suspend fun idToken(): String? {
        val user = auth.currentUser ?: return null
        return try {
            user.getIdToken(false).await().token
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Offline with an expired token, or the account was ended: no token.
            null
        }
    }

    override suspend fun signIn(provider: AuthProvider): SignInResult {
        val activity = resumedActivity.get() ?: return SignInResult.Failed
        return try {
            val user = when (provider) {
                AuthProvider.Google -> signInWithGoogle(activity)
                AuthProvider.Apple -> signInWithApple(activity)
            }
            SignInResult.SignedIn(user.toAuthUser())
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            cancelled()
        } catch (e: FirebaseAuthException) {
            if (e.errorCode == "ERROR_WEB_CONTEXT_CANCELED") cancelled() else failure()
        } catch (e: FirebaseNetworkException) {
            SignInResult.NoConnection
        } catch (e: Exception) {
            failure()
        }
    }

    override suspend fun signOut() {
        auth.signOut()
        try {
            // Lets the next Google sign-in offer every account again.
            credentials.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            // Firebase has already signed out; the saved choice only affects the next sheet.
        }
    }

    private suspend fun signInWithGoogle(activity: Activity): FirebaseUser {
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val credential = credentials
            .getCredential(activity, GetCredentialRequest(listOf(option)))
            .credential
        check(credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unexpected credential type ${credential.type}"
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        return signInToFirebase(GoogleAuthProvider.getCredential(idToken, null))
    }

    private suspend fun signInWithApple(activity: Activity): FirebaseUser {
        val provider = OAuthProvider.newBuilder("apple.com")
            .setScopes(listOf("email", "name"))
            .build()
        // If Android ended the app while the Custom Tab was open, the result waits here.
        val result = auth.pendingAuthResult?.await()
            ?: auth.startActivityForSignInWithProvider(activity, provider).await()
        return checkNotNull(result.user)
    }

    private suspend fun signInToFirebase(credential: AuthCredential): FirebaseUser =
        checkNotNull(auth.signInWithCredential(credential).await().user)

    /** The sheets report being offline in different ways, so ask the system. */
    private fun failure(): SignInResult = if (isOnline()) SignInResult.Failed else SignInResult.NoConnection

    /**
     * Offline, Google's sheet shows its own network error and then reports a
     * cancel when it is closed, so the app says why too.
     */
    private fun cancelled(): SignInResult = if (isOnline()) SignInResult.Cancelled else SignInResult.NoConnection

    private fun isOnline(): Boolean {
        val connectivity = application.getSystemService(ConnectivityManager::class.java)
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    private fun FirebaseUser.toAuthUser() = AuthUser(
        id = uid,
        name = displayName?.takeIf { it.isNotBlank() },
        email = email?.takeIf { it.isNotBlank() }
            ?: providerData.firstNotNullOfOrNull { info -> info.email?.takeIf { it.isNotBlank() } },
    )

    private inner class ResumedActivityTracker : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            resumedActivity = WeakReference(activity)
        }

        override fun onActivityPaused(activity: Activity) {
            // Keep it: the sign-in sheet pauses the activity that opened it.
        }

        override fun onActivityDestroyed(activity: Activity) {
            if (resumedActivity.get() === activity) resumedActivity = WeakReference(null)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    }
}
