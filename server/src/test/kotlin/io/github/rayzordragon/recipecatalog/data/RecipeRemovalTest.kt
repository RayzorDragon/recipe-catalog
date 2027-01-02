package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RemovalNotice
import io.github.rayzordragon.recipecatalog.containedAllergens
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.*

/** Removing recipes (RC-40) in a real Postgres in Docker, emptied before each test. */
class RecipeRemovalTest {

    companion object {
        private val postgres = PostgreSQLContainer("postgres:18").apply { start() }
        private val dataSource = openDatabase(DatabaseConfig(postgres.jdbcUrl, postgres.username, postgres.password))

        @JvmStatic
        @AfterClass
        fun stopPostgres() {
            dataSource.close()
            postgres.stop()
        }
    }

    private val recipes = PostgresRecipeRepository(dataSource)
    private val butter = Ingredient("butter", allergens = listOf("milk"))
    private val cream = Recipe("cream", "Pastry Cream", ingredients = listOf(butter), steps = listOf("Whisk."))
    private val link = Ingredient("pastry cream", quantity = 2.0, unit = "cup", note = "cold", recipeId = "cream", allergens = listOf("eggs"))
    private val plain = link.copy(recipeId = null, allergens = listOf("milk", "eggs"))
    private val tart = Recipe("tart", "Fruit Tart", ingredients = listOf(Ingredient("fruit"), link), steps = listOf("Fill."))

    @BeforeTest
    fun emptyTables() = execute("TRUNCATE recipes CASCADE")

    private fun execute(sql: String) {
        dataSource.connection.use { connection -> connection.createStatement().use { it.execute(sql) } }
    }

    /** As if the notice had run out: the promised day is over, also where days end last. */
    private fun passDate() = execute("UPDATE recipe_removals SET removal_date = current_date - 2")

    private suspend fun adasCreamInGracesTart() {
        recipes.save(cream, ownerId = "ada")
        recipes.save(tart, ownerId = "grace")
    }

    @Test
    fun remove_anotherUserLinksToIt_keepsItFor30Days() = runBlocking {
        adasCreamInGracesTart()
        val today = LocalDate.now(ZoneOffset.UTC)

        val result = recipes.remove("cream")

        val date = assertIs<RemovalResult.Pending>(result).removalDate
        // Two dates, in case midnight passed during the test.
        assertTrue(LocalDate.parse(date) in listOf(today.plusDays(30), today.plusDays(31)), date)
        assertEquals(listOf("cream" to date, "tart" to null), recipes.all(viewerId = "ada").map { it.id to it.removalDate })
        assertEquals(date, recipes.byId("cream")?.removalDate)
        assertEquals(listOf(null, date), recipes.byId("tart")?.ingredients?.map { it.linkedRemovalDate })
    }

    @Test
    fun remove_alreadyGoingAway_keepsTheFirstDate() = runBlocking {
        adasCreamInGracesTart()
        recipes.remove("cream")
        execute("UPDATE recipe_removals SET removal_date = '2100-01-31'")

        val again = recipes.remove("cream")

        assertEquals(RemovalResult.Pending("2100-01-31"), again)
    }

    @Test
    fun remove_onlyOwnRecipesLinkToIt_deletesItAtOnceWithItsPhotos() = runBlocking {
        recipes.save(cream, ownerId = "ada")
        recipes.save(tart, ownerId = "ada")
        recipes.addImage("cream", RecipeImage("photo"))

        val result = recipes.remove("cream")

        assertEquals(RemovalResult.Deleted(listOf("photo")), result)
        assertNull(recipes.byId("cream"))
        assertEquals(plain, recipes.byId("tart")?.ingredients?.last())
    }

    @Test
    fun remove_noticePromised_keepsItFor30DaysThoughNobodyLinksToIt() = runBlocking {
        recipes.save(cream, ownerId = "ada")

        val result = recipes.remove("cream", alwaysNotice = true)

        assertEquals(assertIs<RemovalResult.Pending>(result).removalDate, recipes.byId("cream")?.removalDate)
    }

    @Test
    fun all_recipeGoingAway_listsItOnlyForItsOwner() = runBlocking {
        recipes.save(cream.copy(tags = listOf("dessert"), dietaryLabels = listOf("vegetarian")), ownerId = "ada")
        recipes.save(tart, ownerId = "grace")
        recipes.save(Recipe("old", "From before sign-in", steps = listOf("Mix.")))
        listOf("cream", "old").forEach { recipes.remove(it, alwaysNotice = true) }

        val listed = listOf(null, "grace", "ada").map { viewer -> recipes.all(viewerId = viewer).map { it.id } }

        assertEquals(listOf(listOf("tart"), listOf("tart"), listOf("cream", "tart")), listed)
        assertEquals(emptyList(), recipes.all(tag = "dessert", viewerId = "grace"))
        assertEquals(emptyList(), recipes.all(dietaryLabel = "vegetarian"))
    }

    @Test
    fun keep_recipeGoingAway_bringsItBackAndClearsTheNotices() = runBlocking {
        adasCreamInGracesTart()
        recipes.remove("cream")
        passDate()

        val kept = recipes.keep("cream")

        assertTrue(kept)
        assertEquals(listOf("cream" to null, "tart" to null), recipes.all().map { it.id to it.removalDate })
        assertEquals(listOf(null, null), recipes.byId("tart")?.ingredients?.map { it.linkedRemovalDate })
        assertEquals(emptyList(), recipes.removalNotices("grace"))
        assertNull(recipes.deleteDue("cream"))
    }

    @Test
    fun keep_recipeThatStaysOrIsGone_onlySaysWhetherItsThere() = runBlocking {
        recipes.save(cream, ownerId = "ada")

        val kept = listOf("cream", "no-such-recipe").map { recipes.keep(it) }

        assertEquals(listOf(true, false), kept)
    }

    @Test
    fun usedByOthers_ownAndOthersRecipesLink_countsOnlyTheOthers() = runBlocking {
        recipes.save(cream, ownerId = "ada")
        recipes.save(tart, ownerId = "ada")
        val byOwn = recipes.usedByOthers("cream")
        recipes.save(tart.copy(id = "old", title = "From before sign-in"))

        val byUnowned = recipes.usedByOthers("cream")

        assertEquals(listOf(false, true), listOf(byOwn, byUnowned))
    }

    @Test
    fun remove_unknownRecipe_saysMissing() = runBlocking {
        val result = recipes.remove("no-such-recipe")

        assertEquals(RemovalResult.Missing, result)
    }

    @Test
    fun dueRemovals_lastDayNotOverEverywhere_isEmpty() = runBlocking {
        adasCreamInGracesTart()
        recipes.remove("cream")
        execute("UPDATE recipe_removals SET removal_date = (now() AT TIME ZONE 'Etc/GMT+12')::date")

        val due = recipes.dueRemovals()

        assertEquals(emptyList(), due)
        assertNull(recipes.deleteDue("cream"))
        assertEquals(listOf("cream", "tart"), recipes.all(viewerId = "ada").map { it.id })
    }

    @Test
    fun deleteDue_linkedRecipe_leavesAPlainIngredientWithItsAllergens() = runBlocking {
        adasCreamInGracesTart()
        val allergensBefore = recipes.byId("tart")!!.containedAllergens()
        recipes.remove("cream")
        passDate()

        val deleted = recipes.dueRemovals().map { recipes.deleteDue(it) }

        assertEquals(listOf<List<String>?>(emptyList()), deleted)
        assertNull(recipes.byId("cream"))
        val left = recipes.byId("tart")!!
        assertEquals(listOf(Ingredient("fruit"), plain), left.ingredients)
        assertEquals(allergensBefore, left.containedAllergens())
    }

    @Test
    fun deleteDue_linkInAKeptVersion_isPlainTextThereToo() = runBlocking {
        recipes.save(cream, ownerId = "ada")
        recipes.save(cream.copy(ingredients = listOf(Ingredient("margarine"))), ownerId = "ada")
        recipes.save(tart.copy(ingredients = listOf(Ingredient("fruit"), link.copy(recipeVersion = 1))), ownerId = "grace")
        recipes.save(tart, ownerId = "grace")
        recipes.remove("cream")
        passDate()

        recipes.deleteDue("cream")

        // Version 1 stayed on the cream with butter; version 2 followed the one with margarine.
        assertEquals(plain, recipes.byId("tart", 1)?.ingredients?.last())
        assertEquals(plain.copy(allergens = listOf("eggs")), recipes.byId("tart")?.ingredients?.last())
    }

    @Test
    fun deleteDue_severalAtOnce_deleteItOnce() = runBlocking {
        adasCreamInGracesTart()
        recipes.addImage("cream", RecipeImage("photo"))
        recipes.remove("cream")
        passDate()

        val deleted = List(4) { async { recipes.deleteDue("cream") } }.awaitAll()

        assertEquals(listOf(listOf("photo")), deleted.filterNotNull())
        assertEquals(emptyList(), recipes.dueRemovals())
    }

    @Test
    fun removalNotices_severalRecipesLinkToIt_listsOnlyTheUsersOwn() = runBlocking {
        adasCreamInGracesTart()
        recipes.save(tart.copy(id = "eclair", title = "Éclair"), ownerId = "grace")
        recipes.save(tart.copy(id = "cake", title = "Cake"), ownerId = "linus")
        val date = assertIs<RemovalResult.Pending>(recipes.remove("cream")).removalDate

        val notices = listOf("grace", "linus", "ada").map { recipes.removalNotices(it) }

        fun notice(vararg usedBy: RecipeReference) = listOf(RemovalNotice(RecipeReference("cream", "Pastry Cream"), date, usedBy.toList()))
        assertEquals(setOf("tart", "eclair"), notices[0].single().usedBy.map { it.id }.toSet())
        assertEquals(notice(RecipeReference("cake", "Cake")), notices[1])
        assertEquals(emptyList(), notices[2])
    }

    @Test
    fun removalNotices_linkRemoved_clears() = runBlocking {
        adasCreamInGracesTart()
        recipes.remove("cream")

        recipes.update(recipes.byId("tart")!!.copy(ingredients = listOf(Ingredient("fruit"))))

        assertEquals(emptyList(), recipes.removalNotices("grace"))
    }

    @Test
    fun copy_olderVersion_copiesThatOne() = runBlocking {
        recipes.save(cream, ownerId = "ada")
        recipes.save(cream.copy(title = "Vegan Cream"), ownerId = "ada")

        val copyId = recipes.copy("cream", "grace", key = null, version = 1)

        assertEquals("Pastry Cream", recipes.byId(copyId!!)?.title)
        assertNull(recipes.copy("cream", "grace", key = null, version = 9))
    }
}
