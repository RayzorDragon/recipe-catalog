package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.FakeAiUsageRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.IngredientText
import io.github.rayzordragon.recipecatalog.data.RecipeText
import io.github.rayzordragon.recipecatalog.data.RecipeTranslation
import io.github.rayzordragon.recipecatalog.data.UsageDecision
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.*
import kotlin.time.Duration.Companion.seconds

class RecipeTranslationServiceTest {

    private val recipe = Recipe(
        id = "beans",
        title = "Beans",
        ingredients = listOf(Ingredient("beans", 2.0, "cup", note = "soaked"), Ingredient("salt", note = " ")),
        steps = listOf("Boil.", "Serve."),
        equipment = listOf("pot"),
        notes = "Good with rice.",
        servings = 4,
        prepMinutes = 5,
        version = 3,
    )
    private val spanish = RecipeText(
        title = "Habichuelas",
        ingredients = listOf(IngredientText("habichuelas", "remojadas"), IngredientText("sal")),
        steps = listOf("Hierve.", "Sirve."),
        equipment = listOf("olla"),
        notes = "Buenas con arroz.",
    )
    private val recipes = FakeRecipeRepository(listOf(recipe))

    private fun translate(translator: RecipeTranslator?, language: String = "es", id: String = "beans") =
        runBlocking { service(translator, this).translate(id, language, userId = "ada") }

    private val usage = FakeAiUsageRepository()

    private fun service(translator: RecipeTranslator?, scope: CoroutineScope) =
        RecipeTranslationService(recipes, translator, AiBudget(usage, AiBudgetConfig(), emails = null, scope), scope)

    private fun stored() = runBlocking { recipes.translations("beans") }

    @Test
    fun translate_goodAnswer_savesItAsAnUnreviewedMachineTranslation() {
        val result = translate(FakeRecipeTranslator(TranslatorAnswer.Translated(spanish)))

        val expected = RecipeTranslation(spanish, machineTranslated = true, reviewed = false, recipeVersion = 3)
        assertEquals(TranslateResult.Done(expected), result)
        assertEquals(mapOf("es" to expected), stored())
    }

    @Test
    fun translate_recipeWithAmountsAndTimes_sendsOnlyItsText() {
        val translator = FakeRecipeTranslator(TranslatorAnswer.Translated(spanish))

        translate(translator)

        val text = RecipeText(
            title = "Beans",
            ingredients = listOf(IngredientText("beans", "soaked"), IngredientText("salt")),
            steps = listOf("Boil.", "Serve."),
            equipment = listOf("pot"),
            notes = "Good with rice.",
        )
        assertEquals(listOf(FakeRecipeTranslator.Request(text, from = "en", to = "es")), translator.requests)
    }

    @Test
    fun translate_partsMissingOrAdded_savesNothing() {
        val wrong = listOf(
            spanish.copy(title = " "),
            spanish.copy(ingredients = spanish.ingredients.take(1)),
            spanish.copy(ingredients = spanish.ingredients + IngredientText("agua")),
            spanish.copy(ingredients = listOf(IngredientText("habichuelas remojadas"), IngredientText("sal"))),
            spanish.copy(ingredients = listOf(IngredientText("", "remojadas"), IngredientText("sal"))),
            spanish.copy(steps = listOf("Hierve y sirve.")),
            spanish.copy(steps = listOf("Hierve.", "")),
            spanish.copy(equipment = emptyList()),
            spanish.copy(notes = null),
        )

        val results = wrong.map { text -> translate(FakeRecipeTranslator(*Array(2) { TranslatorAnswer.Translated(text) })) }

        assertEquals(List<TranslateResult>(wrong.size) { TranslateResult.Failed }, results)
        assertEquals(emptyMap(), stored())
    }

    @Test
    fun translate_firstAnswerIsBad_asksOnceMore() {
        val translator = FakeRecipeTranslator(TranslatorAnswer.Unusable(), TranslatorAnswer.Translated(spanish))

        val result = translate(translator)

        assertIs<TranslateResult.Done>(result)
        assertEquals(2, translator.requests.size)
    }

    @Test
    fun translate_translatorUnavailable_failsWithoutAskingAgain() {
        val translator = FakeRecipeTranslator(TranslatorAnswer.Unavailable())

        val result = translate(translator)

        assertEquals(TranslateResult.Failed, result)
        assertEquals(1, translator.requests.size)
        assertEquals(emptyMap(), stored())
    }

    @Test
    fun translate_currentTranslationStored_returnsItWithoutAsking() {
        val reviewed = RecipeTranslation(spanish, machineTranslated = false, reviewed = true, recipeVersion = 3)
        runBlocking { recipes.saveTranslation("beans", "es", reviewed) }
        val translator = FakeRecipeTranslator()

        val result = translate(translator)

        assertEquals(TranslateResult.Done(reviewed), result)
        assertEquals(emptyList(), translator.requests)
    }

    @Test
    fun translate_storedOneIsFromAnOlderVersion_replacesIt() {
        val old = RecipeTranslation(spanish.copy(title = "Vieja"), machineTranslated = true, reviewed = false, recipeVersion = 2)
        runBlocking { recipes.saveTranslation("beans", "es", old) }

        translate(FakeRecipeTranslator(TranslatorAnswer.Translated(spanish)))

        assertEquals("Habichuelas" to 3, stored().getValue("es").let { it.text.title to it.recipeVersion })
    }

    // Edits that keep a translation, and those that don't (RC-78).

    /** What [RecipeTranslationService.stored] gives after a reviewed translation of [recipe] and then these [edits]. */
    private fun storedAfter(vararg edits: (Recipe) -> Recipe): RecipeTranslation? = runBlocking {
        val recipes = FakeRecipeRepository(listOf(recipe))
        recipes.saveTranslation("beans", "es", reviewed)
        edits.forEach { edit -> recipes.save(edit(recipes.byId("beans")!!)) }
        RecipeTranslationService(recipes, translator = null, budget = null, scope = this).stored("beans", "es")
    }

    private val reviewed = RecipeTranslation(spanish, machineTranslated = true, reviewed = true, recipeVersion = 3)

    private val doubled = { recipe: Recipe ->
        recipe.copy(
            ingredients = recipe.ingredients.map { it.copy(quantity = 4.0, unit = "can") },
            servings = 8,
            prepMinutes = 10,
            cookMinutes = 90,
        )
    }

    @Test
    fun stored_editsOutsideTheText_keepsItReviewedForTheNewVersion() {
        val translation = storedAfter(doubled, { it.copy(tags = listOf("dinner")) })

        assertEquals(reviewed.copy(recipeVersion = 5), translation)
    }

    @Test
    fun stored_textOrLanguageEdited_isOutOfDate() {
        val edits = listOf<(Recipe) -> Recipe>(
            { it.copy(title = "Stewed beans") },
            { it.copy(language = "fr") },
            { it.copy(ingredients = it.ingredients.reversed()) },
            { it.copy(ingredients = it.ingredients + Ingredient("water")) },
            { it.copy(ingredients = it.ingredients.take(1)) },
            { it.copy(ingredients = it.ingredients.map { line -> line.copy(note = "dried") }) },
            { it.copy(steps = it.steps.reversed()) },
            { it.copy(steps = it.steps + "Eat.") },
            { it.copy(equipment = listOf("pan")) },
            { it.copy(notes = null) },
        )

        val translations = edits.map { storedAfter(it) }

        assertEquals(List<RecipeTranslation?>(edits.size) { null }, translations)
    }

    @Test
    fun stored_textEditedBetweenOtherEdits_isOutOfDate() {
        val translation = storedAfter(doubled, { it.copy(title = "Stewed beans") }, { it.copy(servings = 2) })

        assertNull(translation)
    }

    @Test
    fun stored_textEditedAndChangedBack_fitsAgain() {
        val translation = storedAfter({ it.copy(title = "Stewed beans") }, { it.copy(title = "Beans") })

        assertEquals(5, translation?.recipeVersion)
    }

    @Test
    fun translate_onlyAmountsEditedSince_returnsTheStoredOneWithoutAsking() {
        runBlocking {
            recipes.saveTranslation("beans", "es", reviewed)
            recipes.save(doubled(recipe))
        }
        val translator = FakeRecipeTranslator()

        val result = translate(translator)

        assertEquals(TranslateResult.Done(reviewed.copy(recipeVersion = 4)), result)
        assertEquals(emptyList(), translator.requests)
        assertEquals(mapOf("es" to reviewed), stored())
    }

    @Test
    fun translate_textEditedSince_translatesAgain() {
        runBlocking {
            recipes.saveTranslation("beans", "es", reviewed)
            recipes.save(recipe.copy(title = "Stewed beans"))
        }

        translate(FakeRecipeTranslator(TranslatorAnswer.Translated(spanish.copy(title = "Habichuelas guisadas"))))

        assertEquals("Habichuelas guisadas" to 4, stored().getValue("es").let { it.text.title to it.recipeVersion })
    }

    @Test
    fun translate_ownOrUnknownLanguage_isRefusedWithoutAsking() {
        val translator = FakeRecipeTranslator()

        val results = listOf("en", "tlh", "").map { translate(translator, language = it) }

        assertEquals(List<TranslateResult>(3) { TranslateResult.WrongLanguage }, results)
    }

    @Test
    fun translate_noSuchRecipe_isMissing() {
        val result = translate(FakeRecipeTranslator(), id = "nope")

        assertEquals(TranslateResult.MissingRecipe, result)
    }

    @Test
    fun translate_textOverTheLimit_isTooLongWithoutAsking() {
        val long = recipe.copy(id = "long", steps = List(3) { "x".repeat(MAX_TRANSLATED_CHARACTERS / 3) })
        runBlocking { recipes.save(long, ownerId = null) }

        val result = translate(FakeRecipeTranslator(), id = "long")

        assertEquals(TranslateResult.TooLong, result)
    }

    @Test
    fun translate_twoPeopleAskAtOnce_asksOnceAndAnswersBoth() = runBlocking {
        val mayAnswer = CompletableDeferred<Unit>()
        var requests = 0
        val slow = RecipeTranslator { _, _, _ ->
            requests++
            mayAnswer.await()
            TranslatorAnswer.Translated(spanish)
        }
        val service = service(slow, this)

        val results = List(2) { async(start = CoroutineStart.UNDISPATCHED) { service.translate("beans", "es", "ada") } }
        yield()
        mayAnswer.complete(Unit)

        assertEquals(List(2) { "Habichuelas" }, results.awaitAll().map { assertIs<TranslateResult.Done>(it).translation.text.title })
        assertEquals(1, requests)
    }

    @Test
    fun translate_readerGivesUpWaiting_stillSavesTheTranslation() = runBlocking {
        val mayAnswer = CompletableDeferred<Unit>()
        val slow = RecipeTranslator { _, _, _ ->
            mayAnswer.await()
            TranslatorAnswer.Translated(spanish)
        }
        val work = Job()
        val service = service(slow, CoroutineScope(coroutineContext + work))
        val reader = launch(start = CoroutineStart.UNDISPATCHED) { service.translate("beans", "es", "ada") }
        yield()

        reader.cancelAndJoin()
        mayAnswer.complete(Unit)
        work.children.toList().joinAll()

        assertEquals(setOf("es"), recipes.translations("beans").keys)
        work.cancel()
    }

    @Test
    fun translate_failedBefore_asksAgain() = runBlocking {
        val translator = FakeRecipeTranslator(TranslatorAnswer.Unavailable(), TranslatorAnswer.Translated(spanish))
        val service = service(translator, this)
        service.translate("beans", "es", "ada")

        val result = service.translate("beans", "es", "ada")

        assertIs<TranslateResult.Done>(result)
        assertEquals(2, translator.requests.size)
    }

    @Test
    fun translate_noTranslator_failsUnlessItsStored() {
        val none = translate(translator = null)
        val saved = RecipeTranslation(spanish, machineTranslated = true, reviewed = false, recipeVersion = 3)
        runBlocking { recipes.saveTranslation("beans", "es", saved) }

        val stored = translate(translator = null)

        assertEquals(TranslateResult.Failed, none)
        assertEquals(TranslateResult.Done(saved), stored)
    }

    @Test
    fun canTranslate_noTranslatorOrLongRecipe_isFalse() = runBlocking {
        val long = recipe.copy(steps = listOf("x".repeat(MAX_TRANSLATED_CHARACTERS)))
        val with = service(FakeRecipeTranslator(), this)
        val without = service(null, this)

        val answers = listOf(with.canTranslate(recipe), with.canTranslate(long), without.canTranslate(recipe))

        assertEquals(listOf(true, false, false), answers)
    }

    // What it costs, and the limits (RC-81).

    @Test
    fun translate_severalAnswers_recordsWhatAllOfThemCost() {
        translate(FakeRecipeTranslator(TranslatorAnswer.Unusable(300), TranslatorAnswer.Translated(spanish, 400)))

        assertEquals(listOf(FakeAiUsageRepository.Use("ada", 700, credits = 1)), usage.uses.values.toList())
    }

    @Test
    fun translate_failedAfterCostingSomething_stillRecordsIt() {
        val result = translate(FakeRecipeTranslator(TranslatorAnswer.Unavailable(500)))

        assertEquals(TranslateResult.Failed, result)
        assertEquals(listOf(FakeAiUsageRepository.Use("ada", 500, credits = 0)), usage.uses.values.toList())
    }

    @Test
    fun translate_failedForFree_doesNotCount() {
        translate(FakeRecipeTranslator(TranslatorAnswer.Unavailable()))

        assertEquals(emptyMap(), usage.uses)
    }

    @Test
    fun translate_limitReached_saysWhichWithoutAsking() {
        val results = listOf(UsageDecision.DailyLimitReached, UsageDecision.MonthlyLimitReached).map {
            usage.refusal = { _ -> it }
            translate(FakeRecipeTranslator())
        }

        assertEquals(listOf(TranslateResult.DailyLimitReached, TranslateResult.Paused), results)
    }

    @Test
    fun translate_limitReachedButStored_returnsIt() {
        val saved = RecipeTranslation(spanish, machineTranslated = true, reviewed = false, recipeVersion = 3)
        runBlocking { recipes.saveTranslation("beans", "es", saved) }
        usage.refusal = { UsageDecision.MonthlyLimitReached }

        val result = translate(FakeRecipeTranslator())

        assertEquals(TranslateResult.Done(saved), result)
    }

    @Test
    fun translate_joinsSomeoneOverTheirLimit_startsItsOwn() = runBlocking {
        usage.refusal = { user -> if (user == "ada") UsageDecision.DailyLimitReached else null }
        val service = service(FakeRecipeTranslator(TranslatorAnswer.Translated(spanish, 400)), this)

        val results = listOf("ada", "grace").map { async(start = CoroutineStart.UNDISPATCHED) { service.translate("beans", "es", it) } }.awaitAll()

        assertEquals(TranslateResult.DailyLimitReached, results.first())
        assertIs<TranslateResult.Done>(results.last())
        assertEquals(listOf(FakeAiUsageRepository.Use("grace", 400, credits = 1)), usage.uses.values.toList())
    }

    // Credits (RC-95).

    private fun credits() = usage.uses.values.map { it.userId to it.credits }

    @Test
    fun translate_askedAgainOnceStored_costsOneCredit() {
        translate(FakeRecipeTranslator(TranslatorAnswer.Translated(spanish, 400)))

        val again = runBlocking { service(FakeRecipeTranslator(), this).translate("beans", "es", userId = "grace") }

        assertIs<TranslateResult.Done>(again)
        assertEquals(listOf<Pair<String?, Int>>("ada" to 1), credits())
    }

    /**
     * Asks twice for the same translation so that both are being made at the
     * same moment, with [between] in between, and gives the credits they cost.
     */
    private fun creditsForARetryBesideTheFirst(oneServer: Boolean, between: suspend () -> Unit = {}) = runBlocking {
        val mayAnswer = CompletableDeferred<Unit>()
        var requests = 0
        val slow = RecipeTranslator { _, _, _ ->
            requests++
            mayAnswer.await()
            TranslatorAnswer.Translated(spanish, 400)
        }
        val first = service(slow, this)
        val second = if (oneServer) first else service(slow, this)
        val asked = async { first.translate("beans", "es", "ada") }
        while (requests < 1) yield()
        between()
        val askedAgain = async { second.translate("beans", "es", "ada") }
        // Until both are being made: a retry that only joined the first would hang here.
        withTimeout(10.seconds) { while (requests < 2) yield() }
        mayAnswer.complete(Unit)
        listOf(asked, askedAgain).awaitAll().forEach { assertIs<TranslateResult.Done>(it) }
        credits().sumOf { it.second }
    }

    @Test
    fun translate_retriedOnAnotherInstance_costsOneCredit() {
        val credits = creditsForARetryBesideTheFirst(oneServer = false)

        assertEquals(1, credits)
    }

    @Test
    fun translate_retriedAfterOnlyAmountsChanged_costsOneCredit() {
        val credits = creditsForARetryBesideTheFirst(oneServer = true) { recipes.save(doubled(recipe)) }

        assertEquals(1, credits)
    }

    @Test
    fun translate_noUsableAnswer_costsNoCredit() {
        translate(FakeRecipeTranslator(TranslatorAnswer.Unusable(300), TranslatorAnswer.Unusable(300)))

        assertEquals(listOf<Pair<String?, Int>>("ada" to 0), credits())
    }

    @Test
    fun translate_developersCommand_costsNoCredit() = runBlocking {
        service(FakeRecipeTranslator(TranslatorAnswer.Translated(spanish, 400)), this).translate("beans", "es", userId = null)

        assertEquals(listOf<Pair<String?, Int>>(null to 0), credits())
    }

    @Test
    fun translate_creditNotRecorded_stillGivesTheTranslation() {
        usage.broken = true

        val result = translate(FakeRecipeTranslator(TranslatorAnswer.Translated(spanish, 400)))

        assertIs<TranslateResult.Done>(result)
        assertEquals(setOf("es"), stored().keys)
    }

    @Test
    fun init_translatorWithoutBudget_isRefused() {
        val failure = runCatching { runBlocking { RecipeTranslationService(recipes, FakeRecipeTranslator(), budget = null, scope = this) } }

        assertIs<IllegalArgumentException>(failure.exceptionOrNull())
    }
}
