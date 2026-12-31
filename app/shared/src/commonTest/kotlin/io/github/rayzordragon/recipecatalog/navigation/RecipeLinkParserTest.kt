package io.github.rayzordragon.recipecatalog.navigation

import io.github.rayzordragon.recipecatalog.platform.RecipeToOpen
import io.github.rayzordragon.recipecatalog.recipeLink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecipeLinkParserTest {

    @Test
    fun recipeIdInLink_sharedLink_isTheSharedRecipe() {
        val id = "0d9e4a43-1f0c-4c0e-9f43-2b7f0c1f5a11"

        val found = recipeIdInLink(recipeLink("https://recipes.example.com", id))

        assertEquals(id, found)
    }

    @Test
    fun recipeIdInLink_extrasAddedByOtherApps_areIgnored() {
        val links = listOf(
            "https://recipes.example.com/r/apple-pie/",
            "https://recipes.example.com/r/apple-pie?utm_source=chat",
            "https://recipes.example.com/r/apple-pie#steps",
        )

        val found = links.map(::recipeIdInLink)

        assertEquals(List(3) { "apple-pie" }, found)
    }

    @Test
    fun recipeIdInLink_anythingElse_isNull() {
        val links = listOf(
            "",
            "https://recipes.example.com/",
            "https://recipes.example.com/r/",
            "https://recipes.example.com/r/apple-pie/edit",
            "https://recipes.example.com/r/..%2Fme",
            "https://recipes.example.com/api/v1/recipes/apple-pie",
            "file:///r/apple-pie",
        )

        val found = links.mapNotNull(::recipeIdInLink)

        assertEquals(emptyList(), found)
        assertNull(recipeIdInLink("apple-pie"))
    }

    @Test
    fun openRecipeLink_sharedRecipe_asksForIt() {
        val recipeToOpen = RecipeToOpen()

        openRecipeLink("https://recipes.example.com/r/pie", recipeToOpen)

        assertEquals("pie", recipeToOpen.id.value)
    }

    @Test
    fun openRecipeLink_otherAddress_asksForNothing() {
        val recipeToOpen = RecipeToOpen()

        openRecipeLink("https://recipes.example.com/about", recipeToOpen)

        assertNull(recipeToOpen.id.value)
    }
}
