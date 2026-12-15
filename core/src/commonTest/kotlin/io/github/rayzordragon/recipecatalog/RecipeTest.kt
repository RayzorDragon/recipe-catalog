package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class RecipeTest {

    private val recipe = Recipe(
        id = "pancakes",
        title = "Pancakes",
        body = "Mix flour, milk and eggs.\nCook on a hot pan.",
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

        assertEquals(setOf("id", "title", "body"), fields.keys)
        assertEquals("Pancakes", fields.getValue("title").jsonPrimitive.content)
    }

    @Test
    fun decodeFromString_jsonArrayOfRecipes_returnsThemInOrder() {
        val json = """[{"id":"a","title":"A","body":"one"},{"id":"b","title":"B","body":"two"}]"""

        val recipes = Json.decodeFromString<List<Recipe>>(json)

        assertEquals(listOf("a", "b"), recipes.map { it.id })
    }
}
