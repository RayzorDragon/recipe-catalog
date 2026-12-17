package io.github.rayzordragon.recipecatalog

import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.DriverManager
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.*

/**
 * Runs against a real Postgres in Docker (Testcontainers), using the same
 * major version as the NAS. Each test gets its own empty database.
 */
class PostgresRecipeRepositoryTest {

    companion object {
        private val postgres = PostgreSQLContainer("postgres:18").apply { start() }
        private val databaseCount = AtomicInteger()

        @JvmStatic
        @AfterClass
        fun stopPostgres() = postgres.stop()
    }

    /** Creates an empty database and returns how to reach it. */
    private fun emptyDatabase(): DatabaseConfig {
        val name = "test_${databaseCount.incrementAndGet()}"
        DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).use {
            it.createStatement().execute("CREATE DATABASE $name")
        }
        val url = postgres.jdbcUrl.replace(Regex("/${postgres.databaseName}(\\?|$)"), "/$name$1")
        return DatabaseConfig(url, postgres.username, postgres.password)
    }

    private fun withRepository(block: suspend (RecipeRepository) -> Unit) {
        openDatabase(emptyDatabase()).use { dataSource ->
            runBlocking { block(PostgresRecipeRepository(dataSource)) }
        }
    }

    @Test
    fun openDatabase_emptyDatabase_migratesAndSeedsTheMvpRecipes() = withRepository { recipes ->
        val all = recipes.all()

        assertEquals(sampleRecipes, all)
    }

    @Test
    fun openDatabase_alreadyMigrated_changesNothing() {
        val config = emptyDatabase()
        openDatabase(config).close()

        val all = openDatabase(config).use { dataSource ->
            runBlocking { PostgresRecipeRepository(dataSource).all() }
        }

        assertEquals(sampleRecipes, all)
    }

    @Test
    fun save_newRecipeWithTrickyText_readsBackUnchanged() = withRepository { recipes ->
        val recipe = Recipe(
            id = "tricky-text",
            title = "Crème brûlée – \"Grandma's\" 🍮",
            body = """
                Ingredients:
                - ½ cup sugar
                - 1/3 cup cream, plus 1 ¾ cups
                - 2.5 ml vanilla; a pinch of salt\n (literal backslash-n)

                Steps:
                3. Out-of-order numbers stay as written.
                1. Tabs	and  double  spaces stay too.
                2. 'Quotes', ${'$'}dollar${'$'} and 100% — kept.
            """.trimIndent() + "\n\n",
        )

        recipes.save(recipe)

        assertEquals(recipe, recipes.byId(recipe.id))
        assertEquals(sampleRecipes + recipe, recipes.all())
    }

    @Test
    fun ownership_seededRecipe_hasNoOwner() = withRepository { recipes ->
        val ownership = recipes.ownership(sampleRecipes.first().id)

        assertEquals(RecipeOwnership(ownerId = null), ownership)
    }

    @Test
    fun ownership_unknownId_returnsNull() = withRepository { recipes ->
        val ownership = recipes.ownership("no-such-recipe")

        assertNull(ownership)
    }

    @Test
    fun save_newRecipeWithOwner_storesTheOwner() = withRepository { recipes ->
        val recipe = sampleRecipes.first().copy(id = "ada-pancakes")

        recipes.save(recipe, ownerId = "ada")

        assertEquals(RecipeOwnership(ownerId = "ada"), recipes.ownership("ada-pancakes"))
    }

    @Test
    fun save_existingRecipeWithAnotherOwner_keepsTheFirstOwner() = withRepository { recipes ->
        val recipe = sampleRecipes.first().copy(id = "ada-pancakes")
        recipes.save(recipe, ownerId = "ada")

        recipes.save(recipe.copy(title = "Taken Pancakes"), ownerId = "grace")

        assertEquals(RecipeOwnership(ownerId = "ada"), recipes.ownership("ada-pancakes"))
        assertEquals("Taken Pancakes", recipes.byId("ada-pancakes")?.title)
    }

    @Test
    fun save_unownedSeededRecipeWithOwner_staysUnowned() = withRepository { recipes ->
        val seeded = sampleRecipes.first()

        recipes.save(seeded.copy(title = "Claimed?"), ownerId = "ada")

        assertEquals(RecipeOwnership(ownerId = null), recipes.ownership(seeded.id))
    }

    @Test
    fun save_existingId_replacesItInPlace() = withRepository { recipes ->
        val first = sampleRecipes.first()
        val edited = first.copy(title = "Fluffy Pancakes", body = "New body")

        recipes.save(edited)

        assertEquals(listOf(edited) + sampleRecipes.drop(1), recipes.all())
    }

    @Test
    fun save_recipeWithIngredients_readsThemBackInOrder() = withRepository { recipes ->
        val recipe = Recipe(
            id = "squash",
            title = "Roast Squash",
            body = "",
            ingredients = listOf(
                Ingredient("flour", quantity = 1.75, unit = "cup"),
                Ingredient("acorn squash", quantity = 2.0),
                Ingredient("salt", note = "to taste"),
                Ingredient("onion", quantity = 0.333, note = "diced"),
            ),
        )

        recipes.save(recipe)

        assertEquals(recipe, recipes.byId(recipe.id))
        assertEquals(sampleRecipes + recipe, recipes.all())
    }

    @Test
    fun save_existingRecipeWithFewerIngredients_replacesTheList() = withRepository { recipes ->
        val original = Recipe("a", "A", "", listOf(Ingredient("x", 1.0), Ingredient("y", 2.0), Ingredient("z", 3.0)))
        recipes.save(original)
        val edited = original.copy(ingredients = listOf(Ingredient("z", 3.0, "g")))

        recipes.save(edited)

        assertEquals(edited, recipes.byId("a"))
    }

    @Test
    fun save_unitNotOnTheList_throwsAndSavesNothing() = withRepository { recipes ->
        val recipe = Recipe("a", "A", "", listOf(Ingredient("milk", 2.0, "cups")))

        assertFails { recipes.save(recipe) }

        assertNull(recipes.byId("a"))
    }

    private val pieCrust = Recipe("pie-crust", "Pie Crust", "", listOf(Ingredient("flour", 2.5, "cup")))

    private fun pie(id: String, title: String) =
        Recipe(id, title, "", listOf(Ingredient("pie crust", quantity = 1.0, recipeId = "pie-crust"), Ingredient("apples", 6.0)))

    @Test
    fun save_ingredientLinkedToARecipe_readsBackTheLink() = withRepository { recipes ->
        recipes.save(pieCrust)
        val applePie = pie("apple-pie", "Apple Pie")

        recipes.save(applePie)

        assertEquals(applePie, recipes.byId("apple-pie"))
    }

    @Test
    fun save_linkToARecipeThatDoesNotExist_throwsAndSavesNothing() = withRepository { recipes ->
        val applePie = pie("apple-pie", "Apple Pie")

        assertFails { recipes.save(applePie) }

        assertNull(recipes.byId("apple-pie"))
    }

    @Test
    fun byId_recipeOthersLinkTo_listsThemOnceEachInAddedOrder() = withRepository { recipes ->
        recipes.save(pieCrust)
        recipes.save(pie("pecan-pie", "Pecan Pie"))
        val twice = pie("apple-pie", "Apple Pie")
        recipes.save(twice.copy(ingredients = twice.ingredients + Ingredient("lattice", quantity = 1.0, recipeId = "pie-crust")))

        val crust = recipes.byId("pie-crust")

        assertEquals(
            listOf(RecipeReference("pecan-pie", "Pecan Pie"), RecipeReference("apple-pie", "Apple Pie")),
            crust?.usedIn,
        )
    }

    @Test
    fun all_recipeOthersLinkTo_fillsInUsedInOnlyForIt() = withRepository { recipes ->
        recipes.save(pieCrust)
        recipes.save(pie("apple-pie", "Apple Pie"))

        val all = recipes.all().associate { it.id to it.usedIn }

        assertEquals(listOf(RecipeReference("apple-pie", "Apple Pie")), all["pie-crust"])
        assertEquals(emptyList(), all["apple-pie"])
    }

    @Test
    fun save_recipeWithUsedIn_ignoresItAndReadsTheLinks() = withRepository { recipes ->
        recipes.save(pieCrust.copy(usedIn = listOf(RecipeReference("made-up", "Made Up"))))

        val crust = recipes.byId("pie-crust")

        assertEquals(emptyList(), crust?.usedIn)
    }

    @Test
    fun save_recipeWithSteps_readsThemBackInOrder() = withRepository { recipes ->
        val steps = (1..12).map { "Step $it: ${"stir ".repeat(it)}".trim() }
        val recipe = Recipe("soup", "Soup", "", steps = steps)

        recipes.save(recipe)

        assertEquals(steps, recipes.byId("soup")?.steps)
        assertEquals(sampleRecipes + recipe, recipes.all())
    }

    @Test
    fun save_existingRecipeWithFewerSteps_replacesTheList() = withRepository { recipes ->
        recipes.save(Recipe("a", "A", "", steps = listOf("One.", "Two.", "Three.")))
        val edited = Recipe("a", "A", "", steps = listOf("Only."))

        recipes.save(edited)

        assertEquals(edited, recipes.byId("a"))
    }

    @Test
    fun save_whitespaceOnlyStep_throwsAndSavesNothing() = withRepository { recipes ->
        val recipe = Recipe("a", "A", "", steps = listOf("Mix.", "  "))

        assertFails { recipes.save(recipe) }

        assertNull(recipes.byId("a"))
    }

    @Test
    fun save_recipeWithEquipment_readsItBackInOrder() = withRepository { recipes ->
        val recipe = Recipe("cake", "Cake", "", equipment = listOf("stand mixer", "8-inch springform pan", "piping bag"))

        recipes.save(recipe)

        assertEquals(recipe, recipes.byId("cake"))
        assertEquals(sampleRecipes + recipe, recipes.all())
    }

    @Test
    fun save_duplicateEquipment_storesEachItemOnce() = withRepository { recipes ->
        val recipe = Recipe("cake", "Cake", "", equipment = listOf("Stand mixer", "whisk", " stand MIXER", "Whisk "))

        recipes.save(recipe)

        assertEquals(listOf("Stand mixer", "whisk"), recipes.byId("cake")?.equipment)
    }

    @Test
    fun save_sameTagInOtherCaseOrSpacing_storesItOnceLowerCaseAndTrimmed() = withRepository { recipes ->
        val recipe = Recipe("cake", "Cake", "", tags = listOf("Dessert", "dessert ", "Baking"))

        recipes.save(recipe)

        assertEquals(listOf("baking", "dessert"), recipes.byId("cake")?.tags)
    }

    @Test
    fun save_existingRecipeWithOtherTags_replacesThem() = withRepository { recipes ->
        recipes.save(Recipe("a", "A", "", tags = listOf("soup", "winter")))
        val edited = Recipe("a", "A", "", tags = listOf("summer"))

        recipes.save(edited)

        assertEquals(listOf("summer"), recipes.byId("a")?.tags)
    }

    @Test
    fun all_tag_returnsOnlyRecipesWithThatTagInAddedOrder() = withRepository { recipes ->
        recipes.save(Recipe("cake", "Cake", "", tags = listOf("dessert")))
        recipes.save(Recipe("soup", "Soup", "", tags = listOf("dinner")))
        recipes.save(Recipe("pie", "Pie", "", tags = listOf("dessert", "dinner")))

        val desserts = recipes.all("dessert")

        assertEquals(listOf("cake", "pie"), desserts.map { it.id })
    }

    @Test
    fun all_tagNoRecipeHas_returnsNothing() = withRepository { recipes ->
        recipes.save(Recipe("cake", "Cake", "", tags = listOf("dessert")))

        val found = recipes.all("breakfast")

        assertEquals(emptyList(), found)
    }

    @Test
    fun save_existingRecipeWithLessEquipment_replacesTheList() = withRepository { recipes ->
        recipes.save(Recipe("a", "A", "", equipment = listOf("wok", "bamboo steamer")))
        val edited = Recipe("a", "A", "", equipment = listOf("wok"))

        recipes.save(edited)

        assertEquals(edited, recipes.byId("a"))
    }

    @Test
    fun save_recipeWithTimes_readsThemBack() = withRepository { recipes ->
        val recipe = Recipe("tiramisu", "Tiramisu", "", prepMinutes = 30, cookMinutes = 0, totalMinutes = 390)

        recipes.save(recipe)

        assertEquals(recipe, recipes.byId("tiramisu"))
    }

    @Test
    fun save_negativeCookTime_throwsAndSavesNothing() = withRepository { recipes ->
        val recipe = Recipe("a", "A", "", cookMinutes = -1)

        assertFails { recipes.save(recipe) }

        assertNull(recipes.byId("a"))
    }

    @Test
    fun save_recipeWithNotesLanguageAndSource_readsThemBack() = withRepository { recipes ->
        val recipe = Recipe(
            "feijoada", "Feijoada", "",
            steps = listOf("Soak the beans."),
            notes = "Better the next day.",
            language = "pt-BR",
            source = RecipeSource(name = "Family cookbook", author = "Ana", url = "https://example.com/feijoada"),
        )

        recipes.save(recipe)

        assertEquals(recipe, recipes.byId("feijoada"))
        assertEquals(sampleRecipes + recipe, recipes.all())
    }

    @Test
    fun save_sourceWithOnlyAnAuthor_readsBackWithoutNameOrUrl() = withRepository { recipes ->
        val recipe = Recipe("a", "A", "", source = RecipeSource(author = "Ana"))

        recipes.save(recipe)

        assertEquals(RecipeSource(author = "Ana"), recipes.byId("a")?.source)
    }

    @Test
    fun save_malformedLanguage_throwsAndSavesNothing() = withRepository { recipes ->
        val recipe = Recipe("a", "A", "", language = "english")

        assertFails { recipes.save(recipe) }

        assertNull(recipes.byId("a"))
    }

    @Test
    fun save_recipeWithServingsAndYield_readsThemBack() = withRepository { recipes ->
        val recipe = Recipe("pie", "Apple Pie", "", steps = listOf("Bake."), servings = 8, yieldLabel = "1 pie")

        recipes.save(recipe)

        assertEquals(recipe, recipes.byId("pie"))
    }

    @Test
    fun save_zeroServings_throwsAndSavesNothing() = withRepository { recipes ->
        val recipe = Recipe("a", "A", "", servings = 0)

        assertFails { recipes.save(recipe) }

        assertNull(recipes.byId("a"))
    }

    @Test
    fun byId_unknownId_returnsNull() = withRepository { recipes ->
        val recipe = recipes.byId("no-such-recipe")

        assertNull(recipe)
    }

    @Test
    fun getRecipes_postgresRepository_servesTheDatabaseRecipes() {
        openDatabase(emptyDatabase()).use { dataSource ->
            testApplication {
                application { module(PostgresRecipeRepository(dataSource)) }
                val client = createClient { install(ContentNegotiation) { json() } }

                val recipes = client.get("/recipes").body<List<Recipe>>()

                assertEquals(sampleRecipes, recipes)
            }
        }
    }
}
