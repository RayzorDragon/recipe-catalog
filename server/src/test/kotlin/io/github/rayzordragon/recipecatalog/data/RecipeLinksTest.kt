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

    /** Answers for the latest version of [recipes], and for the older ones in [versions]. */
    private fun stored(vararg recipes: Recipe, versions: Map<RecipeLink, Recipe> = emptyMap()): suspend (RecipeLink) -> List<RecipeLink>? {
        val all = recipes.associateBy { RecipeLink(it.id) } + versions
        return { link -> all[link]?.ingredients?.mapNotNull { it.link } }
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
    fun findLinkLoop_versionTheIngredientStaysOnLeadsBack_namesTheIngredient() = runBlocking {
        val pie = recipe("pie").copy(ingredients = listOf(Ingredient("crust", recipeId = "crust", recipeVersion = 1)))
        val versions = mapOf(RecipeLink("crust", 1) to recipe("crust", "butter"))

        val loop = findLinkLoop(pie, stored(recipe("crust"), recipe("butter", "pie"), versions = versions))

        assertEquals("ingredients[0].recipeId", loop?.field)
    }

    @Test
    fun findMissingLinks_someExist_namesTheOthersIngredients() = runBlocking {
        val ingredients = listOf(
            Ingredient("salt"),
            Ingredient("crust", recipeId = "crust"),
            Ingredient("filling", recipeId = "filling", recipeVersion = 2),
            Ingredient("glaze", recipeId = "glaze", recipeVersion = 9),
            Ingredient("cream", recipeId = "gone"),
            Ingredient("more cream", recipeId = "gone", recipeVersion = 1),
        )
        val existing = setOf(RecipeLink("crust"), RecipeLink("filling"), RecipeLink("filling", 2), RecipeLink("glaze"))

        val errors = findMissingLinks(recipe("pie").copy(ingredients = ingredients)) { it in existing }

        val expected = listOf(
            "ingredients[3].recipeVersion" to "INVALID_LINKED_VERSION",
            "ingredients[4].recipeId" to "LINKED_RECIPE_MISSING",
            "ingredients[5].recipeId" to "LINKED_RECIPE_MISSING",
        )
        assertEquals(expected, errors.map { it.field to it.code })
    }

    @Test
    fun findLinksGoingAway_oneIsNew_namesOnlyThatIngredient() = runBlocking {
        val pie = recipe("pie", "crust", "cream", "glaze")

        val errors = findLinksGoingAway(pie, alreadyLinked = setOf("crust")) { it in setOf("crust", "glaze") }

        assertEquals(listOf("ingredients[2].recipeId" to "LINKED_RECIPE_GOING_AWAY"), errors.map { it.field to it.code })
    }

    @Test
    fun findLinkLoop_linkedRecipeMissing_findsNoLoop() = runBlocking {
        val pie = recipe("pie", "gone")

        val loop = findLinkLoop(pie, stored())

        assertNull(loop)
    }
}
