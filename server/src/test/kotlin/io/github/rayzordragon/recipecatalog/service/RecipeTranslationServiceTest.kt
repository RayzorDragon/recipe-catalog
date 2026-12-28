package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.IngredientText
import io.github.rayzordragon.recipecatalog.data.RecipeText
import io.github.rayzordragon.recipecatalog.data.RecipeTranslation
import kotlinx.coroutines.runBlocking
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

    private fun translate(translator: RecipeTranslator, language: String = "es", id: String = "beans") =
        runBlocking { RecipeTranslationService(recipes, translator).translate(id, language) }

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
}
