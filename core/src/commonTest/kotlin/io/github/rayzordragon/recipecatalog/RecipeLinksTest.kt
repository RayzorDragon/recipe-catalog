package io.github.rayzordragon.recipecatalog

import kotlin.test.Test
import kotlin.test.assertEquals

class RecipeLinksTest {

    @Test
    fun recipeLink_baseUrlWithSlash_hasOneSlash() {
        val link = recipeLink("https://recipes.example.com/", "apple-pie")

        assertEquals("https://recipes.example.com/r/apple-pie", link)
    }
}
