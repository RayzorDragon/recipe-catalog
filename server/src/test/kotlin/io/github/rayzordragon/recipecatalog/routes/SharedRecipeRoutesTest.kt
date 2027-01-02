package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.AdaptedFrom
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlin.test.*

class SharedRecipeRoutesTest {

    private fun testApp(vararg recipes: Recipe, block: suspend (HttpClient) -> Unit) = testApplication {
        application { module(FakeRecipeRepository(recipes.toList()), FakeUserRepository(), FakeDeviceRepository()) }
        block(createClient { followRedirects = false })
    }

    private val pie = Recipe(
        id = "pie",
        title = "Apple Pie",
        ingredients = listOf(
            Ingredient("flour", quantity = 1.75, unit = "cup", note = "sifted"),
            Ingredient("butter", quantity = 1.5, unit = "kg"),
            Ingredient("apples", quantity = 6.0),
            Ingredient("salt", note = "to taste"),
        ),
        steps = listOf("Make the dough.", "Bake it."),
        notes = "Best warm.",
        servings = 8,
        yieldLabel = "1 pie",
        prepMinutes = 30,
        cookMinutes = 45,
        equipment = listOf("pie dish"),
        ownerName = "Ana",
    )

    @Test
    fun getSharedRecipe_existingRecipe_showsAllOfIt() = testApp(pie) { client ->
        val response = client.get("/r/pie")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Text.Html, response.contentType()?.withoutParameters())
        val page = response.bodyAsText()
        val expected = listOf(
            "Apple Pie</h1>", "By Ana", "Serves 8 · 1 pie", "Prep 30 min · Cook 45 min · Total 1 hr 15 min", "<li>pie dish</li>",
            "<li>1 ¾ cups flour, sifted</li>", "<li>1.5 kg butter</li>", "<li>6 × apples</li>", "<li>salt, to taste</li>",
            "<li>Make the dough.</li>", "<li>Bake it.</li>", "Best warm.",
        )
        assertEquals(emptyList(), expected.filterNot { it in page })
    }

    @Test
    fun getSharedRecipe_ingredientsRecipeIsGoingAway_saysUntilWhen() {
        val crust = Ingredient("pie crust", recipeId = "crust")
        val recipes = FakeRecipeRepository(listOf(pie.copy(ingredients = listOf(crust)))).apply { removalDates["crust"] = "2027-01-31" }

        testApplication {
            application { module(recipes, FakeUserRepository(), FakeDeviceRepository()) }
            val page = client.get("/r/pie").bodyAsText()

            assertContains(page, "pie crust</a> <span class=\"small\">Unavailable after January 31, 2027</span>")
        }
    }

    @Test
    fun getSharedRecipe_unknownId_saysItIsNoLongerAvailable() = testApp(pie) { client ->
        val response = client.get("/r/deleted")

        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals(ContentType.Text.Html, response.contentType()?.withoutParameters())
        assertContains(response.bodyAsText(), "This recipe is no longer available")
    }

    @Test
    fun getSharedRecipe_anyRecipe_asksSearchEnginesToStayAway() = testApp(pie) { client ->
        val responses = listOf(client.get("/r/pie"), client.get("/r/deleted"))

        assertEquals(listOf("noindex", "noindex"), responses.map { it.headers["X-Robots-Tag"] })
    }

    @Test
    fun getSharedRecipe_htmlInEveryText_isShownAsText() {
        val bad = "<script>alert(1)</script>\"'"
        val recipe = Recipe(
            id = "bad",
            title = bad,
            ingredients = listOf(Ingredient(bad, quantity = 1.0, unit = bad, note = bad, recipeId = "\"><script>")),
            steps = listOf(bad),
            notes = bad,
            language = bad,
            source = RecipeSource(name = bad, author = bad, url = "https://example.com/$bad"),
            yieldLabel = bad,
            equipment = listOf(bad),
            dietaryLabels = listOf(bad),
            images = listOf(RecipeImage("1", bad), RecipeImage(bad, bad)),
            relatedRecipes = listOf(RecipeReference(bad, bad)),
            usedIn = listOf(RecipeReference(bad, bad)),
            ownerName = bad,
            adaptedFrom = AdaptedFrom(bad, recipeId = bad, author = bad),
        )

        testApp(recipe) { client ->
            val page = client.get("/r/bad").bodyAsText()

            assertFalse("<script" in page, page)
            assertFalse("\"'" in page, page)
            assertContains(page, "&lt;script&gt;")
        }
    }

    @Test
    fun getSharedRecipe_sourceThatIsNoWebAddress_isNotLinked() = testApp(
        pie.copy(source = RecipeSource(name = "Grandma", url = "javascript:alert(1)")),
    ) { client ->
        val page = client.get("/r/pie").bodyAsText()

        assertContains(page, "<p>Grandma</p>")
        assertFalse("javascript:" in page)
    }

    @Test
    fun getSharedRecipe_allergensAndLabels_showsThemWithTheNote() = testApp(
        pie.copy(ingredients = listOf(Ingredient("walnuts", allergens = listOf("tree-nuts"))), dietaryLabels = listOf("vegan")),
    ) { client ->
        val page = client.get("/r/pie").bodyAsText()

        assertContains(page, "Contains: tree nuts")
        assertContains(page, "<li>Vegan</li>")
        assertContains(page, "aren’t guaranteed")
    }

    @Test
    fun getSharedRecipe_otherRecipes_linksToTheirPages() = testApp(
        pie.copy(
            ingredients = listOf(Ingredient("pie crust", recipeId = "crust")),
            relatedRecipes = listOf(RecipeReference("tart", "Fruit Tart")),
            adaptedFrom = AdaptedFrom("Old Pie", recipeId = "old-pie", author = "Ben"),
        ),
    ) { client ->
        val page = client.get("/r/pie").bodyAsText()

        assertContains(page, "<a href=\"/r/crust\">pie crust</a>")
        assertContains(page, "<a href=\"/r/tart\">Fruit Tart</a>")
        assertContains(page, "Adapted from <a href=\"/r/old-pie\">Old Pie</a> by Ben")
    }

    @Test
    fun getSharedRecipe_ingredientKeptOnAnOldVersion_isNotLinked() = testApp(
        pie.copy(ingredients = listOf(Ingredient("pie crust", recipeId = "crust", recipeVersion = 1, newerRecipeVersion = 2))),
    ) { client ->
        val page = client.get("/r/pie").bodyAsText()

        assertContains(page, "<li>pie crust</li>")
    }

    @Test
    fun getSharedRecipe_reachedThroughTheProxy_previewHasWholeHttpsAddresses() = testApp(
        pie.copy(images = listOf(RecipeImage("photo-1", "A pie"))),
    ) { client ->
        val page = client.get("/r/pie") {
            header(HttpHeaders.Host, "recipes.example.com")
            header(HttpHeaders.XForwardedProto, "https")
        }.bodyAsText()

        assertContains(page, "<meta property=\"og:title\" content=\"Apple Pie\">")
        assertContains(page, "<meta property=\"og:url\" content=\"https://recipes.example.com/r/pie\">")
        assertContains(page, "<meta property=\"og:image\" content=\"https://recipes.example.com/api/v1/images/photo-1\">")
        assertContains(page, "<img class=\"cover\" src=\"/api/v1/images/photo-1\" alt=\"A pie\">")
    }
}
