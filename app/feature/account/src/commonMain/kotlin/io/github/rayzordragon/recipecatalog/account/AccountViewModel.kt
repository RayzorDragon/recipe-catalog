package io.github.rayzordragon.recipecatalog.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.NotificationRepository
import io.github.rayzordragon.recipecatalog.data.UserRepository
import io.github.rayzordragon.recipecatalog.displayNameError
import io.github.rayzordragon.recipecatalog.displayNameMessage
import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.SignInResult
import io.github.rayzordragon.recipecatalog.platform.TestAccount
import kotlinx.coroutines.Job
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
 * @property testAccounts the Auth Emulator accounts to offer when signed out;
 *   only in a debug build started with the emulator flag (RC-122).
 * @property displayName the signed-in user's display name (RC-129); empty when signed out.
 * @property mentionNotifications the signed-in user hasn't decided about notifications on this phone yet (RC-41).
 */
data class AccountUiState(
    val user: AuthUser? = null,
    val busy: Boolean = false,
    val error: SignInError? = null,
    val testAccounts: List<TestAccount> = emptyList(),
    val displayName: DisplayNameUiState = DisplayNameUiState(),
    val mentionNotifications: Boolean = false,
)

/**
 * The name others see on the signed-in user's recipes (RC-129).
 *
 * @property text what's in the field.
 * @property saved the name the server has, or null when none is set.
 * @property loading the saved name is being fetched; there's no field yet.
 * @property loadError why it couldn't be fetched; there's no field, only a retry.
 * @property saving a save or removal is under way.
 * @property fieldError what's wrong with [text], until it changes.
 * @property error why the last save or removal failed for another reason.
 * @property notice what was just done, until the next change.
 */
data class DisplayNameUiState(
    val text: String = "",
    val saved: String? = null,
    val loading: Boolean = false,
    val loadError: DataError? = null,
    val saving: Boolean = false,
    val fieldError: FieldError? = null,
    val error: DataError? = null,
    val notice: DisplayNameNotice? = null,
)

/** What to confirm after a display name change. */
enum class DisplayNameNotice { Saved, Removed }

/** Why a sign-in failed; the screen picks the message. */
enum class SignInError { NoConnection, Failed }

class AccountViewModel(
    private val authService: AuthService,
    private val users: UserRepository,
    private val notifications: NotificationRepository,
) : ViewModel() {

    private val testAccounts = authService.testAccounts
    private val _uiState = MutableStateFlow(AccountUiState(user = authService.currentUser(), testAccounts = testAccounts))
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    /** Whose display name the state holds, and the request about it under way. */
    private var nameOwnerId: String? = null
    private var nameRequest: Job? = null

    /** Follows whether that user has decided about notifications. */
    private var notificationChoice: Job? = null

    // Follows the session, so the screen shows signed out when Firebase ends it.
    // A sign-in or sign-out under way sets the state itself when it finishes.
    private val userSubscription = authService.observeUser { user ->
        if (!_uiState.value.busy) {
            _uiState.update { it.copy(user = user) }
            followUser(user)
        }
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
    fun signIn(provider: AuthProvider) = signInWith { authService.signIn(provider) }

    /** Signs in to the Auth Emulator as [account]. Ignored while another attempt is under way. */
    fun signInWithTestAccount(account: TestAccount) = signInWith { authService.signInWithTestAccount(account) }

    private fun signInWith(attempt: suspend () -> SignInResult) {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val result = try {
                attempt()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SignInResult.Failed
            }
            _uiState.update {
                when (result) {
                    is SignInResult.SignedIn ->
                        it.copy(user = result.user, busy = false, error = null)
                    SignInResult.Cancelled -> it.copy(busy = false)
                    SignInResult.NoConnection -> it.copy(busy = false, error = SignInError.NoConnection)
                    SignInResult.Failed -> it.copy(busy = false, error = SignInError.Failed)
                }
            }
            followUser(_uiState.value.user)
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
            _uiState.value = AccountUiState(testAccounts = testAccounts)
            followUser(null)
        }
    }

    /** Drops what belongs to one user and loads the next one's when someone else signs in, or no one is. */
    private fun followUser(user: AuthUser?) {
        if (user?.id == nameOwnerId) return
        nameOwnerId = user?.id
        nameRequest?.cancel()
        updateName { DisplayNameUiState() }
        followNotificationChoiceOf(user)
        if (user != null) loadDisplayName()
    }

    private fun followNotificationChoiceOf(user: AuthUser?) {
        notificationChoice?.cancel()
        _uiState.update { it.copy(mentionNotifications = false) }
        if (user == null) return
        notificationChoice = viewModelScope.launch {
            notifications.recipeUpdates(user.id).collect { choice ->
                _uiState.update { it.copy(mentionNotifications = choice == null) }
            }
        }
    }

    /** The user has seen that there are notifications: they stay off, and the screen won't mention them again. */
    fun dismissNotifications() {
        val userId = _uiState.value.user?.id ?: return
        if (!_uiState.value.mentionNotifications) return
        viewModelScope.launch {
            try {
                notifications.setRecipeUpdates(userId, false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The file couldn't be written: the screen mentions them again.
            }
        }
    }

    /** Fetches the display name, at first and after a failed try. */
    fun loadDisplayName() {
        updateName { DisplayNameUiState(loading = true) }
        requestName(onError = { copy(loading = false, loadError = it) }) {
            val name = users.displayName()
            updateName { DisplayNameUiState(text = name.orEmpty(), saved = name) }
        }
    }

    fun changeDisplayName(text: String) =
        updateName { it.copy(text = text, fieldError = null, error = null, notice = null) }

    /** Stores the name in the field, unless there's something wrong with it. */
    fun saveDisplayName() {
        val name = _uiState.value.displayName
        if (name.saving) return
        val problem = displayNameError(name.text)
        if (problem != null) {
            val error = FieldError("displayName", problem, displayNameMessage(problem))
            updateName { it.copy(fieldError = error, error = null, notice = null) }
            return
        }
        updateName { it.copy(saving = true, fieldError = null, error = null, notice = null) }
        requestName(onError = { failedSave(it) }) {
            val stored = users.saveDisplayName(name.text)
            updateName { DisplayNameUiState(text = stored, saved = stored, notice = DisplayNameNotice.Saved) }
        }
    }

    /** Clears the display name, so the user's recipes show none. */
    fun removeDisplayName() {
        if (_uiState.value.displayName.saving) return
        updateName { it.copy(saving = true, fieldError = null, error = null, notice = null) }
        requestName(onError = { failedSave(it) }) {
            users.clearDisplayName()
            updateName { DisplayNameUiState(notice = DisplayNameNotice.Removed) }
        }
    }

    private fun DisplayNameUiState.failedSave(error: DataError): DisplayNameUiState {
        val fieldError = (error as? DataError.Invalid)?.errors?.firstOrNull()
        return copy(saving = false, fieldError = fieldError, error = error.takeIf { fieldError == null })
    }

    private fun requestName(onError: DisplayNameUiState.(DataError) -> DisplayNameUiState, request: suspend () -> Unit) {
        nameRequest = viewModelScope.launch {
            try {
                request()
            } catch (e: DataException) {
                updateName { it.onError(e.error) }
            }
        }
    }

    private fun updateName(change: (DisplayNameUiState) -> DisplayNameUiState) =
        _uiState.update { it.copy(displayName = change(it.displayName)) }
}
