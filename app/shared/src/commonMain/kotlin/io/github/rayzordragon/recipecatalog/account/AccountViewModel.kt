package io.github.rayzordragon.recipecatalog.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.SignInResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * What the Account screen shows.
 *
 * @property user who is signed in, or null when signed out.
 * @property busy a sign-in or sign-out is under way; the buttons are disabled.
 * @property error why the last sign-in failed, until the next attempt.
 */
data class AccountUiState(
    val user: AuthUser? = null,
    val busy: Boolean = false,
    val error: SignInError? = null,
)

/** Why a sign-in failed; the screen picks the message. */
enum class SignInError { NoConnection, Failed }

class AccountViewModel(private val authService: AuthService) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountUiState(user = authService.currentUser()))
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    // Follows the session, so the screen shows signed out when Firebase ends it.
    // A sign-in or sign-out under way sets the state itself when it finishes.
    private val userSubscription = authService.observeUser { user ->
        _uiState.update { if (it.busy) it else it.copy(user = user) }
    }

    init {
        // Catches an account deleted, disabled or revoked since the last launch.
        viewModelScope.launch {
            try {
                authService.refreshSession()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep the session; the next check can try again.
            }
        }
    }

    override fun onCleared() {
        userSubscription.cancel()
    }

    /** Signs in with [provider]. Ignored while another attempt is under way. */
    fun signIn(provider: AuthProvider) {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val result = try {
                authService.signIn(provider)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SignInResult.Failed
            }
            _uiState.update {
                when (result) {
                    is SignInResult.SignedIn -> AccountUiState(user = result.user)
                    SignInResult.Cancelled -> it.copy(busy = false)
                    SignInResult.NoConnection -> it.copy(busy = false, error = SignInError.NoConnection)
                    SignInResult.Failed -> it.copy(busy = false, error = SignInError.Failed)
                }
            }
        }
    }

    /** Signs out. The screen shows the signed-out state even if clearing the provider's state fails. */
    fun signOut() {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                authService.signOut()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Firebase has already dropped the session; nothing to show.
            }
            _uiState.value = AccountUiState()
        }
    }
}
