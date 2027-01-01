package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.AdaptedFrom
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.MAX_RECIPE_IMAGES
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeImageArrangement
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.SaveKey
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.YieldParts
import io.github.rayzordragon.recipecatalog.containedAllergens
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import io.github.rayzordragon.recipecatalog.data.migration.structureTextRecipes
import org.flywaydb.core.Flyway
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
    fun openDatabase_seededRecipes_keepsTheirTextAsLegacyBody() {
        val config = emptyDatabase()

        val texts = openDatabase(config).use { dataSource ->
            dataSource.connection.use { connection ->
                connection.createStatement().executeQuery("SELECT id, legacy_body FROM recipes").use { rows ->
                    buildMap { while (rows.next()) put(rows.getString(1), rows.getString(2)) }
                }
            }
        }

        assertEquals(sampleRecipeTexts, texts)
    }

    @Test
    fun structureTextRecipes_runTwice_changesNothing() {
        val config = emptyDatabase()
        migrateTo(config, "12")
        val afterFirstRun = snapshot(config)

        DriverManager.getConnection(config.url, config.user, config.password).use { structureTextRecipes(it) }

        assertEquals(afterFirstRun, snapshot(config))
        assertTrue(afterFirstRun.any { it.startsWith("step buttermilk-pancakes 0 ") })
    }

    @Test
    fun structureTextRecipes_recipeWithStepsAlready_isLeftAlone() {
        val config = emptyDatabase()
        migrateTo(config, "11")
        DriverManager.getConnection(config.url, config.user, config.password).use { connection ->
            connection.createStatement().execute(
                """
                INSERT INTO recipes (id, title, body, servings) VALUES ('toast', 'Toast', 'Ingredients:
                - 1 slice bread', 1);
                INSERT INTO recipe_steps (recipe_id, position, text) VALUES ('toast', 0, 'Toast the bread.');
                """.trimIndent(),
            )
        }

        migrateTo(config, "12")

        val toast = snapshot(config).filter { " toast " in it || it.startsWith("recipe toast ") }
        assertEquals(listOf("recipe toast servings=1 total=null notes=null", "step toast 0 Toast the bread."), toast)
    }

    /** Runs the migrations up to and including [version], as an older server would have. */
    private fun migrateTo(config: DatabaseConfig, version: String) {
        Flyway.configure()
            .dataSource(config.url, config.user, config.password)
            .locations(*MIGRATION_LOCATIONS)
            .target(version)
            .load()
            .migrate()
    }

    /** Every recipe's structured columns, ingredients and steps, one line each, in a fixed order. */
    private fun snapshot(config: DatabaseConfig): List<String> =
        DriverManager.getConnection(config.url, config.user, config.password).use { connection ->
            fun lines(sql: String, line: (java.sql.ResultSet) -> String) =
                connection.createStatement().executeQuery(sql).use { rows -> buildList { while (rows.next()) add(line(rows)) } }
            lines("SELECT id, servings, total_minutes, notes FROM recipes ORDER BY id") {
                "recipe ${it.getString(1)} servings=${it.getObject(2)} total=${it.getObject(3)} notes=${it.getString(4)}"
            } + lines("SELECT recipe_id, position, name, quantity, unit, note FROM recipe_ingredients ORDER BY recipe_id, position") {
                "ingredient ${it.getString(1)} ${it.getInt(2)} ${it.getString(3)} ${it.getObject(4)} ${it.getString(5)} ${it.getString(6)}"
            } + lines("SELECT recipe_id, position, text FROM recipe_steps ORDER BY recipe_id, position") {
                "step ${it.getString(1)} ${it.getInt(2)} ${it.getString(3)}"
            }
        }

    @Test
    fun save_newRecipeWithTrickyText_readsBackUnchanged() = withRepository { recipes ->
        val recipe = Recipe(
            id = "tricky-text",
            title = "Crème brûlée – \"Grandma's\" 🍮",
            ingredients = listOf(
                Ingredient("sugar; a pinch of salt\\n (literal backslash-n)", quantity = 0.5, unit = "cup"),
                Ingredient("cream", quantity = 0.333, unit = "cup", note = "plus 1 ¾ cups"),
            ),
            steps = listOf(
                "Tabs\tand  double  spaces stay.",
                "'Quotes', ${'$'}dollar${'$'} and 100% — kept.",
                "Line\nbreaks too.",
            ),
            notes = "  Leading and trailing spaces stay.\n\n",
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
        val edited = first.copy(title = "Fluffy Pancakes", notes = "New notes")

        recipes.save(edited)

        assertEquals(listOf(edited.copy(version = 2)) + sampleRecipes.drop(1), recipes.all())
    }

    @Test
    fun byId_ownerWithADisplayName_hasIt() = openDatabase(emptyDatabase()).use { dataSource ->
        runBlocking {
            val recipes = PostgresRecipeRepository(dataSource)
            PostgresUserRepository(dataSource).saveDisplayName("ada", "Chef Ada")
            recipes.save(Recipe("a", "A", ownerName = "Someone else"), ownerId = "ada")

            val recipe = recipes.byId("a")

            assertEquals("Chef Ada", recipe?.ownerName)
        }
    }

    @Test
    fun byId_ownerWithoutADisplayName_hasNone() = withRepository { recipes ->
        recipes.save(Recipe("a", "A", ownerName = "Someone else"), ownerId = "ada")

        val recipe = recipes.byId("a")

        assertNull(recipe?.ownerName)
    }

    @Test
    fun save_newRecipe_isVersionOne() = withRepository { recipes ->
        val recipe = Recipe("a", "A", "", version = 7, canEdit = true)

        recipes.save(recipe)

        assertEquals(recipe.copy(version = 1, canEdit = false), recipes.byId("a"))
    }

    @Test
    fun update_storedVersion_savesItAsTheNextVersion() = withRepository { recipes ->
        recipes.save(Recipe("a", "A", "", steps = listOf("Old.")))
        val edited = Recipe("a", "A, better", "", steps = listOf("New."), version = 1)

        val result = recipes.update(edited)

        assertEquals(UpdateResult.Saved, result)
        assertEquals(edited.copy(version = 2), recipes.byId("a"))
    }

    @Test
    fun update_olderVersion_returnsStaleAndSavesNothing() = withRepository { recipes ->
        recipes.save(Recipe("a", "A", "", steps = listOf("Old.")))
        recipes.update(Recipe("a", "Edited on a phone", "", version = 1))

        val result = recipes.update(Recipe("a", "Edited on a tablet", "", version = 1))

        assertEquals(UpdateResult.Stale, result)
        assertEquals("Edited on a phone", recipes.byId("a")?.title)
        assertEquals(2, recipes.byId("a")?.version)
    }

    @Test
    fun update_unknownId_returnsMissingAndAddsNothing() = withRepository { recipes ->
        val result = recipes.update(Recipe("no-such-recipe", "A", ""))

        assertEquals(UpdateResult.Missing, result)
        assertNull(recipes.byId("no-such-recipe"))
    }

    @Test
    fun update_ownedRecipe_keepsTheOwner() = withRepository { recipes ->
        recipes.save(Recipe("a", "A", ""), ownerId = "ada")

        recipes.update(Recipe("a", "A, edited", "", version = 1))

        assertEquals(RecipeOwnership(ownerId = "ada"), recipes.ownership("a"))
    }

    @Test
    fun save_recipeWithIngredients_readsThemBackInOrder() = withRepository { recipes ->
        val recipe = Recipe(
            id = "squash",
            title = "Roast Squash",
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

        assertEquals(edited.copy(version = 2), recipes.byId("a"))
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

    // Related recipes (RC-117).
    private val gravy = Recipe("gravy", "Pan Gravy")
    private val roast = Recipe(
        "roast",
        "Roast Chicken",
        relatedRecipes = listOf(RecipeReference("pie-crust", "Pie Crust"), RecipeReference("gravy", "Pan Gravy")),
    )

    @Test
    fun save_relatedRecipes_readsThemBackInTheAuthorsOrder() = withRepository { recipes ->
        recipes.save(gravy)
        recipes.save(pieCrust)

        recipes.save(roast)

        assertEquals(roast, recipes.byId("roast"))
        val all = recipes.all().associate { it.id to it.relatedRecipes }
        assertEquals(roast.relatedRecipes, all["roast"])
        assertEquals(emptyList(), all["gravy"])
    }

    @Test
    fun save_relatedRecipesReordered_replacesTheList() = withRepository { recipes ->
        recipes.save(gravy)
        recipes.save(pieCrust)
        recipes.save(roast)
        val reordered = roast.copy(relatedRecipes = roast.relatedRecipes.reversed())

        recipes.save(reordered)

        assertEquals(reordered.copy(version = 2), recipes.byId("roast"))
    }

    @Test
    fun save_relatedRecipeWithAnotherTitle_readsTheStoredTitle() = withRepository { recipes ->
        recipes.save(gravy)

        recipes.save(roast.copy(relatedRecipes = listOf(RecipeReference("gravy", "Made Up"))))

        assertEquals(listOf(RecipeReference("gravy", "Pan Gravy")), recipes.byId("roast")?.relatedRecipes)
    }

    @Test
    fun save_relatedToItself_throwsAndSavesNothing() = withRepository { recipes ->
        val itself = roast.copy(relatedRecipes = listOf(RecipeReference("roast", "Roast Chicken")))

        assertFails { recipes.save(itself) }

        assertNull(recipes.byId("roast"))
    }

    @Test
    fun save_relatedRecipeListedTwice_throwsAndSavesNothing() = withRepository { recipes ->
        recipes.save(gravy)
        val twice = roast.copy(relatedRecipes = List(2) { RecipeReference("gravy", "Pan Gravy") })

        assertFails { recipes.save(twice) }

        assertNull(recipes.byId("roast"))
    }

    @Test
    fun save_relatedRecipeThatDoesNotExist_throwsAndSavesNothing() = withRepository { recipes ->
        assertFails { recipes.save(roast) }

        assertNull(recipes.byId("roast"))
    }

    @Test
    fun byId_relatedRecipeAlsoLinkedAndUsedIn_keepsItInEachList() = withRepository { recipes ->
        recipes.save(pieCrust)
        val crust = RecipeReference("pie-crust", "Pie Crust")
        val applePie = RecipeReference("apple-pie", "Apple Pie")
        recipes.save(pie("apple-pie", "Apple Pie").copy(relatedRecipes = listOf(crust)))
        recipes.save(pieCrust.copy(relatedRecipes = listOf(applePie)))

        val stored = listOf("apple-pie", "pie-crust").map { recipes.byId(it) }

        assertEquals("pie-crust", stored[0]?.ingredients?.first()?.recipeId)
        assertEquals(listOf(crust), stored[0]?.relatedRecipes)
        assertEquals(listOf(applePie), stored[1]?.usedIn)
        assertEquals(listOf(applePie), stored[1]?.relatedRecipes)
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

        assertEquals(edited.copy(version = 2), recipes.byId("a"))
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

    // Allergens and dietary labels (RC-31).

    @Test
    fun save_allergensAndLabels_storesEachOnceInOrder() = withRepository { recipes ->
        val custard = Recipe(
            "custard",
            "Custard",
            ingredients = listOf(Ingredient("custard powder", allergens = listOf("eggs", "milk", "eggs")), Ingredient("sugar")),
            dietaryLabels = listOf("nut-free", "vegetarian"),
        )

        recipes.save(custard)

        val stored = recipes.byId("custard")
        assertEquals(listOf(listOf("milk", "eggs"), emptyList()), stored?.ingredients?.map { it.allergens })
        assertEquals(listOf("vegetarian", "nut-free"), stored?.dietaryLabels)
    }

    @Test
    fun save_existingRecipe_replacesItsAllergensAndLabels() = withRepository { recipes ->
        recipes.save(Recipe("a", "A", ingredients = listOf(Ingredient("milk", allergens = listOf("milk"))), dietaryLabels = listOf("vegetarian")))
        val edited = Recipe("a", "A", ingredients = listOf(Ingredient("soy milk", allergens = listOf("soy"))), dietaryLabels = listOf("vegan"))

        recipes.save(edited)

        val stored = recipes.byId("a")
        assertEquals(listOf("soy"), stored?.containedAllergens())
        assertEquals(listOf("vegan"), stored?.dietaryLabels)
    }

    /** A tart made from a crust, made from a butter mix: links two deep. */
    private suspend fun saveTart(recipes: RecipeRepository) {
        recipes.save(Recipe("mix", "Butter Mix", ingredients = listOf(Ingredient("butter", allergens = listOf("milk")))))
        recipes.save(
            Recipe("crust", "Crust", ingredients = listOf(Ingredient("butter mix", recipeId = "mix"), Ingredient("flour", allergens = listOf("wheat")))),
        )
        recipes.save(
            Recipe("tart", "Tart", ingredients = listOf(Ingredient("crust", recipeId = "crust"), Ingredient("eggs", allergens = listOf("eggs")))),
        )
    }

    @Test
    fun byId_linkedRecipesHaveAllergens_carriesThemUpFromEveryLevel() = withRepository { recipes ->
        saveTart(recipes)

        val tart = recipes.byId("tart")

        assertEquals(listOf(listOf("milk", "wheat"), emptyList()), tart?.ingredients?.map { it.linkedAllergens })
        assertEquals(listOf("milk", "eggs", "wheat"), tart?.containedAllergens())
    }

    @Test
    fun all_linkedRecipesHaveAllergens_carriesThemUpAsByIdDoes() = withRepository { recipes ->
        saveTart(recipes)

        val all = recipes.all().associateBy { it.id }

        assertEquals(
            mapOf("mix" to listOf("milk"), "crust" to listOf("milk", "wheat"), "tart" to listOf("milk", "eggs", "wheat")),
            listOf("mix", "crust", "tart").associateWith { all.getValue(it).containedAllergens() },
        )
    }

    @Test
    fun byId_linkedRecipeLosesAnAllergen_dropsItFromTheParentToo() = withRepository { recipes ->
        saveTart(recipes)
        recipes.save(Recipe("mix", "Margarine Mix", ingredients = listOf(Ingredient("margarine"))))

        val tart = recipes.byId("tart")

        assertEquals(listOf("eggs", "wheat"), tart?.containedAllergens())
    }

    @Test
    fun save_linkedAllergensSentByTheApp_ignoresThem() = withRepository { recipes ->
        recipes.save(Recipe("crust", "Crust"))

        recipes.save(Recipe("tart", "Tart", ingredients = listOf(Ingredient("crust", recipeId = "crust", linkedAllergens = listOf("fish")))))

        assertEquals(emptyList(), recipes.byId("tart")?.containedAllergens())
    }

    @Test
    fun byId_storedLinksFormALoop_stillReturnsTheRecipe() = withRepository { recipes ->
        recipes.save(Recipe("a", "A", ingredients = listOf(Ingredient("milk", allergens = listOf("milk")))))
        recipes.save(Recipe("b", "B", ingredients = listOf(Ingredient("a", recipeId = "a"), Ingredient("eggs", allergens = listOf("eggs")))))
        // The write routes reject this; the repository doesn't check.
        recipes.save(Recipe("a", "A", ingredients = listOf(Ingredient("b", recipeId = "b"), Ingredient("milk", allergens = listOf("milk")))))

        val a = recipes.byId("a")

        assertEquals(listOf("milk", "eggs"), a?.containedAllergens())
    }

    @Test
    fun all_dietaryLabel_returnsOnlyRecipesLabeledWithIt() = withRepository { recipes ->
        recipes.save(Recipe("salad", "Salad", dietaryLabels = listOf("vegan", "nut-free"), tags = listOf("dinner")))
        recipes.save(Recipe("cake", "Cake", dietaryLabels = listOf("nut-free")))
        recipes.save(Recipe("stew", "Stew", dietaryLabels = listOf("vegan")))

        val vegan = recipes.all(dietaryLabel = "vegan")
        val veganDinner = recipes.all(tag = "dinner", dietaryLabel = "vegan")

        assertEquals(listOf("salad", "stew"), vegan.map { it.id })
        assertEquals(listOf("salad"), veganDinner.map { it.id })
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

        assertEquals(edited.copy(version = 2), recipes.byId("a"))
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
                application { module(PostgresRecipeRepository(dataSource), FakeUserRepository(), FakeDeviceRepository()) }
                val client = createClient { install(ContentNegotiation) { json() } }

                val recipes = client.get("/api/v1/recipes").body<List<Recipe>>()

                assertEquals(sampleRecipes, recipes)
            }
        }
    }

    // Save keys (RC-126).

    private val toast = Recipe(
        id = "toast",
        title = "Toast",
        ingredients = listOf(Ingredient("bread")),
        steps = listOf("Toast the bread."),
        servings = 2,
    )
    private val form = "7d0f4c3e-2f43-4f7a-9d3b-0f6a5a1c9e21"

    private suspend fun RecipeRepository.added() = all().drop(sampleRecipes.size)

    @Test
    fun create_sameKeyAgain_replacesTheRecipeItMade() = withRepository { recipes ->
        recipes.create(toast, "ada", SaveKey(form, 1))

        val result = recipes.create(toast.copy(id = "toast-2", title = "French Toast"), "ada", SaveKey(form, 2))

        assertEquals(CreateResult("toast", stale = false), result)
        assertEquals(listOf(toast.copy(title = "French Toast", version = 2)), recipes.added())
        assertEquals("toast", recipes.createdId("ada", SaveKey(form, 3)))
    }

    @Test
    fun create_earlierAttemptArrivesLate_keepsTheLaterText() = withRepository { recipes ->
        recipes.create(toast.copy(title = "Latest"), "ada", SaveKey(form, 2))

        val result = recipes.create(toast.copy(id = "toast-2", title = "Older"), "ada", SaveKey(form, 1))

        assertEquals(CreateResult("toast", stale = false), result)
        assertEquals(listOf("Latest"), recipes.added().map { it.title })
    }

    @Test
    fun create_sameKeyAtTheSameTime_addsOneRecipe() = withRepository { recipes ->
        coroutineScope {
            (1..8).map { attempt ->
                async { recipes.create(toast.copy(id = "toast-$attempt", title = "Attempt $attempt"), "ada", SaveKey(form, attempt)) }
            }.awaitAll()
        }

        assertEquals(listOf("Attempt 8"), recipes.added().map { it.title })
    }

    @Test
    fun create_recipeEditedSinceWithoutTheKey_isStaleAndSavesNothing() = withRepository { recipes ->
        recipes.create(toast, "ada", SaveKey(form, 1))
        recipes.update(toast.copy(title = "Edited elsewhere"))

        val result = recipes.create(toast, "ada", SaveKey(form, 2))

        assertEquals(CreateResult("toast", stale = true), result)
        assertEquals(listOf("Edited elsewhere"), recipes.added().map { it.title })
    }

    @Test
    fun create_sameKeyByAnotherOwner_addsTheirOwn() = withRepository { recipes ->
        recipes.create(toast, "ada", SaveKey(form, 1))

        recipes.create(toast.copy(id = "graces-toast"), "grace", SaveKey(form, 2))

        assertEquals(listOf("toast", "graces-toast"), recipes.added().map { it.id })
        assertEquals(RecipeOwnership("ada"), recipes.ownership("toast"))
    }

    @Test
    fun create_noKeyTwice_addsBoth() = withRepository { recipes ->
        recipes.create(toast, "ada", key = null)

        recipes.create(toast.copy(id = "toast-2"), "ada", key = null)

        assertEquals(listOf("toast", "toast-2"), recipes.added().map { it.id })
    }

    @Test
    fun update_sameKeyFromTheOldVersion_savesOverItsOwnEdit() = withRepository { recipes ->
        recipes.create(toast, "ada", SaveKey(form, 1))
        val edit = "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed"
        recipes.update(toast.copy(title = "First try"), SaveKey(edit, 1))

        val result = recipes.update(toast.copy(title = "Second try"), SaveKey(edit, 2))

        assertEquals(UpdateResult.Saved, result)
        assertEquals(toast.copy(title = "Second try", version = 3), recipes.byId("toast"))
    }

    @Test
    fun update_anotherKeyFromTheOldVersion_isStale() = withRepository { recipes ->
        recipes.create(toast, "ada", SaveKey(form, 1))
        recipes.update(toast.copy(title = "First try"), SaveKey("1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed", 1))

        val result = recipes.update(toast.copy(title = "Too late"), SaveKey(form, 2))

        assertEquals(UpdateResult.Stale, result)
        assertEquals("First try", recipes.byId("toast")?.title)
    }

    private val brodo = Recipe(
        id = "brodo",
        title = "Broth",
        ingredients = listOf(Ingredient("chicken", 1.0, note = "whole"), Ingredient("salt")),
        steps = listOf("Simmer.", "Strain."),
        equipment = listOf("stockpot"),
        notes = "Freezes well.",
    )

    private val caldo = RecipeTranslation(
        text = RecipeText(
            title = "Caldo",
            ingredients = listOf(IngredientText("pollo", note = "entero"), IngredientText("sal")),
            steps = listOf("Cocine a fuego lento, sin tapar.", "Cuele \"bien\" {todo}."),
            equipment = listOf("olla grande"),
            notes = "Se congela bien.",
        ),
        machineTranslated = true,
        reviewed = false,
        recipeVersion = 1,
    )

    @Test
    fun saveTranslation_everyField_readsBackUnchangedByLanguage() = withRepository { recipes ->
        recipes.save(brodo)

        recipes.saveTranslation("brodo", "es", caldo)

        assertEquals(mapOf("es" to caldo), recipes.translations("brodo"))
    }

    @Test
    fun saveTranslation_onlyATitle_readsBackWithEmptyListsAndNoNotes() = withRepository { recipes ->
        val titleOnly = caldo.copy(text = RecipeText("Sabaw"))
        recipes.save(brodo)

        recipes.saveTranslation("brodo", "fil", titleOnly)

        assertEquals(mapOf("fil" to titleOnly), recipes.translations("brodo"))
    }

    @Test
    fun saveTranslation_sameLanguageAgain_replacesIt() = withRepository { recipes ->
        val corrected = caldo.copy(text = caldo.text.copy(title = "Caldo de pollo"), machineTranslated = false, reviewed = true, recipeVersion = 2)
        recipes.save(brodo)
        recipes.saveTranslation("brodo", "es", caldo)

        recipes.saveTranslation("brodo", "es", corrected)

        assertEquals(mapOf("es" to corrected), recipes.translations("brodo"))
    }

    @Test
    fun saveTranslation_twoLanguages_listsThemOnTheRecipeAndChangesNothingElse() = withRepository { recipes ->
        recipes.save(brodo)

        recipes.saveTranslation("brodo", "fil", caldo.copy(text = RecipeText("Sabaw")))
        recipes.saveTranslation("brodo", "es", caldo)

        val expected = brodo.copy(translationLanguages = listOf("es", "fil"))
        assertEquals(expected, recipes.byId("brodo"))
        assertEquals(sampleRecipes + expected, recipes.all())
    }

    @Test
    fun saveTranslation_noSuchRecipe_fails() = withRepository { recipes ->
        assertFails { recipes.saveTranslation("missing", "es", caldo) }

        assertEquals(emptyMap(), recipes.translations("missing"))
    }

    @Test
    fun update_translatedRecipe_keepsTheTranslationAndTheVersionItWasMadeFrom() = withRepository { recipes ->
        recipes.save(brodo)
        recipes.saveTranslation("brodo", "es", caldo)

        recipes.update(brodo.copy(title = "Chicken broth", version = 1, translationLanguages = emptyList()))

        assertEquals(mapOf("es" to caldo), recipes.translations("brodo"))
        assertEquals(brodo.copy(title = "Chicken broth", version = 2, translationLanguages = listOf("es")), recipes.byId("brodo"))
    }

    @Test
    fun getTranslation_postgresRepository_fitsUntilTheTextIsEdited() {
        openDatabase(emptyDatabase()).use { dataSource ->
            testApplication {
                val recipes = PostgresRecipeRepository(dataSource)
                application { module(recipes, FakeUserRepository(), FakeDeviceRepository()) }
                val client = createClient { install(ContentNegotiation) { json() } }
                recipes.save(brodo)
                recipes.saveTranslation("brodo", "es", caldo)
                val doubled = brodo.copy(ingredients = brodo.ingredients.map { it.copy(quantity = 2.0) }, servings = 8)

                recipes.update(doubled)
                val kept = client.get("/api/v1/recipes/brodo/translations/es")
                recipes.update(doubled.copy(title = "Chicken broth", version = 2))
                val outdated = client.get("/api/v1/recipes/brodo/translations/es")

                assertEquals("Caldo" to 2, kept.body<TranslatedRecipe>().let { it.title to it.recipeVersion })
                assertEquals(HttpStatusCode.NotFound, outdated.status)
            }
        }
    }

    @Test
    fun addImage_several_areReadInTheOrderAddedWithoutANewVersion() = withRepository { recipes ->
        val id = sampleRecipes.first().id
        val cover = RecipeImage("cover", altText = "A tall stack")
        val second = RecipeImage("second")

        val results = listOf(cover, second).map { recipes.addImage(id, it) }

        val expected = sampleRecipes.first().copy(images = listOf(cover, second))
        assertEquals(listOf(AddImageResult.Added, AddImageResult.Added), results)
        assertEquals(expected, recipes.byId(id))
        assertEquals(listOf(expected) + sampleRecipes.drop(1), recipes.all())
    }

    @Test
    fun addImage_manyAtOnce_stopsAtTheMostARecipeCanHave() = withRepository { recipes ->
        val id = sampleRecipes.first().id

        val results = coroutineScope {
            (1..MAX_RECIPE_IMAGES + 2).map { async { recipes.addImage(id, RecipeImage("image-$it")) } }.awaitAll()
        }

        assertEquals(MAX_RECIPE_IMAGES, results.count { it == AddImageResult.Added })
        assertEquals(2, results.count { it == AddImageResult.Full })
        assertEquals(MAX_RECIPE_IMAGES, recipes.byId(id)?.images?.size)
    }

    @Test
    fun addImage_noSuchRecipe_saysMissing() = withRepository { recipes ->
        val result = recipes.addImage("no-such-recipe", RecipeImage("cover"))

        assertEquals(AddImageResult.Missing, result)
    }

    @Test
    fun save_recipeWithImages_keepsTheStoredOnes() = withRepository { recipes ->
        val recipe = sampleRecipes.first()
        recipes.addImage(recipe.id, RecipeImage("cover"))

        recipes.save(recipe.copy(images = listOf(RecipeImage("made-up"))))

        assertEquals(listOf(RecipeImage("cover")), recipes.byId(recipe.id)?.images)
    }

    @Test
    fun addImage_sameUploadKeyTwice_keepsOnlyTheFirst() = withRepository { recipes ->
        val (id, otherId) = sampleRecipes.map { it.id }
        val first = RecipeImage("first", altText = "Soup")

        val results = listOf(
            recipes.addImage(id, first, uploadKey = "key"),
            recipes.addImage(id, RecipeImage("again"), uploadKey = "key"),
            recipes.addImage(otherId, RecipeImage("elsewhere"), uploadKey = "key"),
        )

        assertEquals(listOf(AddImageResult.Added, AddImageResult.AlreadyAdded(first), AddImageResult.Added), results)
        assertEquals(listOf(first), recipes.byId(id)?.images)
        assertEquals(first, recipes.uploadedImage(id, "key"))
        assertNull(recipes.uploadedImage(id, "another key"))
    }

    @Test
    fun arrangeImages_newOrderTextAndRemoval_storesThemWithoutANewVersion() = withRepository { recipes ->
        val recipe = sampleRecipes.first()
        listOf("a", "b", "c").forEach { recipes.addImage(recipe.id, RecipeImage(it), uploadKey = "key-$it") }
        val wanted = listOf(RecipeImage("c", altText = "The whole cake"), RecipeImage("a"))

        val result = recipes.arrangeImages(recipe.id, RecipeImageArrangement(wanted, removed = listOf("b")))

        assertEquals(ArrangedImages(wanted, removed = listOf("b")), result)
        assertEquals(recipe.copy(images = wanted), recipes.byId(recipe.id))
        // Still known by their upload keys, and the next photo goes last.
        assertEquals(wanted.first(), recipes.uploadedImage(recipe.id, "key-c"))
        recipes.addImage(recipe.id, RecipeImage("d"))
        assertEquals(wanted + RecipeImage("d"), recipes.byId(recipe.id)?.images)
    }

    @Test
    fun arrangeImages_photosOnlyOneSideKnows_keepsStoredOnesLastAndIgnoresTheRest() = withRepository { recipes ->
        val (id, otherId) = sampleRecipes.map { it.id }
        listOf("a", "added-elsewhere", "b").forEach { recipes.addImage(id, RecipeImage(it)) }
        recipes.addImage(otherId, RecipeImage("not-mine"))
        val sent = listOf("b", "gone", "not-mine", "a", "b").map { RecipeImage(it) }

        val result = recipes.arrangeImages(id, RecipeImageArrangement(sent, removed = listOf("not-mine", "gone")))

        assertEquals(ArrangedImages(listOf("b", "a", "added-elsewhere").map { RecipeImage(it) }, removed = emptyList()), result)
        assertEquals(listOf(RecipeImage("not-mine")), recipes.byId(otherId)?.images)
    }

    @Test
    fun arrangeImages_noSuchRecipe_returnsNull() = withRepository { recipes ->
        val result = recipes.arrangeImages("no-such-recipe", RecipeImageArrangement(emptyList()))

        assertNull(result)
    }

    // Versions (RC-120).

    private val crust = Recipe(
        id = "crust",
        title = "Pie Crust",
        ingredients = listOf(
            Ingredient("flour", quantity = 2.5, unit = "cup", allergens = listOf("wheat")),
            Ingredient("lard", quantity = 0.333, unit = "cup", note = "cold"),
        ),
        steps = listOf("Rub in the lard.", "Chill."),
        notes = "Keeps for a week.",
        language = "pt-BR",
        source = RecipeSource("Pies", "Ana", "https://example.com"),
        servings = 8,
        yieldLabel = "1 crust",
        equipment = listOf("pie dish"),
        prepMinutes = 20,
        cookMinutes = 5,
        totalMinutes = 90,
        tags = listOf("baking"),
        dietaryLabels = listOf("dairy-free"),
    )
    private val butterCrust = Recipe(
        id = "crust",
        title = "Butter Crust",
        ingredients = listOf(Ingredient("butter", allergens = listOf("milk"))),
        steps = listOf("Mix."),
        servings = 4,
    )

    private fun pie(crustVersion: Int?) = Recipe(
        id = "pie",
        title = "Pie",
        ingredients = listOf(Ingredient("pie crust", recipeId = "crust", recipeVersion = crustVersion)),
        steps = listOf("Bake."),
        servings = 8,
    )

    @Test
    fun byId_versionReplacedByLaterSaves_readsEveryFieldUnchanged() = withRepository { recipes ->
        recipes.save(crust)
        recipes.update(butterCrust)
        recipes.update(butterCrust.copy(title = "Third Crust", version = 2))

        val versions = listOf(1, 2, 3).map { recipes.byId("crust", it) }

        val expected = listOf(crust.copy(newerVersion = 3), butterCrust.copy(version = 2, newerVersion = 3), butterCrust.copy(title = "Third Crust", version = 3))
        assertEquals<List<Recipe?>>(expected, versions)
        assertEquals(listOf(2, 1), recipes.olderVersions("crust"))
    }

    @Test
    fun byId_versionItNeverHad_returnsNull() = withRepository { recipes ->
        recipes.save(crust)

        val versions = listOf(0, 2, -1).map { recipes.byId("crust", it) }

        assertEquals(listOf(null, null, null), versions)
        assertNull(recipes.byId("no-such-recipe", 1))
    }

    @Test
    fun byId_seededRecipe_hasOnlyItsOneVersion() = withRepository { recipes ->
        val recipe = sampleRecipes.first()

        val version = recipes.byId(recipe.id, 1)

        assertEquals(recipe, version)
        assertEquals(emptyList(), recipes.olderVersions(recipe.id))
    }

    @Test
    fun update_staleEdit_keepsNoVersion() = withRepository { recipes ->
        recipes.save(crust)
        recipes.update(butterCrust)

        recipes.update(crust)

        assertEquals(listOf(1), recipes.olderVersions("crust"))
    }

    @Test
    fun byId_olderVersion_showsTodaysPhotosAndTitlesButNoTranslations() = withRepository { recipes ->
        val related = sampleRecipes.first()
        recipes.save(crust.copy(relatedRecipes = listOf(RecipeReference(related.id, related.title))))
        recipes.saveTranslation("crust", "es", RecipeTranslation(RecipeText("Masa"), machineTranslated = true, reviewed = false, recipeVersion = 1))
        recipes.update(butterCrust)
        recipes.addImage("crust", RecipeImage("photo"))
        recipes.save(related.copy(title = "New Title"))

        val old = recipes.byId("crust", 1)

        assertEquals(listOf(RecipeImage("photo")), old?.images)
        assertEquals(listOf(RecipeReference(related.id, "New Title")), old?.relatedRecipes)
        assertEquals(emptyList(), old?.translationLanguages)
    }

    @Test
    fun update_linkStaysOnAVersion_keepsItAndSaysThereIsANewerOne() = withRepository { recipes ->
        recipes.save(crust)
        recipes.save(pie(crustVersion = 1))
        val before = recipes.byId("pie")

        recipes.update(butterCrust)

        val link = recipes.byId("pie")!!.ingredients.single()
        assertEquals(1 to null, before!!.ingredients.single().let { it.recipeVersion to it.newerRecipeVersion })
        assertEquals(1 to 2, link.recipeVersion to link.newerRecipeVersion)
        assertEquals(link, recipes.all().single { it.id == "pie" }.ingredients.single())
        assertEquals(listOf("pie"), recipes.byId("crust")?.usedIn?.map { it.id })
    }

    @Test
    fun update_linkFollowsTheLatest_hasNoVersionToCompare() = withRepository { recipes ->
        recipes.save(crust)
        recipes.save(pie(crustVersion = null))

        recipes.update(butterCrust)

        val link = recipes.byId("pie")!!.ingredients.single()
        assertEquals(null to null, link.recipeVersion to link.newerRecipeVersion)
        assertEquals(listOf("milk"), link.linkedAllergens)
    }

    @Test
    fun byId_linksToOldAndLatestVersions_haveThatVersionsAllergensAtEveryLevel() = withRepository { recipes ->
        recipes.save(crust)
        recipes.save(pie(crustVersion = 1))
        val both = Recipe(
            id = "menu",
            title = "Menu",
            ingredients = listOf(
                Ingredient("pie", recipeId = "pie"),
                Ingredient("old crust", recipeId = "crust", recipeVersion = 1),
                Ingredient("latest crust, by number", recipeId = "crust", recipeVersion = 2),
                Ingredient("new crust", recipeId = "crust"),
            ),
            steps = listOf("Serve."),
            servings = 8,
        )
        recipes.update(butterCrust)
        recipes.save(both)

        val menu = recipes.byId("menu")

        assertEquals(listOf(listOf("wheat"), listOf("wheat"), listOf("milk"), listOf("milk")), menu?.ingredients?.map { it.linkedAllergens })
        assertEquals(menu, recipes.all().single { it.id == "menu" })
    }

    @Test
    fun byId_olderVersionWithLinks_fillsInTheirAllergensAndNewerVersions() = withRepository { recipes ->
        recipes.save(crust)
        recipes.save(pie(crustVersion = 1))
        recipes.update(butterCrust)
        recipes.update(pie(crustVersion = null))

        val old = recipes.byId("pie", 1)!!.ingredients.single()

        assertEquals(pie(1).ingredients.single().copy(newerRecipeVersion = 2, linkedAllergens = listOf("wheat")), old)
    }

    @Test
    fun openDatabase_recipesFromBeforeVersions_haveOneVersionAndLinksThatFollow() {
        val config = emptyDatabase()
        migrateTo(config, "25")
        DriverManager.getConnection(config.url, config.user, config.password).use { connection ->
            connection.createStatement().execute(
                """
                INSERT INTO recipes (id, title, servings, version) VALUES ('crust', 'Crust', 8, 3), ('pie', 'Pie', 8, 1);
                INSERT INTO recipe_ingredients (recipe_id, position, name, linked_recipe_id) VALUES ('pie', 0, 'crust', 'crust');
                """.trimIndent(),
            )
        }

        openDatabase(config).use { dataSource ->
            runBlocking {
                val recipes = PostgresRecipeRepository(dataSource)
                assertEquals("Crust" to null, recipes.byId("crust", 3)?.let { it.title to it.newerVersion })
                assertEquals(emptyList(), recipes.olderVersions("crust"))
                assertNull(recipes.byId("crust", 2))
                assertEquals(Ingredient("crust", recipeId = "crust"), recipes.byId("pie")?.ingredients?.single())
            }
        }
    }

    // The yield's amount and item (RC-118).

    private val pieYield = Recipe(
        "pie", "Pie", steps = listOf("Bake."), servings = 8,
        yieldLabel = "1 pie", yieldParts = YieldParts(1.0, "pie", "pies"),
    )

    @Test
    fun save_yieldWithParts_readsThemBack() = withRepository { recipes ->
        recipes.save(pieYield)

        assertEquals(pieYield, recipes.byId("pie"))
    }

    @Test
    fun update_olderAppSendsOnlyTheSameYieldText_keepsTheParts() = withRepository { recipes ->
        recipes.save(pieYield)

        recipes.update(pieYield.copy(title = "Apple Pie", yieldParts = null))

        val stored = recipes.byId("pie")!!
        assertEquals("Apple Pie" to pieYield.yieldParts, stored.title to stored.yieldParts)
    }

    @Test
    fun update_newYieldTextWithoutParts_dropsTheParts() = withRepository { recipes ->
        recipes.save(pieYield)

        recipes.update(pieYield.copy(yieldLabel = "2-3 pies", yieldParts = null))

        val stored = recipes.byId("pie")!!
        assertEquals("2-3 pies" to null, stored.yieldLabel to stored.yieldParts)
    }

    @Test
    fun openDatabase_yieldsFromBeforeParts_splitsTheOnesItCanAndKeepsEveryText() {
        val expected: Map<String?, YieldParts?> = mapOf(
            "1 pie" to YieldParts(1.0, singular = "pie"),
            "24 cookies" to YieldParts(24.0, plural = "cookies"),
            " 1,5 l " to YieldParts(1.5, plural = "l"),
            "0.5 sheet cake" to YieldParts(0.5, singular = "sheet cake"),
            "1 (9-inch) pie" to YieldParts(1.0, singular = "(9-inch) pie"),
            "2 loaves of bread" to YieldParts(2.0, plural = "loaves of bread"),
        ) + listOf("12", "one loaf", "2-3 dozen", "2 – 3 dozen", "2 to 3 dozen", "1 1/2 loaves", "1 ½ loaves", "1,000 cookies", "0 pies").associateWith { null as YieldParts? }
        val config = emptyDatabase()
        migrateTo(config, "26")
        DriverManager.getConnection(config.url, config.user, config.password).use { connection ->
            connection.prepareStatement("INSERT INTO recipes (id, title, servings, yield_label) VALUES (?, 'A', 1, ?)").use { insert ->
                expected.keys.forEach { label ->
                    insert.setString(1, "yield $label")
                    insert.setString(2, label)
                    insert.executeUpdate()
                }
            }
        }

        val migrated = openDatabase(config).use { dataSource -> runBlocking { PostgresRecipeRepository(dataSource).all() } }

        assertEquals(expected, migrated.filter { it.id.startsWith("yield ") }.associate { it.yieldLabel to it.yieldParts })
    }

    // Copies (RC-43).

    /** Like [withRepository], with the users' names and a way to run SQL for what no route does yet. */
    private fun withCopies(block: suspend (RecipeRepository, UserRepository, sql: (String) -> Unit) -> Unit) {
        val config = emptyDatabase()
        openDatabase(config).use { dataSource ->
            val sql = { statement: String ->
                DriverManager.getConnection(config.url, config.user, config.password).use { it.createStatement().execute(statement) }
                Unit
            }
            runBlocking { block(PostgresRecipeRepository(dataSource), PostgresUserRepository(dataSource), sql) }
        }
    }

    private suspend fun RecipeRepository.copyOf(id: String, key: SaveKey? = null) =
        checkNotNull(byId(checkNotNull(copy(id, ownerId = "bo", key))))

    @Test
    fun copy_everyField_isTheUsersOwnAndCreditsTheOriginal() = withCopies { recipes, users, _ ->
        val related = RecipeReference(sampleRecipes.first().id, sampleRecipes.first().title)
        val full = crust.copy(
            ingredients = crust.ingredients + Ingredient("batter", recipeId = related.id, recipeVersion = 1),
            yieldParts = YieldParts(1.0, "crust", "crusts"),
            relatedRecipes = listOf(related),
        )
        users.saveDisplayName("ada", "Chef Ada")
        recipes.save(full, ownerId = "ada")
        recipes.addImage("crust", RecipeImage("photo"))
        val before = recipes.byId("crust")

        val copy = recipes.copyOf("crust")

        assertEquals(full.copy(id = copy.id, adaptedFrom = AdaptedFrom("Pie Crust", "crust", "Chef Ada")), copy)
        assertEquals(RecipeOwnership("bo"), recipes.ownership(copy.id))
        assertEquals(before, recipes.byId("crust"))
    }

    @Test
    fun copy_unknownRecipe_returnsNullAndAddsNothing() = withRepository { recipes ->
        val id = recipes.copy("no-such-recipe", ownerId = "bo", key = null)

        assertNull(id)
        assertEquals(sampleRecipes.size, recipes.all().size)
    }

    @Test
    fun copy_originalNeverHadAnOwner_creditsItsTitleOnly() = withRepository { recipes ->
        val original = sampleRecipes.first()

        val copy = recipes.copyOf(original.id)

        assertEquals(AdaptedFrom(original.title, original.id), copy.adaptedFrom)
    }

    @Test
    fun copy_sameKeyAtTheSameTime_addsOneCopy() = withRepository { recipes ->
        val key = SaveKey("form", 1)

        val ids = coroutineScope { List(4) { async { recipes.copy(sampleRecipes.first().id, "bo", key) } }.awaitAll() }

        assertEquals(1, ids.distinct().size)
        assertEquals(sampleRecipes.size + 1, recipes.all().size)
        assertEquals(1, recipes.byId(ids.first()!!)?.version)
    }

    @Test
    fun update_copyWithAnotherCredit_keepsTheRealOneInEveryVersion() = withRepository { recipes ->
        recipes.save(crust, ownerId = "ada")
        val copy = recipes.copyOf("crust")

        recipes.update(copy.copy(title = "My Crust", adaptedFrom = AdaptedFrom("Made up")))

        val credit = AdaptedFrom("Pie Crust", "crust")
        assertEquals("My Crust" to credit, recipes.byId(copy.id)?.let { it.title to it.adaptedFrom })
        assertEquals("Pie Crust" to credit, recipes.byId(copy.id, 1)?.let { it.title to it.adaptedFrom })
    }

    @Test
    fun update_originalRenamedAfterTheCopy_leavesTheCopyAlone() = withRepository { recipes ->
        recipes.save(crust, ownerId = "ada")
        val copy = recipes.copyOf("crust")

        recipes.update(butterCrust)

        assertEquals(copy, recipes.byId(copy.id))
    }

    @Test
    fun byId_authorChangesThenRemovesTheirName_showsTheNameTheyHaveNow() = withCopies { recipes, users, _ ->
        users.saveDisplayName("ada", "Chef Ada")
        recipes.save(crust, ownerId = "ada")
        val copy = recipes.copyOf("crust")

        users.saveDisplayName("ada", "Ada L.")
        val renamed = recipes.byId(copy.id)?.adaptedFrom
        users.saveDisplayName("ada", null)
        val removed = recipes.byId(copy.id)?.adaptedFrom

        assertEquals("Ada L.", renamed?.author)
        assertEquals(AdaptedFrom("Pie Crust", "crust"), removed)
    }

    @Test
    fun byId_originalDeleted_keepsTheTitleAndAuthorWithoutTheLink() = withCopies { recipes, users, sql ->
        users.saveDisplayName("ada", "Chef Ada")
        recipes.save(crust, ownerId = "ada")
        val copy = recipes.copyOf("crust")

        sql("DELETE FROM recipes WHERE id = 'crust'")

        assertEquals(AdaptedFrom("Pie Crust", recipeId = null, author = "Chef Ada"), recipes.byId(copy.id)?.adaptedFrom)
    }

    @Test
    fun byId_authorDeletedTheirAccount_saysFormerMember() = withCopies { recipes, users, sql ->
        users.saveDisplayName("ada", "Chef Ada")
        recipes.save(crust, ownerId = "ada")
        val copy = recipes.copyOf("crust")

        sql("UPDATE recipes SET adapted_from_owner_id = NULL, adapted_from_former_member = true WHERE adapted_from_owner_id = 'ada'")

        assertEquals(AdaptedFrom("Pie Crust", "crust", author = null, formerMember = true), recipes.byId(copy.id)?.adaptedFrom)
    }
}
