package io.github.rayzordragon.recipecatalog.recipes

import kotlinx.coroutines.flow.MutableSharedFlow
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.data.RecipeDraft
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.platform.AuthProvider
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.SignInResult
import io.github.rayzordragon.recipecatalog.testing.FakeAppLanguage
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.github.rayzordragon.recipecatalog.testing.FakeDraftRepository
import io.github.rayzordragon.recipecatalog.testing.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.testing.FakeShareService
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val pancakes = Recipe("a", "Pancakes", "Mix and fry.")
    private val english = LanguageLabel("en", "English")
    private val shareService = FakeShareService()
    private val drafts = FakeDraftRepository()

    /** Returns whatever [result] produces for the requested id, and remembers the ids asked for. */
    private class FakeRepository(var result: (id: String) -> Recipe) : RecipeRepository {
        val requestedIds = mutableListOf<String>()
        val requestedVersions = mutableListOf<Int?>()
        val requestedTranslations = mutableListOf<String>()
        var translation: suspend (id: String, language: String) -> TranslatedRecipe = { _, _ -> error("No translation set up") }

        override suspend fun getRecipes(tag: String?, dietaryLabel: String?): List<Recipe> = error("The detail doesn't load lists")

        override suspend fun getRecipe(id: String, version: Int?): Recipe {
            requestedIds += id
            requestedVersions += version
            return result(id)
        }

        override suspend fun getTranslation(recipeId: String, language: String): TranslatedRecipe {
            requestedTranslations += language
            return translation(recipeId, language)
        }

        val copyKeys = mutableListOf<SaveKey>()
        var copy: suspend (id: String) -> Recipe = { error("No copy set up") }

        override suspend fun copyRecipe(id: String, key: SaveKey): Recipe {
            copyKeys += key
            return copy(id)
        }

        override suspend fun getRemovalNotices(): List<RemovalNotice> = error("The detail doesn't load notices")

        /** The linked recipes that copies were asked for. */
        val linkedCopies = mutableListOf<String>()
        var linkedCopy: suspend (recipeId: String) -> Recipe = { error("No linked copy set up") }

        override suspend fun saveLinkedCopy(recipeId: String, linkedId: String): Recipe {
            linkedCopies += linkedId
            return linkedCopy(recipeId)
        }

        /** The deletions asked for, as whether each promised notice. */
        val deletions = mutableListOf<Boolean>()
        var delete: suspend () -> Recipe? = { null }

        override suspend fun deleteRecipe(id: String, withNotice: Boolean): Recipe? {
            deletions += withNotice
            return delete()
        }

        var keep: suspend () -> Recipe = { error("No keeping set up") }

        override suspend fun keepRecipe(id: String) = keep()

        override suspend fun createRecipe(recipe: Recipe, key: SaveKey): Recipe = error("The detail doesn't create recipes")

        override suspend fun updateRecipe(recipe: Recipe, key: SaveKey): Recipe = error("The detail doesn't edit recipes")

        override suspend fun addPhoto(recipeId: String, jpeg: ByteArray, altText: String?, key: String): RecipeImage =
            error("The detail doesn't add photos")

        override suspend fun arrangePhotos(recipeId: String, arrangement: RecipeImageArrangement) =
            error("The detail doesn't arrange photos")

        override val changes = MutableSharedFlow<Unit>()
    }

    private val appLanguage = FakeAppLanguage(phoneLanguage = "en-US")
    private val authService = FakeAuthService()

    private fun viewModel(id: String, repository: RecipeRepository, names: FakeLanguageNames = FakeLanguageNames(), version: Int? = null) =
        RecipeDetailViewModel(id, version, repository, names, appLanguage, authService, shareService, drafts)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_recipeExists_showsLoadingThenRecipe() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }

        val viewModel = viewModel("a", repository, FakeLanguageNames())

        assertEquals(RecipeDetailUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeDetailUiState.Success(pancakes, language = english, availableLanguages = listOf(english)), viewModel.uiState.value)
        assertEquals(listOf("a"), repository.requestedIds)
    }

    @Test
    fun refreshLanguageNames_appLanguageChanged_namesTheLanguageAgain() = runTest(dispatcher) {
        val names = FakeLanguageNames(appLanguage = "en-US")
        val viewModel = viewModel("a", FakeRepository { pancakes }, names)
        advanceUntilIdle()
        names.appLanguage = "es"

        viewModel.refreshLanguageNames()

        assertEquals(LanguageLabel("en", "English", "Inglés"), (viewModel.uiState.value as RecipeDetailUiState.Success).language)
    }

    @Test
    fun init_spanishRecipe_namesItsLanguageInSpanishAndInTheAppLanguage() = runTest(dispatcher) {
        val sopa = Recipe("s", "Sopa de tortilla", language = "es")

        val viewModel = viewModel("s", FakeRepository { sopa }, FakeLanguageNames(appLanguage = "en-US"))

        advanceUntilIdle()
        assertEquals(LanguageLabel("es", "Español", "Spanish"), (viewModel.uiState.value as RecipeDetailUiState.Success).language)
    }

    @Test
    fun init_recipeNotFound_showsNotFoundError() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.NotFound) }

        val viewModel = viewModel("gone", repository, FakeLanguageNames())
        advanceUntilIdle()

        assertEquals(RecipeDetailUiState.Error(DataError.NotFound), viewModel.uiState.value)
    }

    @Test
    fun init_tooManyRequests_showsThatErrorWithoutRetrying() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.TooManyRequests) }

        val viewModel = viewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()

        assertEquals(RecipeDetailUiState.Error(DataError.TooManyRequests), viewModel.uiState.value)
        assertEquals(1, repository.requestedIds.size)
    }

    @Test
    fun load_afterError_showsRecipe() = runTest(dispatcher) {
        val repository = FakeRepository { throw DataException(DataError.Network) }
        val viewModel = viewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()
        repository.result = { pancakes }

        viewModel.load()
        advanceUntilIdle()

        assertEquals(RecipeDetailUiState.Success(pancakes, language = english, availableLanguages = listOf(english)), viewModel.uiState.value)
    }

    @Test
    fun scaleTo_loadedRecipe_showsTheSameRecipeAtThatScale() = runTest(dispatcher) {
        val viewModel = viewModel("a", FakeRepository { pancakes }, FakeLanguageNames())
        advanceUntilIdle()

        viewModel.scaleTo(RecipeScale.DOUBLE)

        assertEquals(RecipeDetailUiState.Success(pancakes, RecipeScale.DOUBLE, english, listOf(english)), viewModel.uiState.value)
    }

    @Test
    fun scaleTo_beforeTheRecipeLoads_changesNothing() = runTest(dispatcher) {
        val viewModel = viewModel("a", FakeRepository { pancakes }, FakeLanguageNames())

        viewModel.scaleTo(RecipeScale.DOUBLE)

        assertEquals(RecipeDetailUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(RecipeDetailUiState.Success(pancakes, RecipeScale.ONE, english, listOf(english)), viewModel.uiState.value)
    }

    @Test
    fun init_newViewModelForARecipe_startsAtTheRecipeAsWritten() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }
        val first = viewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()
        first.scaleTo(RecipeScale.TRIPLE)

        val reopened = viewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()

        assertEquals(RecipeScale.ONE, (reopened.uiState.value as RecipeDetailUiState.Success).scale)
    }

    @Test
    fun changes_recipeEdited_reloadsItInPlaceKeepingTheScale() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }
        val viewModel = viewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()
        viewModel.scaleTo(RecipeScale.DOUBLE)
        repository.result = { pancakes.copy(title = "Fluffy Pancakes", version = 2) }

        repository.changes.emit(Unit)
        advanceUntilIdle()

        val expected = RecipeDetailUiState.Success(pancakes.copy(title = "Fluffy Pancakes", version = 2), RecipeScale.DOUBLE, english, listOf(english))
        assertEquals(expected, viewModel.uiState.value)
    }

    @Test
    fun init_translatedRecipe_namesEveryLanguageItCanBeReadIn() = runTest(dispatcher) {
        val translated = pancakes.copy(translationLanguages = listOf("es"))

        val viewModel = viewModel("a", FakeRepository { translated }, FakeLanguageNames())

        advanceUntilIdle()
        val languages = (viewModel.uiState.value as RecipeDetailUiState.Success).availableLanguages
        assertEquals(listOf(english, LanguageLabel("es", "Español", "Spanish")), languages)
    }

    @Test
    fun init_languageThePhoneCantName_leavesItOutInsteadOfShowingItsCode() = runTest(dispatcher) {
        val translated = pancakes.copy(translationLanguages = listOf("es", "xx"))

        val viewModel = viewModel("a", FakeRepository { translated }, FakeLanguageNames())

        advanceUntilIdle()
        val languages = (viewModel.uiState.value as RecipeDetailUiState.Success).availableLanguages
        assertEquals(listOf("English", "Español"), languages.map { it.name })
    }

    @Test
    fun changes_translationAdded_namesItsLanguageToo() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }
        val viewModel = viewModel("a", repository, FakeLanguageNames())
        advanceUntilIdle()
        repository.result = { pancakes.copy(translationLanguages = listOf("fil")) }

        repository.changes.emit(Unit)
        advanceUntilIdle()

        val languages = (viewModel.uiState.value as RecipeDetailUiState.Success).availableLanguages
        assertEquals(listOf("English", "Filipino"), languages.map { it.name })
    }

    // Translating (RC-76, RC-79).

    private val spanish = LanguageLabel("es", "Español", "Spanish")
    private val translatable = pancakes.copy(canTranslate = true)
    private val panqueques = TranslatedRecipe("es", recipeVersion = 1, machineTranslated = true, title = "Panqueques")

    private fun RecipeDetailViewModel.success() = uiState.value as RecipeDetailUiState.Success

    @Test
    fun init_readersLanguageDiffers_offersItWithoutTranslating() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es-MX"
        val repository = FakeRepository { translatable }

        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        assertEquals(TranslationState.Offered(spanish), viewModel.success().translation)
        assertEquals(emptyList(), repository.requestedTranslations)
    }

    @Test
    fun init_nothingToOffer_offersNoTranslation() = runTest(dispatcher) {
        val cases = listOf(
            "en-GB" to translatable,
            "de-DE" to translatable,
            "es" to pancakes,
            "es" to translatable.copy(language = "es-PR"),
        )

        val offers = cases.map { (phone, recipe) ->
            appLanguage.phoneLanguage = phone
            viewModel("a", FakeRepository { recipe }).also { advanceUntilIdle() }.success().translation
        }

        assertEquals(List<TranslationState?>(4) { null }, offers)
    }

    @Test
    fun init_serverCannotTranslateButHasIt_stillOffersIt() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es"

        val viewModel = viewModel("a", FakeRepository { pancakes.copy(translationLanguages = listOf("es")) })
        advanceUntilIdle()

        assertEquals(TranslationState.Offered(spanish), viewModel.success().translation)
    }

    @Test
    fun translate_serverAnswers_showsProgressThenTheTranslation() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es"
        val answer = CompletableDeferred<TranslatedRecipe>()
        val repository = FakeRepository { translatable }.apply { translation = { _, _ -> answer.await() } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        viewModel.translate()
        advanceUntilIdle()
        val waiting = viewModel.success()
        answer.complete(panqueques)
        advanceUntilIdle()

        assertEquals(TranslationState.InProgress(spanish) to "Pancakes", waiting.translation to waiting.shown.title)
        val shown = viewModel.success()
        assertEquals("Panqueques" to spanish, shown.shown.title to shown.shownLanguage)
        assertEquals(listOf(english, spanish), shown.availableLanguages)
    }

    @Test
    fun translate_tappedTwice_asksOnce() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es"
        val repository = FakeRepository { translatable }.apply { translation = { _, _ -> panqueques } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        viewModel.translate()
        viewModel.translate()
        advanceUntilIdle()

        assertEquals(listOf("es"), repository.requestedTranslations)
    }

    @Test
    fun translate_serverFails_keepsTheOriginalAndCanRetry() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es"
        val repository = FakeRepository { translatable }.apply { translation = { _, _ -> throw DataException(DataError.Server) } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()
        viewModel.translate()
        advanceUntilIdle()
        val failed = viewModel.success()
        repository.translation = { _, _ -> panqueques }

        viewModel.translate()
        advanceUntilIdle()

        assertEquals(TranslationState.Failed(spanish, DataError.Server) to "Pancakes", failed.translation to failed.shown.title)
        assertEquals("Panqueques", viewModel.success().shown.title)
    }

    @Test
    fun translate_signedOut_asksToSignInAndOffersItAgainAfterwards() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es"
        authService.result = { SignInResult.SignedIn(AuthUser("ada", "Ada", null)) }
        val repository = FakeRepository { translatable }.apply { translation = { _, _ -> throw DataException(DataError.Unauthorized) } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()
        viewModel.translate()
        advanceUntilIdle()
        val signedOut = viewModel.success().translation

        authService.signIn(AuthProvider.Google)

        assertEquals(TranslationState.NeedsSignIn(spanish), signedOut)
        assertEquals(TranslationState.Offered(spanish), viewModel.success().translation)
    }

    @Test
    fun translate_recipeEditedSinceItOpened_loadsItAgainFirst() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es"
        val repository = FakeRepository { translatable }.apply { translation = { _, _ -> panqueques.copy(recipeVersion = 2) } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()
        repository.result = { translatable.copy(version = 2, servings = 6) }

        viewModel.translate()
        advanceUntilIdle()

        assertEquals("Panqueques" to 6, viewModel.success().shown.let { it.title to it.servings })
    }

    @Test
    fun showOriginal_translatedRecipe_switchesThereAndBack() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es"
        val viewModel = viewModel("a", FakeRepository { translatable }.apply { translation = { _, _ -> panqueques } })
        advanceUntilIdle()
        viewModel.translate()
        advanceUntilIdle()

        viewModel.showOriginal(true)
        val original = viewModel.success()
        viewModel.showOriginal(false)

        assertEquals("Pancakes" to english, original.shown.title to original.shownLanguage)
        assertEquals("Panqueques", viewModel.success().shown.title)
    }

    @Test
    fun changes_translatedRecipeEdited_goesBackToTheOriginalAndOffersItAgain() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es"
        val repository = FakeRepository { translatable }.apply { translation = { _, _ -> panqueques } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()
        viewModel.translate()
        advanceUntilIdle()
        repository.result = { translatable.copy(title = "Fluffy Pancakes", version = 2) }

        repository.changes.emit(Unit)
        advanceUntilIdle()

        val state = viewModel.success()
        assertEquals("Fluffy Pancakes" to TranslationState.Offered(spanish), state.shown.title to state.translation)
    }

    @Test
    fun refreshLanguageNames_languageChangedWhileTranslating_dropsTheOldAnswer() = runTest(dispatcher) {
        appLanguage.phoneLanguage = "es"
        val answer = CompletableDeferred<TranslatedRecipe>()
        val viewModel = viewModel("a", FakeRepository { translatable }.apply { translation = { _, _ -> answer.await() } })
        advanceUntilIdle()
        viewModel.translate()
        advanceUntilIdle()
        appLanguage.phoneLanguage = "en"

        viewModel.refreshLanguageNames()
        answer.complete(panqueques)
        advanceUntilIdle()

        assertNull(viewModel.success().translation)
        assertEquals("Pancakes", viewModel.success().shown.title)
    }

    // Versions (RC-120).

    @Test
    fun init_version_loadsThatVersionAndAgainAfterAChange() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes.copy(version = 2) }
        val viewModel = viewModel("a", repository, version = 2)
        advanceUntilIdle()
        repository.result = { pancakes.copy(version = 2, newerVersion = 3) }

        repository.changes.emit(Unit)
        advanceUntilIdle()

        assertEquals(listOf<Int?>(2, 2), repository.requestedVersions)
        assertEquals(3, viewModel.success().recipe.newerVersion)
    }

    @Test
    fun init_noVersion_loadsTheLatest() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }

        viewModel("a", repository)
        advanceUntilIdle()

        assertEquals(listOf<Int?>(null), repository.requestedVersions)
    }

    // Copying someone else's recipe (RC-43).

    @Test
    fun copyRecipe_serverAnswers_showsProgressThenReportsTheCopyOnce() = runTest(dispatcher) {
        val answer = CompletableDeferred<Recipe>()
        val repository = FakeRepository { pancakes }.apply { copy = { answer.await() } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        viewModel.copyRecipe()
        advanceUntilIdle()
        val meanwhile = viewModel.success().copy
        answer.complete(pancakes.copy(id = "mine"))
        advanceUntilIdle()
        val done = viewModel.success().copy
        viewModel.copyOpened()

        assertEquals(CopyState.InProgress, meanwhile)
        assertEquals(CopyState.Copied("mine"), done)
        assertEquals(CopyState.Idle, viewModel.success().copy)
    }

    @Test
    fun copyRecipe_tappedTwice_asksOnce() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }.apply { copy = { pancakes.copy(id = "mine") } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        viewModel.copyRecipe()
        viewModel.copyRecipe()
        advanceUntilIdle()

        assertEquals(1, repository.copyKeys.size)
    }

    @Test
    fun copyRecipe_failsThenRetried_sendsTheSameKeyUntilACopyIsMade() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes }.apply { copy = { throw DataException(DataError.Network) } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()
        viewModel.copyRecipe()
        advanceUntilIdle()
        val failed = viewModel.success().copy
        repository.copy = { pancakes.copy(id = "mine") }

        viewModel.copyRecipe()
        advanceUntilIdle()
        viewModel.copyOpened()
        viewModel.copyRecipe()
        advanceUntilIdle()

        val (first, retry, another) = repository.copyKeys
        assertEquals(CopyState.Failed(DataError.Network), failed)
        assertEquals(first, retry)
        assertNotEquals(first, another)
    }

    @Test
    fun copyRecipe_signedOut_asksToSignInAndCanCopyAfterwards() = runTest(dispatcher) {
        authService.result = { SignInResult.SignedIn(AuthUser("ada", "Ada", null)) }
        val repository = FakeRepository { pancakes }.apply { copy = { throw DataException(DataError.Unauthorized) } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()
        viewModel.copyRecipe()
        advanceUntilIdle()
        val signedOut = viewModel.success().copy

        authService.signIn(AuthProvider.Google)

        assertEquals(CopyState.NeedsSignIn, signedOut)
        assertEquals(CopyState.Idle, viewModel.success().copy)
    }

    @Test
    fun copyRecipe_ownRecipeOrOlderVersion_doesNothing() = runTest(dispatcher) {
        val repository = FakeRepository { pancakes.copy(canEdit = it == "own", newerVersion = if (it == "old") 2 else null) }
        val viewModels = listOf("own", "old").map { viewModel(it, repository) }
        advanceUntilIdle()

        viewModels.forEach { it.copyRecipe() }
        advanceUntilIdle()

        assertEquals(emptyList(), repository.copyKeys)
    }

    @Test
    fun observeUser_ownerSignsInAndOut_loadsTheRecipeAgainForThem() = runTest(dispatcher) {
        authService.result = { SignInResult.SignedIn(AuthUser("ada", "Ada", null)) }
        val repository = FakeRepository { pancakes.copy(canEdit = authService.currentUser() != null) }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        authService.signIn(AuthProvider.Google)
        advanceUntilIdle()
        val signedIn = viewModel.success().recipe.canEdit
        authService.signOut()
        advanceUntilIdle()

        assertEquals(true to false, signedIn to viewModel.success().recipe.canEdit)
    }

    @Test
    fun share_recipeShown_opensTheShareSheetForIt() = runTest(dispatcher) {
        val viewModel = viewModel("a", FakeRepository { pancakes })
        advanceUntilIdle()

        viewModel.share()

        assertEquals(listOf("a" to "Pancakes"), shareService.shared)
    }

    @Test
    fun share_olderVersion_sharesNothing() = runTest(dispatcher) {
        val viewModel = viewModel("a", FakeRepository { pancakes.copy(newerVersion = 2) }, version = 1)
        advanceUntilIdle()

        viewModel.share()

        assertEquals(emptyList(), shareService.shared)
    }

    @Test
    fun share_stillLoading_sharesNothing() = runTest(dispatcher) {
        val viewModel = viewModel("a", FakeRepository { pancakes })

        viewModel.share()

        assertEquals(emptyList(), shareService.shared)
    }

    // Linked recipes that are going away (RC-40).

    private val tart = Recipe(
        "tart",
        "Fruit Tart",
        ingredients = listOf(Ingredient("cream", recipeId = "cream", linkedRemovalDate = "2027-01-31")),
        canEdit = true,
    )
    private val tartWithCopy = tart.copy(ingredients = listOf(Ingredient("cream", recipeId = "my-cream")), version = 2)

    private val RecipeDetailViewModel.success get() = uiState.value as RecipeDetailUiState.Success

    @Test
    fun saveLinkedCopy_ownRecipe_linksToTheCopy() = runTest(dispatcher) {
        val repository = FakeRepository { tart }.apply { linkedCopy = { tartWithCopy } }
        val viewModel = viewModel("tart", repository)
        advanceUntilIdle()

        viewModel.saveLinkedCopy("cream")
        val meanwhile = viewModel.success.linkedCopy
        viewModel.saveLinkedCopy("cream")
        advanceUntilIdle()

        assertEquals(LinkedCopyState("cream"), meanwhile)
        assertEquals(listOf("cream"), repository.linkedCopies)
        assertEquals(tartWithCopy, viewModel.success.recipe)
        assertNull(viewModel.success.linkedCopy)
    }

    @Test
    fun saveLinkedCopy_serverNotReached_saysSoAndCanBeTriedAgain() = runTest(dispatcher) {
        val repository = FakeRepository { tart }.apply { linkedCopy = { throw DataException(DataError.Network) } }
        val viewModel = viewModel("tart", repository)
        advanceUntilIdle()

        viewModel.saveLinkedCopy("cream")
        advanceUntilIdle()
        val failed = viewModel.success
        repository.linkedCopy = { tartWithCopy }
        viewModel.saveLinkedCopy("cream")
        advanceUntilIdle()

        assertEquals(LinkedCopyState("cream", DataError.Network), failed.linkedCopy)
        assertEquals(tart, failed.recipe)
        assertEquals(tartWithCopy, viewModel.success.recipe)
    }

    @Test
    fun saveLinkedCopy_anothersRecipe_doesNothing() = runTest(dispatcher) {
        val repository = FakeRepository { tart.copy(canEdit = false) }
        val viewModel = viewModel("tart", repository)
        advanceUntilIdle()

        viewModel.saveLinkedCopy("cream")
        advanceUntilIdle()

        assertEquals(emptyList(), repository.linkedCopies)
    }

    // Deleting one's own recipe (RC-54).

    private val mine = Recipe("a", "Pancakes", canEdit = true)
    private val ada = AuthUser("ada", "Ada", "ada@example.com")

    @Test
    fun delete_nobodyElseUsesIt_deletesItAndItsDraft() = runTest(dispatcher) {
        authService.result = { SignInResult.SignedIn(ada) }
        authService.signIn(AuthProvider.Google)
        drafts.saveDraft("ada", RecipeDraft("a", "Pancakes", "{}"))
        drafts.saveDraft("ada", RecipeDraft("b", "Waffles", "{}"))
        val repository = FakeRepository { mine }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        viewModel.askToDelete()
        val asked = viewModel.success.removal
        viewModel.delete()
        val meanwhile = viewModel.success.removal
        viewModel.cancelDelete()
        viewModel.delete()
        advanceUntilIdle()

        assertEquals(listOf<RemovalState>(RemovalState.Asking(), RemovalState.Asking(inProgress = true)), listOf(asked, meanwhile))
        assertEquals(RemovalState.Deleted, viewModel.success.removal)
        assertEquals(listOf(false), repository.deletions)
        assertEquals(listOf<String?>("b"), drafts.draftsOf("ada").map { it.recipeId })
    }

    @Test
    fun delete_othersUseIt_showsItsDate() = runTest(dispatcher) {
        val used = mine.copy(usedByOthers = true)
        val repository = FakeRepository { used }.apply { delete = { used.copy(removalDate = "2027-01-31") } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        viewModel.askToDelete()
        viewModel.delete()
        advanceUntilIdle()

        assertEquals(listOf(true), repository.deletions)
        assertEquals(used.copy(removalDate = "2027-01-31"), viewModel.success.recipe)
        assertEquals(RemovalState.Idle, viewModel.success.removal)
    }

    @Test
    fun delete_serverNotReached_keepsTheRecipeAndCanBeTriedAgain() = runTest(dispatcher) {
        val repository = FakeRepository { mine }.apply { delete = { throw DataException(DataError.Network) } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        viewModel.askToDelete()
        viewModel.delete()
        advanceUntilIdle()
        val failed = viewModel.success
        repository.delete = { null }
        viewModel.delete()
        advanceUntilIdle()

        assertEquals(RemovalState.Asking(error = DataError.Network), failed.removal)
        assertEquals(mine, failed.recipe)
        assertEquals(RemovalState.Deleted, viewModel.success.removal)
    }

    @Test
    fun askToDelete_anothersOlderOrAlreadyGoing_doesNothing() = runTest(dispatcher) {
        val recipes = listOf(mine.copy(canEdit = false), mine.copy(newerVersion = 2), mine.copy(removalDate = "2027-01-31"))

        val states = recipes.map { recipe ->
            val viewModel = viewModel("a", FakeRepository { recipe })
            advanceUntilIdle()
            viewModel.askToDelete()
            viewModel.success.removal
        }

        assertEquals(List<RemovalState>(3) { RemovalState.Idle }, states)
    }

    @Test
    fun cancelDelete_questionOpen_closesIt() = runTest(dispatcher) {
        val viewModel = viewModel("a", FakeRepository { mine })
        advanceUntilIdle()
        viewModel.askToDelete()

        viewModel.cancelDelete()

        assertEquals(RemovalState.Idle, viewModel.success.removal)
    }

    @Test
    fun keep_recipeGoingAway_takesItsDateAway() = runTest(dispatcher) {
        val repository = FakeRepository { mine.copy(removalDate = "2027-01-31") }.apply { keep = { mine } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        viewModel.keep()
        val meanwhile = viewModel.success.removal
        advanceUntilIdle()

        assertEquals(RemovalState.Keeping, meanwhile)
        assertEquals(mine, viewModel.success.recipe)
        assertEquals(RemovalState.Idle, viewModel.success.removal)
    }

    @Test
    fun keep_serverFails_saysSoAndCanBeTriedAgain() = runTest(dispatcher) {
        val going = mine.copy(removalDate = "2027-01-31")
        val repository = FakeRepository { going }.apply { keep = { throw DataException(DataError.Server) } }
        val viewModel = viewModel("a", repository)
        advanceUntilIdle()

        viewModel.keep()
        advanceUntilIdle()
        val failed = viewModel.success
        repository.keep = { mine }
        viewModel.keep()
        advanceUntilIdle()

        assertEquals(going to RemovalState.KeepFailed(DataError.Server), failed.recipe to failed.removal)
        assertNull(viewModel.success.recipe.removalDate)
    }
}
