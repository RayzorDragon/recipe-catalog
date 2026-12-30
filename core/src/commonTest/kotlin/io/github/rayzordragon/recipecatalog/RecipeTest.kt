package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class RecipeTest {

    private val recipe = Recipe(
        id = "pancakes",
        title = "Pancakes",
        ingredients = listOf(
            Ingredient("flour", quantity = 1.75, unit = "cup"),
            Ingredient("acorn squash", quantity = 2.0),
            Ingredient("salt", note = "to taste"),
        ),
        steps = listOf("Mix the batter.", "Cook on a hot pan."),
        notes = "Rest the batter for 10 minutes.",
        language = "en-GB",
        source = RecipeSource(name = "Family cookbook", author = "Ana", url = "https://example.com/pancakes"),
        servings = 4,
        yieldLabel = "12 pancakes",
    )

    @Test
    fun json_encodedThenDecoded_returnsTheSameRecipe() {
        val json = Json.encodeToString(recipe)

        val decoded = Json.decodeFromString<Recipe>(json)

        assertEquals(recipe, decoded)
    }

    @Test
    fun encodeToString_anyRecipe_usesTheApiFieldNames() {
        val json = Json.encodeToString(recipe)

        val fields = Json.parseToJsonElement(json).jsonObject

        assertEquals(
            setOf("id", "title", "ingredients", "steps", "notes", "language", "source", "servings", "yield"),
            fields.keys,
        )
        assertEquals("Pancakes", fields.getValue("title").jsonPrimitive.content)
    }

    @Test
    fun decodeFromString_jsonWithoutBody_hasAnEmptyBody() {
        val json = """{"id":"a","title":"A","steps":["Bake."]}"""

        val decoded = Json.decodeFromString<Recipe>(json)

        assertEquals("", decoded.body)
    }

    @Test
    fun encodeToString_recipeWithIngredients_keepsTheirOrderAndFields() {
        val json = Json.encodeToString(recipe)

        val ingredients = Json.parseToJsonElement(json).jsonObject.getValue("ingredients").jsonArray

        assertEquals(listOf("flour", "acorn squash", "salt"), ingredients.map { it.jsonObject.getValue("name").jsonPrimitive.content })
        val flour = ingredients[0].jsonObject
        assertEquals("1.75", flour.getValue("quantity").jsonPrimitive.content)
        assertEquals("cup", flour.getValue("unit").jsonPrimitive.content)
    }

    @Test
    fun encodeToString_recipeWithSteps_writesThemAsAnOrderedArrayOfStrings() {
        val json = Json.encodeToString(recipe)

        val steps = Json.parseToJsonElement(json).jsonObject.getValue("steps").jsonArray

        assertEquals(listOf("Mix the batter.", "Cook on a hot pan."), steps.map { it.jsonPrimitive.content })
    }

    @Test
    fun decodeFromString_jsonArrayOfRecipes_returnsThemInOrder() {
        val json = """[{"id":"a","title":"A","body":"one"},{"id":"b","title":"B","body":"two"}]"""

        val recipes = Json.decodeFromString<List<Recipe>>(json)

        assertEquals(listOf("a", "b"), recipes.map { it.id })
    }

    @Test
    fun decodeFromString_noStructuredFields_hasNoIngredientsOrSteps() {
        val json = """{"id":"a","title":"A","body":"one"}"""

        val decoded = Json.decodeFromString<Recipe>(json)

        assertEquals(emptyList(), decoded.ingredients)
        assertEquals(emptyList(), decoded.steps)
    }

    @Test
    fun encodeToString_recipeWithServingsAndYield_writesThemAsANumberAndYield() {
        val json = Json.encodeToString(recipe)

        val fields = Json.parseToJsonElement(json).jsonObject

        assertEquals(4, fields.getValue("servings").jsonPrimitive.int)
        assertEquals("12 pancakes", fields.getValue("yield").jsonPrimitive.content)
    }

    @Test
    fun decodeFromString_noLanguageField_isEnglish() {
        val json = """{"id":"a","title":"A","body":"one"}"""

        val decoded = Json.decodeFromString<Recipe>(json)

        assertEquals("en", decoded.language)
    }

    @Test
    fun json_recipeWithNotesAndSource_keepsThemUnchanged() {
        val original = Recipe(
            "a", "A", "",
            notes = "Rest the batter for 10 minutes.",
            language = "pt-BR",
            source = RecipeSource(name = "Family cookbook", author = "Ana", url = "https://example.com/r/1"),
        )

        val decoded = Json.decodeFromString<Recipe>(Json.encodeToString(original))

        assertEquals(original, decoded)
    }

    @Test
    fun fromCode_everyUnit_findsItByItsCode() {
        val codes = listOf("g", "kg", "ml", "l", "tsp", "tbsp", "cup", "oz", "lb", "pinch")

        val units = codes.map { IngredientUnit.fromCode(it) }

        assertEquals(IngredientUnit.entries.toList(), units)
    }

    @Test
    fun fromCode_unknownCode_returnsNull() {
        val unit = IngredientUnit.fromCode("cups")

        assertEquals(null, unit)
    }

    @Test
    fun encodeToString_recipeWithEquipment_writesItAsAnArrayOfStrings() {
        val withEquipment = recipe.copy(equipment = listOf("stand mixer", "8-inch springform pan"))

        val json = Json.parseToJsonElement(Json.encodeToString(withEquipment)).jsonObject

        assertEquals(listOf("stand mixer", "8-inch springform pan"), json.getValue("equipment").jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun decodeFromString_noEquipmentField_hasNoEquipment() {
        val json = """{"id":"a","title":"A","body":"one"}"""

        val decoded = Json.decodeFromString<Recipe>(json)

        assertEquals(emptyList(), decoded.equipment)
    }

    @Test
    fun withDistinctEquipment_sameItemInOtherCaseOrSpacing_keepsTheFirstSpellingOnce() {
        val withDuplicates = recipe.copy(equipment = listOf(" Stand mixer", "whisk", "stand MIXER ", "Whisk", "piping bag"))

        val distinct = withDuplicates.withDistinctEquipment()

        assertEquals(listOf("Stand mixer", "whisk", "piping bag"), distinct.equipment)
    }

    @Test
    fun totalTimeMinutes_prepAndCookWithoutTotal_returnsTheirSum() {
        val timed = recipe.copy(prepMinutes = 15, cookMinutes = 45)

        val total = timed.totalTimeMinutes()

        assertEquals(60, total)
    }

    @Test
    fun totalTimeMinutes_explicitTotal_overridesTheSum() {
        val chilled = recipe.copy(prepMinutes = 20, cookMinutes = 10, totalMinutes = 750)

        val total = chilled.totalTimeMinutes()

        assertEquals(750, total)
    }

    @Test
    fun totalTimeMinutes_onlyCookTime_returnsTheCookTime() {
        val timed = recipe.copy(cookMinutes = 30)

        val total = timed.totalTimeMinutes()

        assertEquals(30, total)
    }

    @Test
    fun totalTimeMinutes_noTimes_returnsNull() {
        val total = recipe.totalTimeMinutes()

        assertEquals(null, total)
    }

    @Test
    fun encodeToString_recipeWithTimes_writesThemInMinutes() {
        val timed = recipe.copy(prepMinutes = 15, cookMinutes = 45, totalMinutes = 90)

        val json = Json.parseToJsonElement(Json.encodeToString(timed)).jsonObject

        assertEquals(listOf(15, 45, 90), listOf("prepMinutes", "cookMinutes", "totalMinutes").map { json.getValue(it).jsonPrimitive.int })
    }

    @Test
    fun withNormalizedTags_sameTagInOtherCaseOrSpacing_keepsItOnceLowerCaseAndTrimmed() {
        val tagged = recipe.copy(tags = listOf("Dessert", "dessert ", " Quick"))

        val normalized = tagged.withNormalizedTags()

        assertEquals(listOf("dessert", "quick"), normalized.tags)
    }

    @Test
    fun normalized_duplicateEquipmentAndTags_listsEachOnce() {
        val messy = recipe.copy(equipment = listOf("Whisk", "whisk"), tags = listOf("Soup", "soup"))

        val normalized = messy.normalized()

        assertEquals(listOf("Whisk") to listOf("soup"), normalized.equipment to normalized.tags)
    }

    @Test
    fun decodeFromString_noTagsField_hasNoTags() {
        val json = """{"id":"a","title":"A","body":""}"""

        val decoded = Json.decodeFromString<Recipe>(json)

        assertEquals(emptyList(), decoded.tags)
    }

    @Test
    fun decodeFromString_ingredientLinkedToARecipe_keepsTheLink() {
        val json = """{"id":"apple-pie","title":"Apple Pie","body":"","ingredients":[{"name":"pie crust","quantity":1.0,"recipeId":"pie-crust"}]}"""

        val decoded = Json.decodeFromString<Recipe>(json)

        assertEquals(Ingredient("pie crust", quantity = 1.0, recipeId = "pie-crust"), decoded.ingredients.single())
    }

    @Test
    fun json_recipeUsedByOthers_keepsTheUsedInReferences() {
        val crust = recipe.copy(usedIn = listOf(RecipeReference("apple-pie", "Apple Pie"), RecipeReference("pecan-pie", "Pecan Pie")))

        val decoded = Json.decodeFromString<Recipe>(Json.encodeToString(crust))

        assertEquals(crust.usedIn, decoded.usedIn)
    }

    @Test
    fun decodeFromString_noUsedInField_isUsedNowhere() {
        val json = """{"id":"a","title":"A","body":""}"""

        val decoded = Json.decodeFromString<Recipe>(json)

        assertEquals(emptyList(), decoded.usedIn)
    }

    @Test
    fun json_relatedRecipes_keepsThemInOrder() {
        val roast = recipe.copy(relatedRecipes = listOf(RecipeReference("gravy", "Gravy"), RecipeReference("apple-pie", "Apple Pie")))

        val decoded = Json.decodeFromString<Recipe>(Json.encodeToString(roast))

        assertEquals(roast.relatedRecipes, decoded.relatedRecipes)
    }

    @Test
    fun decodeFromString_noRelatedRecipesField_hasNone() {
        val json = """{"id":"a","title":"A","body":""}"""

        val decoded = Json.decodeFromString<Recipe>(json)

        assertEquals(emptyList(), decoded.relatedRecipes)
    }

    @Test
    fun json_translatedRecipe_keepsTheLanguages() {
        val translated = recipe.copy(translationLanguages = listOf("es", "fil"))

        val decoded = Json.decodeFromString<Recipe>(Json.encodeToString(translated))

        assertEquals(listOf("es", "fil"), decoded.translationLanguages)
    }

    @Test
    fun availableLanguages_translatedRecipe_startsWithItsOwnLanguage() {
        val translated = recipe.copy(language = "es", translationLanguages = listOf("en", "fil"))

        val languages = translated.availableLanguages()

        assertEquals(listOf("es", "en", "fil"), languages)
    }

    @Test
    fun availableLanguages_translationInItsOwnLanguage_listsItOnce() {
        // The cook changed the recipe's language to one it was translated to.
        val rewritten = recipe.copy(language = "es", translationLanguages = listOf("es"))

        val languages = rewritten.availableLanguages()

        assertEquals(listOf("es"), languages)
    }

    @Test
    fun encodeToString_yieldWithParts_stillWritesTheTextForOlderApps() {
        val pie = recipe.copy(yieldLabel = "1 pie", yieldParts = YieldParts(1.0, "pie", "pies"))

        val fields = Json.parseToJsonElement(Json.encodeToString(pie)).jsonObject

        assertEquals("1 pie", fields.getValue("yield").jsonPrimitive.content)
        assertEquals(pie, Json.decodeFromString<Recipe>(fields.toString()))
    }
}
