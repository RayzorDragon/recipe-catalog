package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.Allergen
import io.github.rayzordragon.recipecatalog.DietaryLabel
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.LabelConflict
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.YieldParts
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DataException
import io.github.rayzordragon.recipecatalog.testing.FakeDraftPhotoStore
import io.github.rayzordragon.recipecatalog.testing.FakeDraftRepository
import io.github.rayzordragon.recipecatalog.data.RecipeDraft
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.platform.PickedPhoto
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.github.rayzordragon.recipecatalog.testing.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.testing.FakeNumberFormat
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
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
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeFormViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val drafts = FakeDraftRepository()
    private val photos = FakeDraftPhotoStore()
    private val cook = FakeAuthService(user = AuthUser("cook-1", "Cook", null))

    /**
     * Answers creates and edits with [result] and remembers what was sent.
     * Loads answer with [stored], or fail with [loadError]. The list, for tag
     * suggestions, is [listed], or fails with [listError].
     */
    private class FakeRepository(
        var result: (Recipe) -> Recipe = { it.copy(id = it.id.ifEmpty { "new-id" }) },
        var stored: Recipe? = null,
        var loadError: DataError? = null,
        var listed: List<Recipe> = emptyList(),
        var listError: DataError? = null,
    ) : RecipeRepository {
        val created = mutableListOf<Recipe>()
        val updated = mutableListOf<Recipe>()

        /** The key of every save, new or edit, in order. */
        val keys = mutableListOf<SaveKey>()

        override suspend fun getRecipes(tag: String?, dietaryLabel: String?): List<Recipe> {
            listError?.let { throw DataException(it) }
            return listed
        }

        /** What loading other recipes than [stored] answers with, by id. */
        var others: Map<String, Recipe> = emptyMap()

        override suspend fun getRecipe(id: String, version: Int?): Recipe {
            loadError?.let { throw DataException(it) }
            return others[id] ?: checkNotNull(stored) { "No recipe $id" }
        }

        override suspend fun getTranslation(recipeId: String, language: String): TranslatedRecipe = error("The form doesn't translate recipes")

        override suspend fun copyRecipe(id: String, key: SaveKey): Recipe = error("The form doesn't copy recipes")

        override suspend fun getRemovalNotices(): List<RemovalNotice> = error("The form doesn't load notices")

        override suspend fun saveLinkedCopy(recipeId: String, linkedId: String): Recipe = error("The form doesn't copy recipes")

        override suspend fun deleteRecipe(id: String, withNotice: Boolean): Recipe? = error("The form doesn't delete recipes")

        override suspend fun keepRecipe(id: String): Recipe = error("The form doesn't delete recipes")

        override suspend fun createRecipe(recipe: Recipe, key: SaveKey): Recipe {
            created += recipe
            keys += key
            return result(recipe)
        }

        override suspend fun updateRecipe(recipe: Recipe, key: SaveKey): Recipe {
            updated += recipe
            keys += key
            return result(recipe)
        }

        /** Every upload tried, as recipe id, alt text and key. */
        val uploads = mutableListOf<Triple<String, String?, String>>()

        /** Uploads with these keys fail. */
        val failingUploads = mutableSetOf<String>()

        val arrangements = mutableListOf<RecipeImageArrangement>()
        var arrangeError: DataError? = null

        override suspend fun addPhoto(recipeId: String, jpeg: ByteArray, altText: String?, key: String): RecipeImage {
            uploads += Triple(recipeId, altText, key)
            if (key in failingUploads) throw DataException(DataError.Network)
            return RecipeImage("stored-$key", altText)
        }

        override suspend fun arrangePhotos(recipeId: String, arrangement: RecipeImageArrangement) {
            arrangeError?.let { throw DataException(it) }
            arrangements += arrangement
        }

        override val changes = emptyFlow<Unit>()
    }

    private fun failingWith(error: DataError) = FakeRepository(result = { throw DataException(error) })

    private fun RecipeFormViewModel.fillIn() {
        setTitle(" Tomato Soup ")
        setServings("4")
        setIngredientName(0, "tomatoes")
        setStep(0, "Simmer.")
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshLanguageNames_appLanguageChanged_keepsWhatWasTyped() {
        val names = FakeLanguageNames(appLanguage = "en-US")
        val viewModel = RecipeFormViewModel(null, FakeRepository(), names, drafts, cook, FakeNumberFormat(), photos)
        viewModel.setTitle("Sopa")
        names.appLanguage = "es"

        viewModel.refreshLanguageNames()

        val state = viewModel.uiState.value
        assertEquals("Sopa", state.title)
        assertEquals(LanguageLabel("en", "English", "Inglés"), state.language)
        assertEquals("Francés", state.languages.first { it.tag == "fr" }.nameInAppLanguage)
    }

    @Test
    fun init_appInSpanish_startsInSpanishWithEveryOfferedLanguage() {
        val names = FakeLanguageNames(appLanguage = "es-MX")

        val state = RecipeFormViewModel(null, FakeRepository(), names, drafts, cook, FakeNumberFormat(), photos).uiState.value

        assertEquals("es", state.languageTag)
        assertEquals("Español", state.language?.name)
        assertEquals(listOf("en", "es", "fil", "fr", "pt-BR"), state.languages.map(LanguageLabel::tag))
    }

    @Test
    fun init_emptyForm_listsEveryMissingFieldAndCantSave() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

        val state = viewModel.uiState.value

        assertEquals(setOf(MissingField.Title, MissingField.Servings, MissingField.Ingredient, MissingField.Step), state.missing)
        assertFalse(state.canSave)
    }

    @Test
    fun setServings_notAWholeNumberOfAtLeastOne_saysSo() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

        val missing = listOf("0", "two", "1.5", "-3").map {
            viewModel.setServings(it)
            MissingField.ServingsNotANumber in viewModel.uiState.value.missing
        }

        assertEquals(listOf(true, true, true, true), missing)
    }

    @Test
    fun fillIn_everythingRequired_canSave() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

        viewModel.fillIn()

        assertEquals(emptySet(), viewModel.uiState.value.missing)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun save_filledIn_sendsTrimmedRecipeWithoutBlankRowsAndOpensIt() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addIngredient()
        viewModel.addIngredient()
        viewModel.setIngredientName(2, " basil ")
        viewModel.setIngredientNote(2, " torn ")
        viewModel.addStep()
        viewModel.setLanguage("pt-BR")

        viewModel.save()

        advanceUntilIdle()
        val expected = Recipe(
            id = "",
            title = "Tomato Soup",
            ingredients = listOf(Ingredient("tomatoes"), Ingredient("basil", note = "torn")),
            steps = listOf("Simmer."),
            servings = 4,
            language = "pt-BR",
        )
        assertEquals(listOf(expected), repository.created)
        assertEquals("new-id", viewModel.uiState.value.savedRecipeId)
        assertFalse(viewModel.uiState.value.saving)
    }

    @Test
    fun save_somethingMissing_sendsNothing() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.setTitle("Soup")

        viewModel.save()

        advanceUntilIdle()
        assertEquals(emptyList(), repository.created)
    }

    @Test
    fun save_serverRejectsFields_showsEachNextToItsRowAndKeepsTheInput() = runTest(dispatcher) {
        val repository = failingWith(
            DataError.Invalid(
                listOf(
                    FieldError("servings", "Servings is required."),
                    FieldError("ingredients[1].name", "Name is required."),
                    FieldError("ingredients[1].quantity", "Too much."),
                    FieldError("steps[0]", "A step can't be empty."),
                    FieldError("body", "Body must be empty."),
                ),
            ),
        )
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addIngredient()
        viewModel.addIngredient()
        viewModel.setIngredientName(2, "basil")

        viewModel.save()

        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertEquals(
            mapOf(
                FormField.Servings to "Servings is required.",
                FormField.Ingredient(2, IngredientPart.Name) to "Name is required.",
                FormField.Ingredient(2, IngredientPart.Quantity) to "Too much.",
                FormField.Step(0) to "A step can't be empty.",
            ),
            state.serverErrors.mapValues { it.value.message },
        )
        assertEquals(listOf("Body must be empty."), state.otherErrors.map(FieldError::message))
        assertEquals(" Tomato Soup ", state.title)
        assertEquals(listOf("tomatoes", "", "basil"), state.ingredients.map(IngredientDraft::name))
        assertNull(state.savedRecipeId)
    }

    @Test
    fun save_serverRejectsAFieldWithACode_keepsTheCodeForTheScreen() = runTest(dispatcher) {
        val loop = FieldError("ingredients[0].recipeId", FieldErrorCode.LINK_LOOP, "Links back.")
        val viewModel = RecipeFormViewModel(
            null, failingWith(DataError.Invalid(listOf(loop))), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos,
        )
        viewModel.fillIn()

        viewModel.save()

        advanceUntilIdle()
        val expected = mapOf<FormField, FieldError>(FormField.Ingredient(0, IngredientPart.Link) to loop)
        assertEquals(expected, viewModel.uiState.value.serverErrors)
    }

    @Test
    fun setServings_afterTheServerRejectedIt_clearsOnlyThatError() = runTest(dispatcher) {
        val repository = failingWith(
            DataError.Invalid(listOf(FieldError("servings", "Too many."), FieldError("title", "Too long."))),
        )
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()

        viewModel.setServings("6")

        assertEquals(mapOf<FormField, String>(FormField.Title to "Too long."), viewModel.uiState.value.serverErrors.mapValues { it.value.message })
    }

    @Test
    fun save_serverRejectsAFieldOnTheForm_scrollsToItOnce() = runTest(dispatcher) {
        val repository = failingWith(DataError.Invalid(listOf(FieldError("title", "Too long."))))
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()
        val asked = viewModel.uiState.value.scrollToRejected

        viewModel.scrolledToRejected()

        assertTrue(asked)
        assertFalse(viewModel.uiState.value.scrollToRejected)
        assertEquals(setOf<FormField>(FormField.Title), viewModel.uiState.value.serverErrors.keys)
    }

    @Test
    fun save_serverRejectsAFieldTheFormDoesNotShow_scrollsNowhere() = runTest(dispatcher) {
        val repository = failingWith(DataError.Invalid(listOf(FieldError("body", "Body must be empty."))))
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()

        viewModel.save()

        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.scrollToRejected)
        assertEquals(1, viewModel.uiState.value.otherErrors.size)
    }

    @Test
    fun setTitle_afterTheServerRejectedAFieldTheFormDoesNotShow_clearsTheMessage() = runTest(dispatcher) {
        val repository = failingWith(DataError.Invalid(listOf(FieldError("body", "Body must be empty."))))
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()

        viewModel.setTitle("Soup")

        assertEquals(emptyList(), viewModel.uiState.value.otherErrors)
    }

    @Test
    fun setPhotoText_afterAFailedSave_clearsTheMessage() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, failingWith(DataError.Network), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()

        viewModel.setPhotoText(0, "Soup in a bowl")

        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun save_failsTwiceForTheSameReason_showsItAgain() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, failingWith(DataError.Network), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()

        viewModel.save()

        val whileSaving = viewModel.uiState.value.error
        advanceUntilIdle()
        assertNull(whileSaving)
        assertEquals(DataError.Network, viewModel.uiState.value.error)
    }

    @Test
    fun save_offline_showsNetworkErrorAndKeepsTheInput() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, failingWith(DataError.Network), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()

        viewModel.save()

        advanceUntilIdle()
        assertEquals(DataError.Network, viewModel.uiState.value.error)
        assertEquals("4", viewModel.uiState.value.servings)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun save_whileSaving_isOff() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()

        viewModel.save()

        assertTrue(viewModel.uiState.value.saving)
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun savedRecipeOpened_afterSaving_forgetsTheRecipe() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()

        viewModel.savedRecipeOpened()

        assertNull(viewModel.uiState.value.savedRecipeId)
    }

    @Test
    fun save_amountsTypedThreeWays_sendsEachAsOneAndAHalf() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.setIngredientQuantity(0, "1 1/2")
        viewModel.setIngredientUnit(0, "cup")
        viewModel.addIngredient()
        viewModel.setIngredientName(1, "carrots")
        viewModel.setIngredientQuantity(1, "1.5")
        viewModel.addIngredient()
        viewModel.setIngredientName(2, "butter")
        viewModel.setIngredientQuantity(2, "½")
        viewModel.setIngredientUnit(2, "tbsp")

        viewModel.save()

        advanceUntilIdle()
        val expected = listOf(
            Ingredient("tomatoes", quantity = 1.5, unit = "cup"),
            Ingredient("carrots", quantity = 1.5),
            Ingredient("butter", quantity = 0.5, unit = "tbsp"),
        )
        assertEquals(expected, repository.created.single().ingredients)
    }

    @Test
    fun save_ingredientWithoutAmount_sendsNoQuantityOrUnit() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.setIngredientName(0, "salt")
        viewModel.setIngredientNote(0, "to taste")

        viewModel.save()

        advanceUntilIdle()
        assertEquals(listOf(Ingredient("salt", note = "to taste")), repository.created.single().ingredients)
    }

    @Test
    fun save_thousandsTypedAsThePhoneWritesThem_sendsThousands() = runTest(dispatcher) {
        val typed = listOf(FakeNumberFormat('.') to "1,000", FakeNumberFormat(',') to "1.000")

        val sent = typed.map { (numbers, quantity) ->
            val repository = FakeRepository()
            val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, numbers, photos)
            viewModel.fillIn()
            viewModel.setIngredientQuantity(0, quantity)
            viewModel.save()
            advanceUntilIdle()
            repository.created.single().ingredients.single().quantity
        }

        assertEquals(listOf<Double?>(1000.0, 1000.0), sent)
    }

    @Test
    fun setIngredientQuantity_groupedWrongly_cantSave() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()

        viewModel.setIngredientQuantity(0, "1,00,0")

        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun setIngredientQuantity_notAnAmount_cantSave() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()

        viewModel.setIngredientQuantity(0, "a few")

        assertEquals(IngredientProblem.BadQuantity, viewModel.uiState.value.ingredients[0].problem(thousandsMark = ','))
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun setIngredientUnit_withoutAnAmount_cantSave() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()

        viewModel.setIngredientUnit(0, "cup")

        assertEquals(IngredientProblem.UnitWithoutQuantity, viewModel.uiState.value.ingredients[0].problem(thousandsMark = ','))
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun removeIngredient_oneOfSeveral_dropsItAndItsErrors() = runTest(dispatcher) {
        val repository = failingWith(DataError.Invalid(listOf(FieldError("ingredients[1].name", "Too long."))))
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addIngredient()
        viewModel.setIngredientName(1, "basil")
        viewModel.save()
        advanceUntilIdle()

        viewModel.removeIngredient(1)

        assertEquals(listOf("tomatoes"), viewModel.uiState.value.ingredients.map(IngredientDraft::name))
        assertEquals(emptyMap(), viewModel.uiState.value.serverErrors)
    }

    @Test
    fun removeIngredient_theOnlyRow_leavesAnEmptyRow() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.setIngredientName(0, "tomatoes")

        viewModel.removeIngredient(0)

        val rows = viewModel.uiState.value.ingredients
        assertEquals(1, rows.size)
        assertTrue(rows.single().isBlank)
    }

    @Test
    fun moveIngredient_lastToFirst_putsItFirst() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addIngredient()
        viewModel.setIngredientName(1, "basil")
        viewModel.addIngredient()
        viewModel.setIngredientName(2, "salt")

        viewModel.moveIngredient(2, 0)

        assertEquals(listOf("salt", "tomatoes", "basil"), viewModel.uiState.value.ingredients.map(IngredientDraft::name))
    }

    @Test
    fun save_serverRejectsAnIngredientAfterAMove_showsTheErrorOnTheMovedRow() = runTest(dispatcher) {
        val repository = failingWith(DataError.Invalid(listOf(FieldError("ingredients[0].unit", "Unknown unit."))))
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addIngredient()
        viewModel.setIngredientName(1, "basil")
        viewModel.moveIngredient(1, 0)

        viewModel.save()

        advanceUntilIdle()
        assertEquals(
            mapOf<FormField, String>(FormField.Ingredient(1, IngredientPart.Unit) to "Unknown unit."),
            viewModel.uiState.value.serverErrors.mapValues { it.value.message },
        )
    }

    @Test
    fun removeStep_oneOfSeveral_dropsItAndItsErrors() = runTest(dispatcher) {
        val repository = failingWith(DataError.Invalid(listOf(FieldError("steps[1]", "Too long."))))
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addStep()
        viewModel.setStep(1, "Blend.")
        viewModel.save()
        advanceUntilIdle()

        viewModel.removeStep(1)

        assertEquals(listOf("Simmer."), viewModel.uiState.value.steps.map(StepDraft::text))
        assertEquals(emptyMap(), viewModel.uiState.value.serverErrors)
    }

    @Test
    fun removeStep_theOnlyRow_leavesAnEmptyRow() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.setStep(0, "Simmer.")

        viewModel.removeStep(0)

        assertEquals(listOf(""), viewModel.uiState.value.steps.map(StepDraft::text))
    }

    @Test
    fun moveStep_lastToFirst_putsItFirst() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addStep()
        viewModel.setStep(1, "Blend.")
        viewModel.addStep()
        viewModel.setStep(2, "Serve.")

        viewModel.moveStep(2, 0)

        assertEquals(listOf("Serve.", "Simmer.", "Blend."), viewModel.uiState.value.steps.map(StepDraft::text))
    }

    @Test
    fun save_movedSteps_sendsThemInTheNewOrder() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addStep()
        viewModel.setStep(1, "Blend.")
        viewModel.moveStep(1, 0)

        viewModel.save()

        advanceUntilIdle()
        assertEquals(listOf("Blend.", "Simmer."), repository.created.single().steps)
    }

    @Test
    fun save_serverRejectsAStepAfterAMove_showsTheErrorOnTheMovedRow() = runTest(dispatcher) {
        val repository = failingWith(DataError.Invalid(listOf(FieldError("steps[0]", "Too long."))))
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addStep()
        viewModel.addStep()
        viewModel.setStep(2, "Blend.")
        viewModel.moveStep(2, 0)

        viewModel.save()

        advanceUntilIdle()
        assertEquals(mapOf<FormField, String>(FormField.Step(2) to "Too long."), viewModel.uiState.value.serverErrors.mapValues { it.value.message })
    }

    @Test
    fun setStep_pastedSeveralLines_offersToSplitThatStep() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.addStep()

        viewModel.setStep(1, "1. Preheat the oven.\n2. Bake.")

        assertEquals(1L, viewModel.uiState.value.splitOffer)
    }

    @Test
    fun setStep_typedReturn_offersNoSplit() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.setStep(0, "Preheat the oven.")
        viewModel.setStep(0, "Preheat the oven.\n")

        viewModel.setStep(0, "Preheat the oven.\nB")

        assertNull(viewModel.uiState.value.splitOffer)
    }

    @Test
    fun setStep_editingAfterTheOffer_dropsTheOffer() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.setStep(0, "Preheat.\nBake.")

        viewModel.setStep(0, "Preheat.\nBake!")

        assertNull(viewModel.uiState.value.splitOffer)
    }

    @Test
    fun splitStep_pastedNumberedLines_makesOneStepPerLineInPlace() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addStep()
        viewModel.addStep()
        viewModel.setStep(2, "Serve.")
        viewModel.setStep(1, "Step 1\nBlend until smooth.\n\n2) Season.")

        viewModel.splitStep(1)

        val state = viewModel.uiState.value
        assertEquals(listOf("Simmer.", "Blend until smooth.", "Season.", "Serve."), state.steps.map(StepDraft::text))
        assertEquals(4, state.steps.map(StepDraft::key).toSet().size)
        assertNull(state.splitOffer)
    }

    @Test
    fun keepStepAsOne_afterAPaste_keepsTheTextAndDropsTheOffer() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.setStep(0, "Preheat.\nBake.")

        viewModel.keepStepAsOne(0)

        assertEquals(listOf("Preheat.\nBake."), viewModel.uiState.value.steps.map(StepDraft::text))
        assertNull(viewModel.uiState.value.splitOffer)
    }

    /** A stored recipe with fields the form doesn't show, which an edit must keep. */
    private val stored = Recipe(
        id = "soup",
        title = "Tomato Soup",
        ingredients = listOf(
            Ingredient("tomatoes", quantity = 1.75, unit = "cup", note = "chopped"),
            Ingredient("stock", quantity = 0.333, unit = "cup", recipeId = "stock-recipe", linkedAllergens = listOf("fish")),
            Ingredient("salt"),
        ),
        steps = listOf("Simmer.", "Blend."),
        servings = 4,
        language = "es",
        notes = "Better the next day.",
        tags = listOf("soup"),
        dietaryLabels = listOf("dairy-free"),
        prepMinutes = 10,
        relatedRecipes = listOf(RecipeReference("bread", "Garlic Bread")),
        version = 3,
        canEdit = true,
    )

    @Test
    fun init_editingOnAPhoneThatWritesAComma_showsItAndKeepsTheStoredAmount() = runTest {
        val milk = Ingredient("milk", quantity = 1.25, unit = "l")
        val repository = FakeRepository(stored = stored.copy(ingredients = listOf(milk)))
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(','), photos)
        advanceUntilIdle()

        val row = viewModel.uiState.value.ingredients.single()

        assertEquals("1,25", row.quantity)
        assertEquals(milk, row.toIngredient(thousandsMark = '.'))
    }

    @Test
    fun init_editing_fillsTheFormWithTheStoredRecipe() = runTest {
        val viewModel = RecipeFormViewModel("soup", FakeRepository(stored = stored), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.editing)
        assertFalse(state.loading)
        assertEquals("Tomato Soup", state.title)
        assertEquals("4", state.servings)
        assertEquals("es", state.languageTag)
        assertEquals(listOf("tomatoes", "stock", "salt"), state.ingredients.map { it.name })
        assertEquals(listOf("1 ¾", "⅓", ""), state.ingredients.map { it.quantity })
        assertEquals(listOf("cup", "cup", null), state.ingredients.map { it.unit })
        assertEquals(listOf("chopped", "", ""), state.ingredients.map { it.note })
        assertEquals(listOf("Simmer.", "Blend."), state.steps.map(StepDraft::text))
        assertTrue(state.canSave)
    }

    @Test
    fun init_editingLoadFails_showsTheErrorAndCantSave() = runTest {
        val viewModel = RecipeFormViewModel("soup", FakeRepository(loadError = DataError.Network), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

        advanceUntilIdle()

        assertEquals(DataError.Network, viewModel.uiState.value.loadError)
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun load_afterAFailedLoad_fillsTheForm() = runTest {
        val repository = FakeRepository(stored = stored, loadError = DataError.Network)
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        repository.loadError = null

        viewModel.load()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.loadError)
        assertEquals("Tomato Soup", viewModel.uiState.value.title)
    }

    @Test
    fun save_editingUnchanged_sendsTheStoredRecipeBackUnchanged() = runTest {
        val repository = FakeRepository(stored = stored)
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(stored), repository.updated)
        assertEquals(emptyList(), repository.created)
    }

    @Test
    fun save_editingWithChanges_keepsWhatTheFormDoesntShowAndTheVersion() = runTest {
        val repository = FakeRepository(stored = stored)
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setTitle("Roasted Tomato Soup")
        viewModel.setIngredientQuantity(0, "2")
        viewModel.removeIngredient(2)

        viewModel.save()
        advanceUntilIdle()

        val expected = stored.copy(
            title = "Roasted Tomato Soup",
            ingredients = listOf(stored.ingredients[0].copy(quantity = 2.0), stored.ingredients[1]),
        )
        assertEquals(listOf(expected), repository.updated)
        assertEquals("soup", viewModel.uiState.value.savedRecipeId)
    }

    @Test
    fun save_editedElsewhereMeanwhile_asksWithTheSavedVersion() = runTest {
        val elsewhere = stored.copy(title = "Soup from the tablet", version = 4)
        val repository = FakeRepository(stored = stored, result = { throw DataException(DataError.Conflict(elsewhere)) })
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setTitle("Soup from the phone")

        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(elsewhere, state.conflict)
        assertEquals("Soup from the phone", state.title)
        assertFalse(state.saving)
        assertNull(state.savedRecipeId)
    }

    @Test
    fun keepMyChanges_afterAConflict_savesTheFormOverTheSavedVersion() = runTest {
        val elsewhere = stored.copy(title = "Soup from the tablet", notes = "Tablet notes", version = 4)
        val repository = FakeRepository(stored = stored, result = { throw DataException(DataError.Conflict(elsewhere)) })
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setTitle("Soup from the phone")
        viewModel.save()
        advanceUntilIdle()
        repository.result = { it }

        viewModel.keepMyChanges()
        advanceUntilIdle()

        // The form shows the notes (RC-49), so the phone's notes win too.
        assertEquals(elsewhere.copy(title = "Soup from the phone", notes = stored.notes), repository.updated.last())
        assertNull(viewModel.uiState.value.conflict)
        assertEquals("soup", viewModel.uiState.value.savedRecipeId)
    }

    @Test
    fun loadSavedVersion_afterAConflict_replacesTheFormWithIt() = runTest {
        val elsewhere = stored.copy(title = "Soup from the tablet", steps = listOf("Just heat."), version = 4)
        val repository = FakeRepository(stored = stored, result = { throw DataException(DataError.Conflict(elsewhere)) })
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setTitle("Soup from the phone")
        viewModel.save()
        advanceUntilIdle()

        viewModel.loadSavedVersion()

        val state = viewModel.uiState.value
        assertNull(state.conflict)
        assertEquals("Soup from the tablet", state.title)
        assertEquals(listOf("Just heat."), state.steps.map(StepDraft::text))
        assertNull(state.savedRecipeId)
    }

    @Test
    fun dismissConflict_afterAConflict_keepsTheFormAsTyped() = runTest {
        val elsewhere = stored.copy(version = 4)
        val repository = FakeRepository(stored = stored, result = { throw DataException(DataError.Conflict(elsewhere)) })
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setTitle("Soup from the phone")
        viewModel.save()
        advanceUntilIdle()

        viewModel.dismissConflict()

        assertNull(viewModel.uiState.value.conflict)
        assertEquals("Soup from the phone", viewModel.uiState.value.title)
    }

    @Test
    fun init_newRecipe_startsWithTheDetailsClosed() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

        val state = viewModel.uiState.value

        assertFalse(state.detailsExpanded)
        assertTrue(state.details.isEmpty)
    }

    @Test
    fun toggleDetails_closed_opensThem() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

        viewModel.toggleDetails()

        assertTrue(viewModel.uiState.value.detailsExpanded)
    }

    @Test
    fun init_editingARecipeWithDetails_fillsThemAndOpensTheSection() = runTest {
        val recipe = stored.copy(
            source = RecipeSource(name = "Soups", author = "Ana", url = "https://example.com/soup"),
            yieldLabel = "2 litres",
            equipment = listOf("blender", "large pot"),
            cookMinutes = 90,
            tags = listOf("soup", "vegan"),
        )
        val viewModel = RecipeFormViewModel("soup", FakeRepository(stored = recipe), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.detailsExpanded)
        assertEquals("Better the next day.", state.details.notes)
        assertEquals(listOf("Soups", "Ana", "https://example.com/soup"), listOf(state.details.sourceName, state.details.sourceAuthor, state.details.sourceUrl))
        assertEquals("2 litres", state.details.yieldLabel)
        assertEquals(listOf("blender", "large pot"), state.details.equipment.map(EquipmentDraft::text))
        assertEquals(DurationDraft(minutes = "10"), state.details.prep)
        assertEquals(DurationDraft(hours = "1", minutes = "30"), state.details.cook)
        assertEquals(listOf("soup", "vegan"), state.details.tags)
    }

    @Test
    fun save_detailsFilledIn_sendsThemTrimmedWithoutBlankRows() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.setNotes(" Freezes well. ")
        viewModel.setYield(" 6 bowls ")
        viewModel.setSourceAuthor(" Ana ")
        viewModel.setSourceUrl("https://example.com/soup ")
        viewModel.setEquipment(0, " blender ")
        viewModel.addEquipment()
        viewModel.setTime(TimeKind.Prep, DurationDraft(minutes = "15"))
        viewModel.setTime(TimeKind.Cook, DurationDraft(hours = "1", minutes = ""))
        viewModel.setTime(TimeKind.Total, DurationDraft(hours = "2", minutes = "5"))
        viewModel.addTag("soup")
        viewModel.setTagInput("Weeknight ")

        viewModel.save()
        advanceUntilIdle()

        val sent = repository.created.single()
        assertEquals("Freezes well.", sent.notes)
        assertEquals("6 bowls", sent.yieldLabel)
        assertEquals(RecipeSource(author = "Ana", url = "https://example.com/soup"), sent.source)
        assertEquals(listOf("blender"), sent.equipment)
        assertEquals(listOf(15, 60, 125), listOf(sent.prepMinutes, sent.cookMinutes, sent.totalMinutes))
        assertEquals(listOf("soup", "weeknight"), sent.tags)
    }

    @Test
    fun save_detailsLeftEmpty_sendsNoneOfThem() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()

        viewModel.save()
        advanceUntilIdle()

        val sent = repository.created.single()
        assertEquals(
            listOf(null, null, null, null, null, null),
            listOf(sent.notes, sent.source, sent.yieldLabel, sent.prepMinutes, sent.cookMinutes, sent.totalMinutes),
        )
        assertEquals(emptyList(), sent.equipment + sent.tags)
    }

    @Test
    fun save_editingWithDetailsCleared_sendsThemEmpty() = runTest {
        val repository = FakeRepository(stored = stored)
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setNotes("")
        viewModel.setTime(TimeKind.Prep, DurationDraft())
        viewModel.removeTag("soup")

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(stored.copy(notes = null, prepMinutes = null, tags = emptyList())), repository.updated)
    }

    @Test
    fun setSourceUrl_notAWebAddress_flagsItAndCantSave() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()

        viewModel.setSourceUrl("example.com/soup")

        assertEquals(setOf(DetailsProblem.SourceUrl), viewModel.uiState.value.details.problems)
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun setTime_notWholeNumbers_flagsThatTimeAndCantSave() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()

        viewModel.setTime(TimeKind.Cook, DurationDraft(hours = "1.5"))

        assertEquals(setOf(DetailsProblem.CookTime), viewModel.uiState.value.details.problems)
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun setTime_totalLessThanPrepAndCook_flagsTheTotalAndCantSave() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.setTime(TimeKind.Prep, DurationDraft(minutes = "20"))
        viewModel.setTime(TimeKind.Cook, DurationDraft(minutes = "30"))

        viewModel.setTime(TimeKind.Total, DurationDraft(minutes = "45"))

        assertEquals(setOf(DetailsProblem.TotalTooShort), viewModel.uiState.value.details.problems)
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun removeEquipment_theOnlyRow_leavesAnEmptyRow() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.setEquipment(0, "blender")

        viewModel.removeEquipment(0)

        assertEquals(listOf(""), viewModel.uiState.value.details.equipment.map(EquipmentDraft::text))
    }

    @Test
    fun setTagInput_typingAPartOfExistingTags_suggestsThemStartingWithItFirst() = runTest(dispatcher) {
        val listed = listOf(
            stored.copy(tags = listOf("dessert", "weeknight")),
            stored.copy(tags = listOf("bread", "sweet dessert", "desserts")),
        )
        val viewModel = RecipeFormViewModel(null, FakeRepository(listed = listed), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.setTagInput("Dess")

        assertEquals(listOf("dessert", "desserts", "sweet dessert"), viewModel.uiState.value.tagSuggestions)
    }

    @Test
    fun setTagInput_tagAlreadyAdded_isNotSuggested() = runTest(dispatcher) {
        val listed = listOf(stored.copy(tags = listOf("dessert", "desserts")))
        val viewModel = RecipeFormViewModel(null, FakeRepository(listed = listed), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.addTag("dessert")

        viewModel.setTagInput("des")

        assertEquals(listOf("desserts"), viewModel.uiState.value.tagSuggestions)
    }

    @Test
    fun setTagInput_tagsCouldNotLoad_suggestsNothingAndStillAddsTags() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(listError = DataError.Network), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.setTagInput("dessert,")

        assertEquals(emptyList(), viewModel.uiState.value.tagSuggestions)
        assertEquals(listOf("dessert"), viewModel.uiState.value.details.tags)
    }

    @Test
    fun setTagInput_commasBetweenTags_addsEachBeforeTheLastComma() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

        viewModel.setTagInput("Dessert, quick,, ea")

        assertEquals(listOf("dessert", "quick"), viewModel.uiState.value.details.tags)
        assertEquals("ea", viewModel.uiState.value.details.tagInput)
    }

    @Test
    fun addTag_suggestionTapped_addsItOnceAndClearsWhatWasTyped() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.addTag("dessert")
        viewModel.setTagInput("des")

        viewModel.addTag("dessert")

        assertEquals(listOf("dessert"), viewModel.uiState.value.details.tags)
        assertEquals("", viewModel.uiState.value.details.tagInput)
    }

    @Test
    fun removeTag_addedTag_removesIt() {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.setTagInput("soup, vegan,")

        viewModel.removeTag("soup")

        assertEquals(listOf("vegan"), viewModel.uiState.value.details.tags)
    }

    @Test
    fun save_serverRejectsTimeAndEquipment_showsThemAndOpensTheDetails() = runTest(dispatcher) {
        val errors = listOf(
            FieldError("totalMinutes", "Too short."),
            FieldError("equipment[0]", "Bad item."),
            FieldError("source.url", "Bad URL."),
        )
        val viewModel = RecipeFormViewModel(null, failingWith(DataError.Invalid(errors)), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        viewModel.fillIn()
        viewModel.addEquipment()
        viewModel.setEquipment(1, "pot")

        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.detailsExpanded)
        assertEquals(
            mapOf(
                FormField.Time(TimeKind.Total) to "Too short.",
                FormField.Equipment(1) to "Bad item.",
                FormField.SourceUrl to "Bad URL.",
            ),
            state.serverErrors.mapValues { it.value.message },
        )
        assertEquals(emptyList(), state.otherErrors)
    }


    // Unsaved changes (RC-53).

    /** The draft the form left for a new recipe with [title], as the form writes it. */
    private fun newRecipeDraft(title: String) = RecipeDraft(
        recipeId = null,
        title = title,
        content = RecipeFormDraft(title, "2", "en", listOf(IngredientDraft(0, "flour")), listOf(StepDraft(0, "Mix.")), RecipeDetailsDraft()).encode(),
    )

    @Test
    fun back_nothingChanged_leaves() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.back()

        assertTrue(viewModel.uiState.value.left)
        assertFalse(viewModel.uiState.value.leaving)
    }

    @Test
    fun back_somethingChanged_asksFirst() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setTitle("Soup")

        viewModel.back()

        assertTrue(viewModel.uiState.value.leaving)
        assertFalse(viewModel.uiState.value.left)
    }

    @Test
    fun back_editLoadedAndUnchanged_leaves() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel("soup", FakeRepository(stored = stored), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.back()

        assertTrue(viewModel.uiState.value.left)
    }

    @Test
    fun keepEditing_askedBeforeLeaving_closesTheQuestionAndStays() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setTitle("Soup")
        viewModel.back()

        viewModel.keepEditing()

        assertFalse(viewModel.uiState.value.leaving)
        assertFalse(viewModel.uiState.value.left)
        assertEquals("Soup", viewModel.uiState.value.title)
    }

    @Test
    fun setTitle_typed_keepsADraftOnTheDevice() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.setTitle(" Soup ")
        advanceUntilIdle()

        val draft = drafts.draftsOf("cook-1").single()
        assertNull(draft.recipeId)
        assertEquals("Soup", draft.title)
        assertEquals(" Soup ", RecipeFormDraft.decode(draft.content)?.title)
    }

    @Test
    fun setTitle_changedBackToHowItWas_removesTheDraft() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setTitle("Soup")
        advanceUntilIdle()

        viewModel.setTitle("")
        advanceUntilIdle()

        assertEquals(emptyList(), drafts.draftsOf("cook-1"))
    }

    @Test
    fun setTitle_signedOut_keepsNoDraft() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, FakeAuthService(), FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.setTitle("Soup")
        advanceUntilIdle()

        assertEquals(emptyList(), drafts.draftsOf("cook-1"))
    }

    @Test
    fun discard_askedBeforeLeaving_removesTheDraftAndLeaves() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.setTitle("Soup")
        advanceUntilIdle()
        viewModel.back()

        viewModel.discard()
        advanceUntilIdle()

        assertEquals(emptyList(), drafts.draftsOf("cook-1"))
        assertTrue(viewModel.uiState.value.left)
        assertFalse(viewModel.uiState.value.leaving)
    }

    @Test
    fun saveAndLeave_askedBeforeLeaving_savesAndRemovesTheDraft() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = RecipeFormViewModel(null, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.fillIn()
        advanceUntilIdle()
        viewModel.back()

        viewModel.saveAndLeave()
        advanceUntilIdle()

        assertEquals("Tomato Soup", repository.created.single().title)
        assertEquals("new-id", viewModel.uiState.value.savedRecipeId)
        assertEquals(emptyList(), drafts.draftsOf("cook-1"))
    }

    @Test
    fun save_offline_keepsTheDraft() = runTest(dispatcher) {
        val viewModel = RecipeFormViewModel(null, failingWith(DataError.Network), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()
        viewModel.fillIn()

        viewModel.save()
        advanceUntilIdle()

        assertEquals(DataError.Network, viewModel.uiState.value.error)
        assertEquals("Tomato Soup", drafts.draftsOf("cook-1").single().title)
    }

    @Test
    fun init_draftFromLastTime_bringsItBackAndSaysSo() = runTest(dispatcher) {
        drafts.saveDraft("cook-1", newRecipeDraft("Bread"))

        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.restored)
        assertTrue(state.hasChanges)
        assertEquals("Bread", state.title)
        assertEquals(listOf("flour"), state.ingredients.map(IngredientDraft::name))
        assertEquals(listOf("Mix."), state.steps.map(StepDraft::text))
    }

    @Test
    fun init_anotherUsersDraft_startsEmpty() = runTest(dispatcher) {
        drafts.saveDraft("cook-2", newRecipeDraft("Bread"))

        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.restored)
        assertEquals("", viewModel.uiState.value.title)
    }

    @Test
    fun init_editDraftFromLastTimeWhileOffline_bringsItBackWithTheRecipe() = runTest(dispatcher) {
        val draft = RecipeFormDraft(
            "Tomato Soup (spicy)", "4", "es", emptyList(), listOf(StepDraft(0, "Simmer.")), RecipeDetailsDraft(), base = stored,
        )
        drafts.saveDraft("cook-1", RecipeDraft("soup", draft.title, draft.encode()))
        val repository = FakeRepository(loadError = DataError.Network)

        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.restored)
        assertFalse(state.loading)
        assertNull(state.loadError)
        assertEquals("Tomato Soup (spicy)", state.title)
    }

    @Test
    fun save_restoredEdit_updatesThatRecipeFromTheVersionItStartedFrom() = runTest(dispatcher) {
        val base = stored.copy(version = 3)
        val draft = RecipeFormDraft(
            "Tomato Soup (spicy)", "4", "es", listOf(IngredientDraft(0, "tomatoes")), listOf(StepDraft(0, "Simmer.")), RecipeDetailsDraft(), base = base,
        )
        drafts.saveDraft("cook-1", RecipeDraft("soup", draft.title, draft.encode()))
        val repository = FakeRepository(stored = stored.copy(version = 5))
        val viewModel = RecipeFormViewModel("soup", repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        val sent = repository.updated.single()
        assertEquals("soup", sent.id)
        assertEquals(3, sent.version)
        assertEquals("Tomato Soup (spicy)", sent.title)
    }

    @Test
    fun startOver_restoredNewRecipe_emptiesTheFormAndRemovesTheDraft() = runTest(dispatcher) {
        drafts.saveDraft("cook-1", newRecipeDraft("Bread"))
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.startOver()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("", state.title)
        assertFalse(state.restored)
        assertFalse(state.hasChanges)
        assertEquals(emptyList(), drafts.draftsOf("cook-1"))
    }

    @Test
    fun startOver_restoredEdit_showsTheRecipeAsTheEditStartedFromIt() = runTest(dispatcher) {
        val draft = RecipeFormDraft("Soup?", "4", "es", emptyList(), listOf(StepDraft(0, "Simmer.")), RecipeDetailsDraft(), base = stored)
        drafts.saveDraft("cook-1", RecipeDraft("soup", draft.title, draft.encode()))
        val viewModel = RecipeFormViewModel("soup", FakeRepository(loadError = DataError.Network), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.startOver()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Tomato Soup", state.title)
        assertFalse(state.restored)
        assertEquals(emptyList(), drafts.draftsOf("cook-1"))
    }

    @Test
    fun dismissRestored_noteShown_hidesItAndKeepsTheChanges() = runTest(dispatcher) {
        drafts.saveDraft("cook-1", newRecipeDraft("Bread"))
        val viewModel = RecipeFormViewModel(null, FakeRepository(), FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)
        advanceUntilIdle()

        viewModel.dismissRestored()

        assertFalse(viewModel.uiState.value.restored)
        assertEquals("Bread", viewModel.uiState.value.title)
    }

    // Saving again after a timeout (RC-126): the server tells a retry by its key.

    /** Fails the first save as a timeout does, whether or not the server stored it, then saves. */
    private fun timingOutOnce(stored: Recipe? = null): FakeRepository {
        var failed = false
        return FakeRepository(
            stored = stored,
            result = {
                if (!failed) {
                    failed = true
                    throw DataException(DataError.Network)
                }
                it.copy(id = it.id.ifEmpty { "new-id" })
            },
        )
    }

    private fun newForm(repository: RecipeRepository, recipeId: String? = null) =
        RecipeFormViewModel(recipeId, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

    @Test
    fun save_againAfterATimeout_sendsTheSameKeyAsTheNextAttemptWithTheLatestText() = runTest(dispatcher) {
        val repository = timingOutOnce()
        val viewModel = newForm(repository)
        advanceUntilIdle()
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()
        viewModel.setTitle("Spicy Tomato Soup")

        viewModel.save()
        advanceUntilIdle()

        val (first, second) = repository.keys
        assertEquals(1, first.attempt)
        assertEquals(first.copy(attempt = 2), second)
        assertEquals("Spicy Tomato Soup", repository.created.last().title)
        assertEquals("new-id", viewModel.uiState.value.savedRecipeId)
    }

    @Test
    fun save_draftReopenedAfterATimeout_sendsTheSameKeyAsTheNextAttempt() = runTest(dispatcher) {
        val repository = timingOutOnce()
        val closed = newForm(repository)
        advanceUntilIdle()
        closed.fillIn()
        closed.save()
        advanceUntilIdle()
        val reopened = newForm(repository)
        advanceUntilIdle()

        reopened.save()
        advanceUntilIdle()

        val (first, second) = repository.keys
        assertEquals(first.copy(attempt = 2), second)
        assertEquals("new-id", reopened.uiState.value.savedRecipeId)
    }

    @Test
    fun save_editAgainAfterATimeout_sendsTheSameKeyAsTheNextAttempt() = runTest(dispatcher) {
        val repository = timingOutOnce(stored = stored)
        val viewModel = newForm(repository, "soup")
        advanceUntilIdle()
        viewModel.setTitle("Spicy Tomato Soup")
        viewModel.save()
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        val (first, second) = repository.keys
        assertEquals(first.copy(attempt = 2), second)
        assertEquals("soup", viewModel.uiState.value.savedRecipeId)
    }

    @Test
    fun save_twoFormsWithTheSameContent_sendDifferentKeys() = runTest(dispatcher) {
        val repository = FakeRepository()
        val forms = List(2) {
            newForm(repository).also { form ->
                advanceUntilIdle()
                form.fillIn()
            }
        }

        forms.forEach(RecipeFormViewModel::save)
        advanceUntilIdle()

        assertEquals(2, repository.keys.map(SaveKey::id).distinct().size)
    }

    @Test
    fun startOver_newRecipeAfterATimeout_startsANewKey() = runTest(dispatcher) {
        val repository = timingOutOnce()
        val viewModel = newForm(repository)
        advanceUntilIdle()
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()

        viewModel.startOver()
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()

        val (first, second) = repository.keys
        assertNotEquals(first.id, second.id)
        assertEquals(1, second.attempt)
    }

    @Test
    fun save_newRecipeStoredThenChangedElsewhere_asksAndSavesOverIt() = runTest(dispatcher) {
        val elsewhere = stored.copy(id = "new-id", title = "Edited on a tablet", version = 2)
        val repository = FakeRepository(result = { throw DataException(DataError.Conflict(elsewhere)) })
        val viewModel = newForm(repository)
        advanceUntilIdle()
        viewModel.fillIn()
        viewModel.save()
        advanceUntilIdle()
        assertEquals(elsewhere, viewModel.uiState.value.conflict)
        repository.result = { it }

        viewModel.keepMyChanges()
        advanceUntilIdle()

        val sent = repository.updated.single()
        assertEquals("new-id" to 2, sent.id to sent.version)
        assertEquals("Tomato Soup", sent.title)
        assertEquals("new-id", viewModel.uiState.value.savedRecipeId)
    }

    // The warning about dietary labels (RC-31).

    private val veganCake = Recipe(
        id = "cake",
        title = "Cake",
        ingredients = listOf(
            Ingredient("flour", allergens = listOf("wheat")),
            Ingredient("butter", allergens = listOf("milk")),
            Ingredient("custard", recipeId = "custard", linkedAllergens = listOf("milk", "eggs")),
        ),
        steps = listOf("Bake."),
        servings = 8,
        dietaryLabels = listOf("vegan"),
    )

    private val milkAndEggs = listOf(LabelConflict(DietaryLabel.VEGAN, listOf(Allergen.MILK, Allergen.EGGS)))

    @Test
    fun save_veganWithMilkAndEggs_warnsAndSendsNothing() = runTest(dispatcher) {
        val repository = FakeRepository(stored = veganCake)
        val viewModel = newForm(repository, "cake")
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        assertEquals(milkAndEggs, viewModel.uiState.value.labelConflicts)
        assertFalse(viewModel.uiState.value.saving)
        assertEquals(emptyList(), repository.updated)
    }

    @Test
    fun saveDespiteLabels_afterTheWarning_savesTheRecipeWithItsLabelsAndAllergens() = runTest(dispatcher) {
        val repository = FakeRepository(stored = veganCake)
        val viewModel = newForm(repository, "cake")
        advanceUntilIdle()
        viewModel.save()

        viewModel.saveDespiteLabels()
        advanceUntilIdle()

        assertEquals(listOf(veganCake), repository.updated)
        assertEquals(emptyList(), viewModel.uiState.value.labelConflicts)
        assertEquals("cake", viewModel.uiState.value.savedRecipeId)
    }

    @Test
    fun dismissLabelConflicts_afterTheWarning_staysOnTheFormUnsaved() = runTest(dispatcher) {
        val repository = FakeRepository(stored = veganCake)
        val viewModel = newForm(repository, "cake")
        advanceUntilIdle()
        viewModel.setTitle("Birthday Cake")
        viewModel.save()

        viewModel.dismissLabelConflicts()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(emptyList(), state.labelConflicts)
        assertEquals("Birthday Cake", state.title)
        assertNull(state.savedRecipeId)
        assertEquals(emptyList(), repository.updated)
    }

    @Test
    fun save_contradictingIngredientsRemoved_savesWithoutAWarning() = runTest(dispatcher) {
        val repository = FakeRepository(stored = veganCake)
        val viewModel = newForm(repository, "cake")
        advanceUntilIdle()
        viewModel.removeIngredient(1)
        viewModel.removeIngredient(2)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(veganCake.copy(ingredients = veganCake.ingredients.take(1))), repository.updated)
    }

    @Test
    fun saveAndLeave_veganWithMilkAndEggs_warnsFirst() = runTest(dispatcher) {
        val repository = FakeRepository(stored = veganCake)
        val viewModel = newForm(repository, "cake")
        advanceUntilIdle()
        viewModel.setTitle("Birthday Cake")
        viewModel.back()

        viewModel.saveAndLeave()
        advanceUntilIdle()

        assertEquals(milkAndEggs, viewModel.uiState.value.labelConflicts)
        assertFalse(viewModel.uiState.value.leaving)
        assertEquals(emptyList(), repository.updated)
    }

    @Test
    fun save_restoredDraftOfALabeledRecipe_stillWarns() = runTest(dispatcher) {
        val first = newForm(FakeRepository(stored = veganCake), "cake")
        advanceUntilIdle()
        first.setTitle("Birthday Cake")
        advanceUntilIdle()
        val reopened = newForm(FakeRepository(loadError = DataError.Network), "cake")
        advanceUntilIdle()

        reopened.save()

        assertEquals(milkAndEggs, reopened.uiState.value.labelConflicts)
    }

    // Flagging allergens and picking dietary labels (RC-52).

    @Test
    fun setIngredientName_butter_suggestsMilkWithoutFlaggingIt() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = newForm(repository)
        viewModel.fillIn()

        viewModel.setIngredientName(0, "butter")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf("milk"), viewModel.uiState.value.ingredients.single().suggestedAllergens("en"))
        assertEquals(emptyList(), repository.created.single().ingredients.single().allergens)
    }

    @Test
    fun toggleIngredientAllergen_notFlagged_savesItWithThatIngredient() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = newForm(repository)
        viewModel.fillIn()
        viewModel.addIngredient()
        viewModel.setIngredientName(1, "butter")

        viewModel.toggleIngredientAllergen(1, "milk")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(emptyList(), listOf("milk")), repository.created.single().ingredients.map { it.allergens })
    }

    @Test
    fun toggleIngredientAllergen_flagged_takesTheFlagOff() = runTest(dispatcher) {
        val viewModel = newForm(FakeRepository(stored = veganCake), "cake")
        advanceUntilIdle()

        viewModel.toggleIngredientAllergen(1, "milk")

        assertEquals(emptyList(), viewModel.uiState.value.ingredients[1].allergens)
    }

    @Test
    fun toggleDietaryLabel_twoPicked_savesThemInTheListsOrder() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = newForm(repository)
        viewModel.fillIn()

        viewModel.toggleDietaryLabel("nut-free")
        viewModel.toggleDietaryLabel("vegan")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf("vegan", "nut-free"), repository.created.single().dietaryLabels)
    }

    @Test
    fun toggleDietaryLabel_contradictedOneTakenOff_endsTheWarningAndSavesWithoutIt() = runTest(dispatcher) {
        val repository = FakeRepository(stored = veganCake)
        val viewModel = newForm(repository, "cake")
        advanceUntilIdle()

        viewModel.toggleDietaryLabel("vegan")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(emptyList(), viewModel.uiState.value.currentLabelConflicts)
        assertEquals(listOf(veganCake.copy(dietaryLabels = emptyList())), repository.updated)
    }

    @Test
    fun toggleDietaryLabel_veganWithEggsInAnUnfinishedForm_warnsAtOnce() {
        val viewModel = newForm(FakeRepository())
        viewModel.setIngredientName(0, "eggs")
        viewModel.toggleIngredientAllergen(0, "eggs")

        viewModel.toggleDietaryLabel("vegan")

        val state = viewModel.uiState.value
        assertEquals(listOf(LabelConflict(DietaryLabel.VEGAN, listOf(Allergen.EGGS))), state.currentLabelConflicts)
        assertEquals(emptyList(), state.labelConflicts)
    }

    @Test
    fun init_draftWithLabelsAndAllergens_bringsThemBack() = runTest(dispatcher) {
        val first = newForm(FakeRepository())
        first.setIngredientName(0, "butter")
        first.toggleIngredientAllergen(0, "milk")
        first.toggleDietaryLabel("vegetarian")
        advanceUntilIdle()

        val reopened = newForm(FakeRepository())
        advanceUntilIdle()

        val state = reopened.uiState.value
        assertEquals(listOf("vegetarian"), state.dietaryLabels)
        assertEquals(listOf("milk"), state.ingredients.single().allergens)
        assertTrue(state.restored)
    }

    @Test
    fun init_editDraftFromBeforeLabels_keepsTheRecipesLabels() = runTest(dispatcher) {
        val old = RecipeFormDraft("Birthday Cake", "8", "en", emptyList(), emptyList(), RecipeDetailsDraft(), base = veganCake)
        drafts.saveDraft("cook-1", RecipeDraft("cake", "Birthday Cake", old.encode()))

        val viewModel = newForm(FakeRepository(stored = veganCake), "cake")
        advanceUntilIdle()

        assertEquals("Birthday Cake", viewModel.uiState.value.title)
        assertEquals(listOf("vegan"), viewModel.uiState.value.dietaryLabels)
    }

    @Test
    fun save_serverRejectsAllergenAndLabel_showsEachOnItsField() = runTest(dispatcher) {
        val allergen = FieldError("ingredients[0].allergens", FieldErrorCode.INVALID_ALLERGEN, "Unknown allergen.")
        val label = FieldError("dietaryLabels", FieldErrorCode.INVALID_DIETARY_LABEL, "Unknown dietary label.")
        val viewModel = newForm(failingWith(DataError.Invalid(listOf(allergen, label))))
        viewModel.fillIn()

        viewModel.save()
        advanceUntilIdle()

        val expected = mapOf(FormField.Ingredient(0, IngredientPart.Allergens) to allergen, FormField.DietaryLabels to label)
        assertEquals(expected, viewModel.uiState.value.serverErrors)
    }

    // Photos (RC-50).

    private val photographed get() = stored.copy(images = listOf(RecipeImage("a", "Whole"), RecipeImage("b"), RecipeImage("c")))

    private fun picked(count: Int = 1) = List(count) { PickedPhoto { byteArrayOf(it.toByte()) } }

    private val RecipeFormViewModel.photoRows get() = uiState.value.photos

    @Test
    fun addPhotos_twoPicked_addsThemInOrderAndKeepsThemWithTheDraft() = runTest(dispatcher) {
        val viewModel = newForm(FakeRepository())

        viewModel.addPhotos(picked(2))
        advanceUntilIdle()

        assertEquals(listOf<String?>("photo-1", "photo-2"), viewModel.photoRows.map { it.file })
        assertEquals(0, viewModel.uiState.value.preparingPhotos)
        assertEquals(listOf("photo-1", "photo-2"), drafts.draftsOf("cook-1").single().photos)
    }

    @Test
    fun addPhotos_moreThanFit_keepsTen() = runTest(dispatcher) {
        val viewModel = newForm(FakeRepository())

        viewModel.addPhotos(picked(12))
        advanceUntilIdle()

        assertEquals(10, viewModel.photoRows.size)
        assertEquals(0, viewModel.uiState.value.photoRoom)
        assertNull(viewModel.uiState.value.photoProblem)
    }

    @Test
    fun addPhotos_oneCantBeRead_saysSoAndAddsTheOther() = runTest(dispatcher) {
        val viewModel = newForm(FakeRepository())

        viewModel.addPhotos(listOf(PickedPhoto { null }) + picked())
        advanceUntilIdle()

        assertEquals(PhotoProblem.Unreadable, viewModel.uiState.value.photoProblem)
        assertEquals(1, viewModel.photoRows.size)
    }

    @Test
    fun addPhotos_beforeTheDraftIsBack_addsThemToTheDraftsPhotos() = runTest(dispatcher) {
        photos.photos["old"] = byteArrayOf(1)
        val content = RecipeFormDraft(
            "Bread", "2", "en", listOf(IngredientDraft(0)), listOf(StepDraft(0)), RecipeDetailsDraft(),
            photos = listOf(PhotoDraft(4, file = "old", altText = "Crust")),
        ).encode()
        drafts.saveDraft("cook-1", RecipeDraft(null, "Bread", content, listOf("old")))
        val viewModel = newForm(FakeRepository())

        viewModel.addPhotos(picked())
        advanceUntilIdle()

        assertEquals("Bread", viewModel.uiState.value.title)
        assertEquals(listOf(PhotoDraft(4, file = "old", altText = "Crust"), PhotoDraft(5, file = "photo-1")), viewModel.photoRows)
    }

    @Test
    fun init_draftWhosePhotoFileIsGone_leavesThatPhotoOut() = runTest(dispatcher) {
        val content = RecipeFormDraft(
            "Bread", "2", "en", listOf(IngredientDraft(0)), listOf(StepDraft(0)), RecipeDetailsDraft(),
            photos = listOf(PhotoDraft(0, file = "gone")),
        ).encode()
        drafts.saveDraft("cook-1", RecipeDraft(null, "Bread", content, listOf("gone")))

        val viewModel = newForm(FakeRepository())
        advanceUntilIdle()

        assertEquals("Bread", viewModel.uiState.value.title)
        assertEquals(emptyList(), viewModel.photoRows)
    }

    @Test
    fun init_editDraftFromBeforePhotos_keepsTheRecipesPhotos() = runTest(dispatcher) {
        val content = RecipeFormDraft(
            "Broth", "2", "en", listOf(IngredientDraft(0, "water")), listOf(StepDraft(0, "Boil.")), RecipeDetailsDraft(), base = photographed,
        ).encode()
        drafts.saveDraft("cook-1", RecipeDraft("soup", "Broth", content))

        val viewModel = newForm(FakeRepository(stored = photographed), "soup")
        advanceUntilIdle()

        assertEquals("Broth", viewModel.uiState.value.title)
        assertEquals(listOf<String?>("a", "b", "c"), viewModel.photoRows.map { it.imageId })
    }

    @Test
    fun setPhotoText_longerThanAllowed_cutsItOff() = runTest(dispatcher) {
        val viewModel = newForm(FakeRepository(stored = photographed), "soup")
        advanceUntilIdle()

        viewModel.setPhotoText(1, "x".repeat(600))

        assertEquals(500, viewModel.photoRows[1].altText.length)
        assertTrue(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun makeCover_thirdPhoto_putsItFirst() = runTest(dispatcher) {
        val viewModel = newForm(FakeRepository(stored = photographed), "soup")
        advanceUntilIdle()

        viewModel.makeCover(2)

        assertEquals(listOf<String?>("c", "a", "b"), viewModel.photoRows.map { it.imageId })
    }

    @Test
    fun save_newRecipeWithPhotos_uploadsThemToTheSavedRecipeAndOpensIt() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = newForm(repository)
        viewModel.fillIn()
        viewModel.addPhotos(picked(2))
        advanceUntilIdle()
        viewModel.setPhotoText(0, " Red soup ")

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(Triple("new-id", "Red soup", "photo-1"), Triple("new-id", null, "photo-2")), repository.uploads.toList())
        assertEquals(emptyList(), repository.arrangements)
        assertEquals("new-id", viewModel.uiState.value.savedRecipeId)
        assertEquals(emptyList(), drafts.draftsOf("cook-1"))
    }

    @Test
    fun save_onlyPhotosChanged_sendsOrderTextAndRemovalsWithoutSavingTheRecipe() = runTest(dispatcher) {
        val repository = FakeRepository(stored = photographed)
        val viewModel = newForm(repository, "soup")
        advanceUntilIdle()
        viewModel.makeCover(2)
        viewModel.removePhoto(1)
        viewModel.setPhotoText(0, "Bowl")

        viewModel.save()
        advanceUntilIdle()

        val expected = RecipeImageArrangement(listOf(RecipeImage("c"), RecipeImage("a", "Bowl")), removed = listOf("b"))
        assertEquals(listOf(expected), repository.arrangements)
        assertEquals(emptyList(), repository.updated)
        assertEquals("soup", viewModel.uiState.value.savedRecipeId)
    }

    @Test
    fun save_photosUnchanged_sendsNothingAboutThem() = runTest(dispatcher) {
        val repository = FakeRepository(stored = photographed)
        val viewModel = newForm(repository, "soup")
        advanceUntilIdle()
        viewModel.setTitle("Broth")

        viewModel.save()
        advanceUntilIdle()

        assertEquals(1, repository.updated.size)
        assertEquals(emptyList(), repository.uploads.toList())
        assertEquals(emptyList(), repository.arrangements)
    }

    @Test
    fun save_newRecipesPhotoFails_savesTheRestAndStaysAsAnEditOfTheSavedRecipe() = runTest(dispatcher) {
        val repository = FakeRepository().apply { failingUploads += "photo-1" }
        val viewModel = newForm(repository)
        viewModel.fillIn()
        viewModel.addPhotos(picked(2))
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, repository.created.size)
        assertEquals(listOf(null, "stored-photo-2"), state.photos.map { it.imageId })
        assertEquals<Map<Long, PhotoUpload>>(mapOf(0L to PhotoUpload.Failed(DataError.Network)), state.photoUploads)
        assertTrue(state.photosLeft && state.editing && !state.saving)
        assertNull(state.savedRecipeId)
        val draft = drafts.draftsOf("cook-1").single()
        assertEquals("new-id", draft.recipeId)
        assertEquals(listOf("photo-1"), draft.photos)
    }

    @Test
    fun retryPhoto_lastOneLeft_uploadsItWithTheSameKeyRestoresTheOrderAndCloses() = runTest(dispatcher) {
        val repository = FakeRepository().apply { failingUploads += "photo-1" }
        val viewModel = newForm(repository)
        viewModel.fillIn()
        viewModel.addPhotos(picked(2))
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()
        repository.failingUploads.clear()

        viewModel.retryPhoto(0)
        advanceUntilIdle()

        assertEquals(listOf("photo-1", "photo-2", "photo-1"), repository.uploads.map { it.third })
        assertEquals(1, repository.created.size)
        assertEquals(listOf("stored-photo-1", "stored-photo-2"), repository.arrangements.last().images.map { it.id })
        assertEquals("new-id", viewModel.uiState.value.savedRecipeId)
        assertEquals(emptyList(), drafts.draftsOf("cook-1"))
    }

    @Test
    fun retryPhoto_titleChangedSince_uploadsItAndKeepsTheFormOpen() = runTest(dispatcher) {
        val repository = FakeRepository().apply { failingUploads += "photo-1" }
        val viewModel = newForm(repository)
        viewModel.fillIn()
        viewModel.addPhotos(picked())
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()
        repository.failingUploads.clear()
        viewModel.setTitle("Spicy soup")

        viewModel.retryPhoto(0)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.savedRecipeId)
        assertFalse(state.photosLeft)
        assertTrue(state.hasChanges)
    }

    @Test
    fun removePhoto_theFailedOne_leavesNothingToSave() = runTest(dispatcher) {
        val repository = FakeRepository().apply { failingUploads += "photo-1" }
        val viewModel = newForm(repository)
        viewModel.fillIn()
        viewModel.addPhotos(picked())
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()

        viewModel.removePhoto(0)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.photosLeft)
        assertFalse(viewModel.uiState.value.hasChanges)
        assertEquals(emptyList(), drafts.draftsOf("cook-1"))
    }

    @Test
    fun save_arrangingFails_saysSoAndSavesOnlyThePhotosNextTime() = runTest(dispatcher) {
        val repository = FakeRepository(stored = photographed).apply { arrangeError = DataError.Network }
        val viewModel = newForm(repository, "soup")
        advanceUntilIdle()
        viewModel.setTitle("Broth")
        viewModel.removePhoto(0)
        viewModel.save()
        advanceUntilIdle()
        val error = viewModel.uiState.value.error
        repository.arrangeError = null

        viewModel.save()
        advanceUntilIdle()

        assertEquals(DataError.Network, error)
        assertEquals(1, repository.updated.size)
        assertEquals(listOf("a"), repository.arrangements.single().removed)
        assertEquals("soup", viewModel.uiState.value.savedRecipeId)
    }

    @Test
    fun keepMyChanges_photoAddedElsewhere_doesntRemoveIt() = runTest(dispatcher) {
        val current = photographed.copy(version = photographed.version + 1, images = photographed.images + RecipeImage("elsewhere"))
        var conflicted = false
        val repository = FakeRepository(
            stored = photographed,
            result = {
                if (!conflicted) {
                    conflicted = true
                    throw DataException(DataError.Conflict(current))
                }
                it
            },
        )
        val viewModel = newForm(repository, "soup")
        advanceUntilIdle()
        viewModel.setTitle("Broth")
        viewModel.removePhoto(0)
        viewModel.save()
        advanceUntilIdle()

        viewModel.keepMyChanges()
        advanceUntilIdle()

        assertEquals(listOf("a"), repository.arrangements.single().removed)
        assertEquals("soup", viewModel.uiState.value.savedRecipeId)
    }

    // Ingredients made from another recipe (RC-121).

    private val crust = Recipe("crust", "Pie Crust", ingredients = listOf(Ingredient("butter", allergens = listOf("milk"))))
    private val crustUser = Recipe("tart", "Tart", ingredients = listOf(Ingredient("crust", recipeId = "crust")))

    @Test
    fun linkIngredient_rowWithoutAName_takesTheTitleAndSavesTheId() = runTest(dispatcher) {
        val repository = FakeRepository(listed = listOf(crust))
        val viewModel = newForm(repository)
        viewModel.fillIn()
        viewModel.setIngredientName(0, "")
        viewModel.openLinkPicker(0)
        advanceUntilIdle()

        viewModel.linkIngredient("crust")
        viewModel.save()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.linkingKey)
        assertEquals("Pie Crust" to "crust", repository.created.single().ingredients.single().let { it.name to it.recipeId })
    }

    @Test
    fun linkIngredient_rowWithAName_keepsIt() = runTest(dispatcher) {
        val viewModel = newForm(FakeRepository(listed = listOf(crust)))
        viewModel.setIngredientName(0, "chilled crust")
        viewModel.openLinkPicker(0)
        advanceUntilIdle()

        viewModel.linkIngredient("crust")

        val row = viewModel.uiState.value.ingredients.single()
        assertEquals("chilled crust", row.name)
        assertEquals("crust", row.recipeId)
        assertEquals(listOf("milk"), row.linkedAllergens)
    }

    @Test
    fun linkIngredient_wouldMakeALoop_linksNothing() = runTest(dispatcher) {
        val viewModel = newForm(FakeRepository(stored = crust, listed = listOf(crust, crustUser)), recipeId = "crust")
        advanceUntilIdle()
        viewModel.openLinkPicker(0)
        advanceUntilIdle()

        viewModel.linkIngredient("tart")

        assertNull(viewModel.uiState.value.ingredients.single().recipeId)
        assertEquals(0L, viewModel.uiState.value.linkingKey)
    }

    @Test
    fun unlinkIngredient_linkedRow_savesAPlainIngredientWithTheRest() = runTest(dispatcher) {
        val linked = Ingredient("crust", quantity = 2.0, unit = "cup", note = "cold", recipeId = "crust", linkedAllergens = listOf("milk"))
        val pie = Recipe("pie", "Pie", servings = 8, ingredients = listOf(linked), steps = listOf("Bake."))
        val repository = FakeRepository(stored = pie, listed = listOf(crust, pie))
        val viewModel = newForm(repository, recipeId = "pie")
        advanceUntilIdle()

        viewModel.unlinkIngredient(0)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(Ingredient("crust", quantity = 2.0, unit = "cup", note = "cold"), repository.updated.single().ingredients.single())
    }

    @Test
    fun closeLinkPicker_nothingPicked_leavesTheRowAsItWas() = runTest(dispatcher) {
        val viewModel = newForm(FakeRepository(listed = listOf(crust)))
        viewModel.openLinkPicker(0)
        advanceUntilIdle()

        viewModel.closeLinkPicker()

        assertNull(viewModel.uiState.value.linkingKey)
        assertEquals(IngredientDraft(key = 0), viewModel.uiState.value.ingredients.single())
    }

    @Test
    fun openLinkPicker_recipeAddedSinceTheFormOpened_offersIt() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = newForm(repository)
        advanceUntilIdle()
        repository.listed = listOf(crust)

        viewModel.openLinkPicker(0)
        advanceUntilIdle()

        assertEquals(listOf(crust), viewModel.uiState.value.recipes)
    }

    @Test
    fun openLinkPicker_offlineAfterTheRecipesLoaded_keepsThem() = runTest(dispatcher) {
        val repository = FakeRepository(listed = listOf(crust))
        val viewModel = newForm(repository)
        advanceUntilIdle()
        repository.listError = DataError.Network

        viewModel.openLinkPicker(0)
        advanceUntilIdle()

        assertEquals(listOf(crust), viewModel.uiState.value.recipes)
    }

    @Test
    fun loadRecipes_afterAFailure_loadsThemAndClearsTheError() = runTest(dispatcher) {
        val repository = FakeRepository(listed = listOf(crust), listError = DataError.Network)
        val viewModel = newForm(repository)
        advanceUntilIdle()
        val failed = viewModel.uiState.value
        repository.listError = null

        viewModel.loadRecipes()
        advanceUntilIdle()

        assertEquals(DataError.Network, failed.recipesError)
        assertNull(failed.recipes)
        assertNull(viewModel.uiState.value.recipesError)
        assertEquals(listOf(crust), viewModel.uiState.value.recipes)
    }

    @Test
    fun save_serverFindsALinkLoop_showsItOnThatRowUntilTheLinkIsRemoved() = runTest(dispatcher) {
        val loop = FieldError("ingredients[0].recipeId", FieldErrorCode.LINK_LOOP, "Loop")
        val repository = failingWith(DataError.Invalid(listOf(loop)))
        repository.listed = listOf(crust)
        val viewModel = newForm(repository)
        viewModel.fillIn()
        viewModel.addIngredient()
        viewModel.setIngredientName(1, "crust")
        viewModel.removeIngredient(0)
        viewModel.openLinkPicker(1)
        advanceUntilIdle()
        viewModel.linkIngredient("crust")
        viewModel.save()
        advanceUntilIdle()
        val shown = viewModel.uiState.value.serverErrors

        viewModel.unlinkIngredient(1)

        assertEquals(mapOf<FormField, FieldError>(FormField.Ingredient(1, IngredientPart.Link) to loop), shown)
        assertEquals(emptyMap(), viewModel.uiState.value.serverErrors)
    }

    // Links that stay on a version (RC-120).

    private fun pieWith(crustLink: Ingredient) = Recipe("pie", "Pie", servings = 8, ingredients = listOf(crustLink), steps = listOf("Bake."))

    @Test
    fun linkIngredient_nothingElseChosen_followsTheLatestVersion() = runTest(dispatcher) {
        val repository = FakeRepository(listed = listOf(crust.copy(version = 4)))
        val viewModel = newForm(repository)
        viewModel.fillIn()
        viewModel.openLinkPicker(0)
        advanceUntilIdle()

        viewModel.linkIngredient("crust")
        viewModel.save()
        advanceUntilIdle()

        assertNull(repository.created.single().ingredients.single().recipeVersion)
    }

    @Test
    fun keepIngredientVersion_recipeEditedBeforeSaving_staysOnTheLatestVersionWhenSaved() = runTest(dispatcher) {
        val repository = FakeRepository(stored = pieWith(Ingredient("crust", recipeId = "crust")), listed = listOf(crust))
        val viewModel = newForm(repository, recipeId = "pie")
        advanceUntilIdle()
        viewModel.keepIngredientVersion(0, true)
        repository.others = mapOf("crust" to crust.copy(version = 5))

        viewModel.save()
        advanceUntilIdle()

        assertEquals(5, repository.updated.single().ingredients.single().recipeVersion)
    }

    @Test
    fun keepIngredientVersion_turnedOff_followsTheLatestWithItsAllergens() = runTest(dispatcher) {
        val kept = Ingredient("crust", recipeId = "crust", recipeVersion = 1, newerRecipeVersion = 2, linkedAllergens = listOf("wheat"))
        val repository = FakeRepository(stored = pieWith(kept), listed = listOf(crust.copy(version = 2)))
        val viewModel = newForm(repository, recipeId = "pie")
        advanceUntilIdle()

        viewModel.keepIngredientVersion(0, false)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(Ingredient("crust", recipeId = "crust", linkedAllergens = listOf("milk")), repository.updated.single().ingredients.single())
    }

    @Test
    fun save_linkAlreadyOnAVersion_keepsThatVersion() = runTest(dispatcher) {
        val kept = Ingredient("crust", recipeId = "crust", recipeVersion = 1, newerRecipeVersion = 2)
        val repository = FakeRepository(stored = pieWith(kept), listed = listOf(crust.copy(version = 2)))
        val viewModel = newForm(repository, recipeId = "pie")
        advanceUntilIdle()

        viewModel.setTitle("Better Pie")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(1, repository.updated.single().ingredients.single().recipeVersion)
    }

    @Test
    fun save_versionToKeepCantBeLookedUp_saysWhyAndKeepsTheForm() = runTest(dispatcher) {
        val repository = FakeRepository(stored = pieWith(Ingredient("crust", recipeId = "crust")), listed = listOf(crust))
        val viewModel = newForm(repository, recipeId = "pie")
        advanceUntilIdle()
        viewModel.keepIngredientVersion(0, true)
        repository.loadError = DataError.Network

        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(DataError.Network, state.error)
        assertTrue(state.ingredients.single().keepVersion)
        assertFalse(state.saving)
        assertEquals(emptyList(), repository.updated)
    }

    @Test
    fun linkIngredient_rowKeptAVersionOfAnotherRecipe_followsTheNewOnesLatest() = runTest(dispatcher) {
        val kept = Ingredient("crust", recipeId = "crust", recipeVersion = 1, newerRecipeVersion = 2)
        val dough = Recipe("dough", "Dough")
        val viewModel = newForm(FakeRepository(stored = pieWith(kept), listed = listOf(crust, dough)), recipeId = "pie")
        advanceUntilIdle()
        viewModel.openLinkPicker(0)
        advanceUntilIdle()

        viewModel.linkIngredient("dough")

        assertEquals("dough", viewModel.uiState.value.ingredients.single().recipeId)
        assertFalse(viewModel.uiState.value.ingredients.single().keepVersion)
        assertNull(viewModel.uiState.value.ingredients.single().recipeVersion)
    }

    @Test
    fun save_photoLeftAfterKeepingAVersion_showsTheVersionAndHasNoOtherChanges() = runTest(dispatcher) {
        val repository = FakeRepository(stored = pieWith(Ingredient("crust", recipeId = "crust")), listed = listOf(crust))
        repository.others = mapOf("crust" to crust.copy(version = 3))
        repository.arrangeError = DataError.Network
        repository.stored = repository.stored?.copy(images = listOf(RecipeImage("a"), RecipeImage("b")))
        val viewModel = newForm(repository, recipeId = "pie")
        advanceUntilIdle()
        viewModel.movePhoto(0, 1)
        viewModel.keepIngredientVersion(0, true)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.ingredients.single().recipeVersion)
        assertTrue(viewModel.uiState.value.onlyPhotosChanged)
    }

    // The yield's other form (RC-118).

    private fun yieldForm(repository: FakeRepository = FakeRepository(), id: String? = null) =
        RecipeFormViewModel(id, repository, FakeLanguageNames(), drafts, cook, FakeNumberFormat(), photos)

    private fun RecipeFormViewModel.otherForm() = uiState.value.let { it.details.otherYieldFormText(it.languageTag) }

    @Test
    fun setYield_englishRecipe_suggestsTheOtherForm() {
        val viewModel = yieldForm()
        viewModel.setLanguage("en")

        val suggested = listOf("1 pie", "24 cookies", "one loaf").map {
            viewModel.setYield(it)
            viewModel.otherForm()
        }

        assertEquals(listOf("pies", "cookie", ""), suggested)
    }

    @Test
    fun setYield_otherLanguage_suggestsNothing() {
        val viewModel = yieldForm()
        viewModel.setLanguage("es")

        viewModel.setYield("1 torta")

        assertEquals("", viewModel.otherForm())
    }

    @Test
    fun setYield_afterTheOtherFormWasChanged_keepsItOnlyForTheSameItem() {
        val viewModel = yieldForm()
        viewModel.setLanguage("en")
        viewModel.setYield("1 pie")
        viewModel.setOtherYieldForm("big pies")

        val forms = listOf("", "½ pie", "1 pie", "1 tart").map {
            viewModel.setYield(it)
            viewModel.otherForm()
        }

        assertEquals(listOf("", "", "big pies", "tarts"), forms)
    }

    @Test
    fun save_yieldWithASuggestedForm_sendsTextAndParts() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = yieldForm(repository)
        viewModel.fillIn()
        viewModel.setLanguage("en")
        viewModel.setYield("1 pie")

        viewModel.save()
        advanceUntilIdle()

        val sent = repository.created.single()
        assertEquals("1 pie" to YieldParts(1.0, "pie", "pies"), sent.yieldLabel to sent.yieldParts)
    }

    @Test
    fun save_editingAYieldWithoutItsOtherForm_addsNoGuess() = runTest {
        val recipe = stored.copy(yieldLabel = "1 pie", yieldParts = YieldParts(1.0, "pie"))
        val repository = FakeRepository(stored = recipe)
        val viewModel = yieldForm(repository, "soup")
        advanceUntilIdle()
        viewModel.setNotes("New notes.")

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(recipe.copy(notes = "New notes.")), repository.updated)
    }

    @Test
    fun save_editingYieldIntoFreeText_dropsTheParts() = runTest {
        val repository = FakeRepository(stored = stored.copy(yieldLabel = "1 pie", yieldParts = YieldParts(1.0, "pie", "pies")))
        val viewModel = yieldForm(repository, "soup")
        advanceUntilIdle()
        viewModel.setYield("2-3 pies")

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(stored.copy(yieldLabel = "2-3 pies")), repository.updated)
    }
}
