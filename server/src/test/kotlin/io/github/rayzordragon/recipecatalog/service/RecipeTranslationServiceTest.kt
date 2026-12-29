package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.IngredientText
import io.github.rayzordragon.recipecatalog.data.RecipeText
import io.github.rayzordragon.recipecatalog.data.RecipeTranslation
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
import kotlinx.coroutines.yield
import kotlin.test.*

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
        runBlocking { RecipeTranslationService(recipes, translator, scope = this).translate(id, language) }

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
        val translator = FakeRecipeTranslator(TranslatorAnswer.Unusable, TranslatorAnswer.Translated(spanish))

        val result = translate(translator)

        assertIs<TranslateResult.Done>(result)
        assertEquals(2, translator.requests.size)
    }

    @Test
    fun translate_translatorUnavailable_failsWithoutAskingAgain() {
        val translator = FakeRecipeTranslator(TranslatorAnswer.Unavailable)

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
        val service = RecipeTranslationService(recipes, slow, scope = this)

        val results = List(2) { async(start = CoroutineStart.UNDISPATCHED) { service.translate("beans", "es") } }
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
        val service = RecipeTranslationService(recipes, slow, CoroutineScope(coroutineContext + work))
        val reader = launch(start = CoroutineStart.UNDISPATCHED) { service.translate("beans", "es") }
        yield()

        reader.cancelAndJoin()
        mayAnswer.complete(Unit)
        work.children.toList().joinAll()

        assertEquals(setOf("es"), recipes.translations("beans").keys)
        work.cancel()
    }

    @Test
    fun translate_failedBefore_asksAgain() = runBlocking {
        val translator = FakeRecipeTranslator(TranslatorAnswer.Unavailable, TranslatorAnswer.Translated(spanish))
        val service = RecipeTranslationService(recipes, translator, scope = this)
        service.translate("beans", "es")

        val result = service.translate("beans", "es")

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
        val with = RecipeTranslationService(recipes, FakeRecipeTranslator(), scope = this)
        val without = RecipeTranslationService(recipes, translator = null, scope = this)

        val answers = listOf(with.canTranslate(recipe), with.canTranslate(long), without.canTranslate(recipe))

        assertEquals(listOf(true, false, false), answers)
    }
}
