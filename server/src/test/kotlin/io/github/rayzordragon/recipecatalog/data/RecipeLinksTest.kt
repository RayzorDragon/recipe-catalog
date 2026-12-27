package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecipeLinksTest {

    private fun recipe(id: String, vararg links: String) = Recipe(
        id = id,
        title = id,
        ingredients = links.map { Ingredient(name = "$it base", recipeId = it) },
        steps = listOf("Mix."),
        servings = 1,
    )

    private fun stored(vararg recipes: Recipe): suspend (String) -> List<String>? {
        val byId = recipes.associateBy { it.id }
        return { id -> byId[id]?.ingredients?.mapNotNull { it.recipeId } }
    }

    @Test
    fun findLinkLoop_ingredientLinksToItsOwnRecipe_namesThatIngredient() = runBlocking {
        val soup = recipe("soup", "stock", "soup")

        val loop = findLinkLoop(soup, stored())

        assertEquals("ingredients[1].recipeId", loop?.field)
        assertEquals("\"soup base\" links back to this recipe, which would make a loop.", loop?.message)
    }

    @Test
    fun findLinkLoop_linkLeadsBackThroughAnotherRecipe_namesTheIngredientThatClosesIt() = runBlocking {
        val a = recipe("a", "b")
        val b = recipe("b", "a")

        val loop = findLinkLoop(a, stored(b))

        assertEquals("ingredients[0].recipeId", loop?.field)
    }

    @Test
    fun findLinkLoop_linksFormAChainAndADiamond_findsNoLoop() = runBlocking {
        val cake = recipe("cake", "frosting", "sponge")
        val frosting = recipe("frosting", "syrup")
        val sponge = recipe("sponge", "syrup")
        val syrup = recipe("syrup")

        val loop = findLinkLoop(cake, stored(frosting, sponge, syrup))

        assertNull(loop)
    }

    @Test
    fun findLinkLoop_otherRecipesLoopAmongThemselves_finishesWithoutALoopHere() = runBlocking {
        val bread = recipe("bread", "x")
        val x = recipe("x", "y")
        val y = recipe("y", "x")

        val loop = findLinkLoop(bread, stored(x, y))

        assertNull(loop)
    }

    @Test
    fun findLinkLoop_linkedRecipeMissing_findsNoLoop() = runBlocking {
        val pie = recipe("pie", "gone")

        val loop = findLinkLoop(pie, stored())

        assertNull(loop)
    }
}
