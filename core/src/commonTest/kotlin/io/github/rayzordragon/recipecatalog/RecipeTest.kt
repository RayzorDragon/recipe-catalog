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
    fun roundTripsThroughJson() {
        val json = Json.encodeToString(recipe)
        assertEquals(recipe, Json.decodeFromString<Recipe>(json))
    }

    @Test
    fun usesTheFieldNamesTheApiExposes() {
        val fields = Json.parseToJsonElement(Json.encodeToString(recipe)).jsonObject

        assertEquals(setOf("id", "title", "body"), fields.keys)
        assertEquals("Pancakes", fields.getValue("title").jsonPrimitive.content)
    }

    @Test
    fun decodesAListOfRecipes() {
        val json = """[{"id":"a","title":"A","body":"one"},{"id":"b","title":"B","body":"two"}]"""

        val recipes = Json.decodeFromString<List<Recipe>>(json)

        assertEquals(listOf("a", "b"), recipes.map { it.id })
    }
}
