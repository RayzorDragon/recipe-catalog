package io.github.rayzordragon.recipecatalog.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.availableLanguages
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.DraftRepository
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.platform.AppLanguage
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.platform.LanguageNames
import io.github.rayzordragon.recipecatalog.platform.ShareService
import io.github.rayzordragon.recipecatalog.platform.label
import io.github.rayzordragon.recipecatalog.platform.recipeLanguageFor
import io.github.rayzordragon.recipecatalog.showIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid

/** What the recipe detail screen shows. */
sealed interface RecipeDetailUiState {
    data object Loading : RecipeDetailUiState

    /**
     * [recipe] as stored, shown at [scale] (RC-26). The screen scales what it
     * shows; [recipe] itself never changes. [language] is the recipe's
     * language by name (RC-108), or null when the phone knows no name for it.
     * [availableLanguages] are all the languages it can be read in, its own
     * first (RC-74), without any the phone can't name. [translation] is about
     * reading it in the reader's own language (RC-76), or null when there's
     * nothing to offer. [copy] is where making the reader's own copy is (RC-43), and
     * [linkedCopy] where saving a copy of a linked recipe that's going away is
     * (RC-40), or null when nobody asked for one. [removal] is where deleting
     * one's own recipe is (RC-54). [shown] and [shownLanguage] are what the screen
     * shows: the translation once there is one, unless the reader chose the
     * original.
     */
    data class Success(
        val recipe: Recipe,
        val scale: RecipeScale = RecipeScale.ONE,
        val language: LanguageLabel? = null,
        val availableLanguages: List<LanguageLabel> = emptyList(),
        val translation: TranslationState? = null,
        val copy: CopyState = CopyState.Idle,
        val linkedCopy: LinkedCopyState? = null,
        val removal: RemovalState = RemovalState.Idle,
    ) : RecipeDetailUiState {
        private val translated = (translation as? TranslationState.Ready)?.takeIf { !it.showingOriginal }?.text?.showIn(recipe)
        val shown: Recipe = translated ?: recipe
        val shownLanguage: LanguageLabel? = if (translated != null) translation?.language else language

        /** False for an older version (RC-120): a link always opens the latest, not what's on screen. */
        val canBeShared: Boolean get() = recipe.newerVersion == null
    }

    /**
     * Loading failed because of [error], for example [DataError.NotFound] when
     * the recipe was removed. The screen picks a localized message for it.
     */
    data class Error(val error: DataError) : RecipeDetailUiState
}

/**
 * Loads the recipe with [recipeId] and exposes it as [uiState]: its latest
 * version, or [version] when that's set (RC-120). Starts loading
 * when created, at [RecipeScale.ONE]; the scale lasts as long as this
 * ViewModel, so it resets when the cook leaves the recipe. Loading by id, not taking the recipe from the list, lets the
 * screen come back after process death and open from a link later (ADR 5).
 * When the repository reports a change, such as an edit of this recipe
 * (RC-46), it loads the recipe again in place, keeping the scale.
 *
 * A recipe in another language than the reader's ([AppLanguage.current]) can
 * be translated (RC-76), only when the reader asks: a new translation costs money.
 */
class RecipeDetailViewModel(
    private val recipeId: String,
    private val version: Int?,
    private val repository: RecipeRepository,
    private val languageNames: LanguageNames,
    private val appLanguage: AppLanguage,
    private val authService: AuthService,
    private val shareService: ShareService,
    private val drafts: DraftRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<RecipeDetailUiState>(RecipeDetailUiState.Loading)
    val uiState: StateFlow<RecipeDetailUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var translateJob: Job? = null

    /** The key of the next copy (RC-43): kept while tries fail, so a retry never makes a second copy. */
    private var copyKey = newCopyKey()
    private var userId = authService.currentUser()?.id

    private val userSubscription = authService.observeUser(::userChanged)

    init {
        load()
        viewModelScope.launch { repository.changes.collect { refresh() } }
    }

    /** Shows the loaded recipe at [scale]. Does nothing until the recipe has loaded. */
    fun scaleTo(scale: RecipeScale) {
        _uiState.update { state -> if (state is RecipeDetailUiState.Success) state.copy(scale = scale) else state }
    }

    /** Opens the phone's share sheet with a link to the recipe, under the title on screen (RC-44). */
    fun share() {
        val state = _uiState.value as? RecipeDetailUiState.Success ?: return
        if (state.canBeShared) shareService.shareRecipe(recipeId, state.shown.title)
    }

    /** Names the recipe's language again, after the app's language changed while this was open (RC-66). */
    fun refreshLanguageNames() {
        _uiState.update { state ->
            if (state is RecipeDetailUiState.Success) state.showing(state.recipe) else state
        }
    }

    /**
     * Gets the recipe in the reader's language and shows it. The original
     * stays on screen meanwhile, and after a failure.
     */
    fun translate() {
        val state = _uiState.value as? RecipeDetailUiState.Success ?: return
        val language = state.translation?.language ?: return
        if (state.translation is TranslationState.InProgress || state.translation is TranslationState.Ready) return
        updateTranslation { TranslationState.InProgress(language) }
        translateJob = viewModelScope.launch {
            try {
                val text = repository.getTranslation(recipeId, language.tag)
                show(text, language)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                val signedOut = e.error == DataError.Unauthorized && authService.currentUser() == null
                updateTranslation {
                    when {
                        !it.isWaitingFor(language) -> it
                        signedOut -> TranslationState.NeedsSignIn(language)
                        else -> TranslationState.Failed(language, e.error)
                    }
                }
            }
        }
    }

    /**
     * Back from signing in, the reader can ask for the translation or the copy
     * again. The recipe may turn out to be their own, so it's loaded again:
     * only the server knows.
     */
    private fun userChanged(user: AuthUser?) {
        if (user?.id == userId) return
        userId = user?.id
        if (user != null) {
            updateTranslation { if (it is TranslationState.NeedsSignIn) TranslationState.Offered(it.language) else it }
            updateCopy { if (it == CopyState.NeedsSignIn) CopyState.Idle else it }
        }
        viewModelScope.launch { refresh() }
    }

    /**
     * Makes the reader's own copy of the recipe (RC-43). Once it's stored the
     * state is [CopyState.Copied], and the app opens the copy.
     */
    fun copyRecipe() {
        val state = _uiState.value as? RecipeDetailUiState.Success ?: return
        if (!state.recipe.canBeCopied() || state.copy == CopyState.InProgress || state.copy is CopyState.Copied) return
        updateCopy { CopyState.InProgress }
        viewModelScope.launch {
            try {
                val copy = repository.copyRecipe(recipeId, copyKey)
                copyKey = newCopyKey()
                updateCopy { CopyState.Copied(copy.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                val signedOut = e.error == DataError.Unauthorized && authService.currentUser() == null
                updateCopy { if (signedOut) CopyState.NeedsSignIn else CopyState.Failed(e.error) }
            }
        }
    }

    /** The app has opened the copy; back here, the reader can make another. */
    fun copyOpened() = updateCopy { if (it is CopyState.Copied) CopyState.Idle else it }

    /**
     * Saves the cook's own copy of [linkedId], a recipe this one is made from
     * and that's going away, and has this recipe use the copy (RC-40).
     */
    fun saveLinkedCopy(linkedId: String) {
        val state = _uiState.value as? RecipeDetailUiState.Success ?: return
        if (!state.recipe.canEdit || state.linkedCopy?.inProgress == true) return
        _uiState.value = state.copy(linkedCopy = LinkedCopyState(linkedId))
        viewModelScope.launch {
            try {
                val changed = repository.saveLinkedCopy(recipeId, linkedId)
                // The rest comes with the refresh that the change starts.
                updateSuccess { it.showing(it.recipe.copy(ingredients = changed.ingredients, version = changed.version)).copy(linkedCopy = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                updateSuccess { it.copy(linkedCopy = LinkedCopyState(linkedId, e.error)) }
            }
        }
    }

    /** Opens the question whether to delete the cook's own recipe (RC-54). */
    fun askToDelete() = updateSuccess { if (it.recipe.canBeDeleted()) it.copy(removal = RemovalState.Asking()) else it }

    /** Closes that question, unless the recipe is being deleted already. */
    fun cancelDelete() = updateSuccess {
        if (it.removal is RemovalState.Asking && !it.removal.inProgress) it.copy(removal = RemovalState.Idle) else it
    }

    /**
     * Deletes the recipe, as the open question said it would: at once, or after
     * 30 days when other people's recipes use it. Once it's gone the state is
     * [RemovalState.Deleted], and the app closes the recipe.
     */
    fun delete() {
        val state = _uiState.value as? RecipeDetailUiState.Success ?: return
        val asking = state.removal as? RemovalState.Asking ?: return
        if (asking.inProgress || !state.recipe.canBeDeleted()) return
        _uiState.value = state.copy(removal = RemovalState.Asking(inProgress = true))
        viewModelScope.launch {
            try {
                val pending = repository.deleteRecipe(recipeId, withNotice = state.recipe.usedByOthers)
                if (pending == null) {
                    // An edit of it that was never saved has nothing left to go to.
                    userId?.let { drafts.deleteDraft(it, recipeId) }
                    updateSuccess { it.copy(removal = RemovalState.Deleted) }
                } else {
                    updateSuccess { it.showing(it.recipe.copy(removalDate = pending.removalDate)).copy(removal = RemovalState.Idle) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                updateSuccess { it.copy(removal = RemovalState.Asking(error = e.error)) }
            }
        }
    }

    /** Keeps the cook's recipe, which is waiting to be deleted, after all (RC-54). */
    fun keep() {
        val state = _uiState.value as? RecipeDetailUiState.Success ?: return
        if (!state.recipe.canEdit || state.recipe.removalDate == null || state.removal == RemovalState.Keeping) return
        _uiState.value = state.copy(removal = RemovalState.Keeping)
        viewModelScope.launch {
            try {
                repository.keepRecipe(recipeId)
                updateSuccess { it.showing(it.recipe.copy(removalDate = null)).copy(removal = RemovalState.Idle) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                updateSuccess { it.copy(removal = RemovalState.KeepFailed(e.error)) }
            }
        }
    }

    private fun updateSuccess(change: (RecipeDetailUiState.Success) -> RecipeDetailUiState.Success) {
        _uiState.update { state -> if (state is RecipeDetailUiState.Success) change(state) else state }
    }

    private fun updateCopy(change: (CopyState) -> CopyState) {
        _uiState.update { state -> if (state is RecipeDetailUiState.Success) state.copy(copy = change(state.copy)) else state }
    }

    /** Switches between the original and the translation, once there is one (RC-79). */
    fun showOriginal(original: Boolean) {
        updateTranslation { if (it is TranslationState.Ready) it.copy(showingOriginal = original) else it }
    }

    override fun onCleared() {
        userSubscription.cancel()
    }

    /** Shows [text], loading the recipe again first when it was edited since it was opened. */
    private suspend fun show(text: TranslatedRecipe, language: LanguageLabel) {
        val open = (_uiState.value as? RecipeDetailUiState.Success)?.recipe ?: return
        val recipe = if (text.recipeVersion == open.version) open else repository.getRecipe(recipeId, version)
        if (text.showIn(recipe) == null) throw DataException(DataError.Server)
        _uiState.update { state ->
            if (state !is RecipeDetailUiState.Success || state.translation?.isWaitingFor(language) != true) return@update state
            val languages = (recipe.translationLanguages + language.tag).distinct().sorted()
            state.showing(recipe.copy(translationLanguages = languages))
                .copy(translation = TranslationState.Ready(language, text))
        }
    }

    /** False once the reader's language changed, so an answer for the old one is dropped. */
    private fun TranslationState.isWaitingFor(wanted: LanguageLabel) =
        this is TranslationState.InProgress && language.tag == wanted.tag

    private fun updateTranslation(change: (TranslationState) -> TranslationState) {
        _uiState.update { state ->
            if (state is RecipeDetailUiState.Success) state.copy(translation = state.translation?.let(change)) else state
        }
    }

    /** Loads the recipe again without a loading screen, keeping the scale. On failure it keeps what it shows. */
    private suspend fun refresh() {
        if (_uiState.value !is RecipeDetailUiState.Success) {
            load()
            return
        }
        try {
            val recipe = repository.getRecipe(recipeId, version)
            _uiState.update { state ->
                if (state is RecipeDetailUiState.Success) state.showing(recipe) else state
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: DataException) {
            // The next visit loads it again; there's nothing to tell the cook here.
        }
    }

    /** This state with [recipe] in it and its languages named, at the same scale. */
    private fun RecipeDetailUiState.Success.showing(recipe: Recipe) = copy(
        recipe = recipe,
        language = languageNames.label(recipe.language),
        availableLanguages = recipe.availableLanguages().mapNotNull(languageNames::label),
        translation = translationOf(recipe),
    )

    /**
     * What to offer for [recipe]: nothing when it's in the reader's language,
     * or the server neither has a translation nor can make one. Keeps what this
     * state has, unless the recipe or the reader's language changed.
     */
    private fun RecipeDetailUiState.Success.translationOf(recipe: Recipe): TranslationState? {
        val wanted = recipeLanguageFor(appLanguage.current()) ?: return null
        val original = recipeLanguageFor(recipe.language) ?: recipe.language
        val canBeRead = recipe.canTranslate || wanted in recipe.translationLanguages
        if (wanted == original || !canBeRead) return null
        val label = languageNames.label(wanted) ?: return null
        val current = translation?.takeIf { it.language.tag == wanted } ?: return TranslationState.Offered(label)
        val outdated = current is TranslationState.Ready && current.text.showIn(recipe) == null
        return if (outdated) TranslationState.Offered(label) else current
    }

    /** Loads the recipe again, for example from a retry button. */
    fun load() {
        loadJob?.cancel()
        translateJob?.cancel()
        _uiState.value = RecipeDetailUiState.Loading
        loadJob = viewModelScope.launch {
            _uiState.value = try {
                val recipe = repository.getRecipe(recipeId, version)
                RecipeDetailUiState.Success(recipe).showing(recipe)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataException) {
                // No automatic retry (ADR 2); the user retries.
                RecipeDetailUiState.Error(e.error)
            }
        }
    }
}

/** Every try to make one copy sends the same attempt: there's no newer text that should win. */
private fun newCopyKey() = SaveKey(Uuid.random().toString(), attempt = 1)
