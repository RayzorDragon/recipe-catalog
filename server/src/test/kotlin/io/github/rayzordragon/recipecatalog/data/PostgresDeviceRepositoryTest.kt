package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeReference
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.*
import kotlin.time.Duration.Companion.minutes

/** Runs against a real Postgres in Docker, emptied before each test. */
class PostgresDeviceRepositoryTest {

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

    private val devices = PostgresDeviceRepository(dataSource)
    private val recipes = PostgresRecipeRepository(dataSource)
    private val emails = PostgresEmailRepository(dataSource)

    @BeforeTest
    fun emptyTables() = execute("TRUNCATE email_settings, user_devices, recipe_update_notices, recipe_ingredients, recipes CASCADE")

    private fun execute(sql: String) {
        dataSource.connection.use { connection -> connection.createStatement().use { it.execute(sql) } }
    }

    /** Pastry Cream is Ada's; [users]' tarts (and one pie each for [alsoPies]) use it. */
    private suspend fun creamUsedBy(vararg users: String, alsoPies: List<String> = emptyList()) {
        recipes.save(Recipe("cream", "Pastry Cream", steps = listOf("Whisk.")), ownerId = "ada")
        users.forEach { recipes.save(using("tart-$it", "Tart"), ownerId = it) }
        alsoPies.forEach { recipes.save(using("pie-$it", "Pie"), ownerId = it) }
    }

    private fun using(id: String, title: String) = Recipe(
        id,
        title,
        ingredients = listOf(Ingredient("cream", recipeId = "cream"), Ingredient("more cream", recipeId = "cream")),
        steps = listOf("Fill."),
    )

    @Test
    fun claimUpdateNotices_linkedRecipesOwnerHasPhones_returnsThemWithTheirRecipe() = runBlocking {
        creamUsedBy("grace")
        devices.register("grace", "phone")
        devices.register("grace", "tablet")

        val notices = devices.claimUpdateNotices("cream")

        val notice = notices.single()
        assertEquals("grace", notice.userId)
        assertEquals(listOf(RecipeReference("tart-grace", "Tart")), notice.recipes)
        assertEquals(setOf("phone", "tablet"), notice.tokens.toSet())
    }

    @Test
    fun claimUpdateNotices_severalRecipesUseIt_returnsOneNoticeWithAllByTitle() = runBlocking {
        creamUsedBy("grace", alsoPies = listOf("grace"))
        devices.register("grace", "phone")

        val notices = devices.claimUpdateNotices("cream")

        assertEquals(listOf("Pie", "Tart"), notices.single().recipes.map { it.title })
        assertEquals(listOf("phone"), notices.single().tokens)
    }

    @Test
    fun claimUpdateNotices_ownRecipeNoPhoneOrNoOwner_returnsNobody() = runBlocking {
        creamUsedBy("ada", "linus")
        recipes.save(using("old", "Old Tart"), ownerId = null)
        devices.register("ada", "adas-phone")

        val notices = devices.claimUpdateNotices("cream")

        assertEquals(emptyList(), notices)
    }

    @Test
    fun claimUpdateNotices_againWithinAnHour_returnsNobody() = runBlocking {
        creamUsedBy("grace")
        devices.register("grace", "phone")
        devices.claimUpdateNotices("cream")
        execute("UPDATE recipe_update_notices SET sent_at = now() - interval '59 minutes'")

        val notices = devices.claimUpdateNotices("cream")

        assertEquals(emptyList(), notices)
    }

    @Test
    fun claimUpdateNotices_anHourLater_returnsThemAgainOnce() = runBlocking {
        creamUsedBy("grace")
        devices.register("grace", "phone")
        devices.claimUpdateNotices("cream")
        execute("UPDATE recipe_update_notices SET sent_at = now() - interval '1 hour'")

        val counts = List(2) { devices.claimUpdateNotices("cream").size }

        assertEquals(listOf(1, 0), counts)
    }

    @Test
    fun claimUpdateNotices_severalAtOnce_returnThemOnlyOnce() = runBlocking {
        creamUsedBy("grace")
        devices.register("grace", "phone")

        val counts = List(5) { async { devices.claimUpdateNotices("cream").size } }.awaitAll()

        assertEquals(1, counts.sum())
    }

    @Test
    fun register_someoneElseSignsInOnThePhone_movesItToThem() = runBlocking {
        creamUsedBy("grace", "linus")
        devices.register("grace", "phone")

        devices.register("linus", "phone")

        assertEquals(listOf("linus"), devices.claimUpdateNotices("cream").map { it.userId })
    }

    @Test
    fun register_moreThanTheMostPhones_dropsTheOldest() = runBlocking {
        creamUsedBy("grace")

        repeat(MAX_DEVICES_PER_USER + 1) { devices.register("grace", "phone-$it") }

        val tokens = devices.claimUpdateNotices("cream").single().tokens
        assertEquals(MAX_DEVICES_PER_USER, tokens.size)
        assertFalse("phone-0" in tokens)
    }

    @Test
    fun unregister_onePhone_leavesTheOthers() = runBlocking {
        creamUsedBy("grace")
        devices.register("grace", "phone")
        devices.register("grace", "tablet")

        devices.unregister("phone")

        assertEquals(listOf("tablet"), devices.claimUpdateNotices("cream").single().tokens)
    }

    // By email (RC-42).

    @Test
    fun claimUpdateNotices_byEmailWithoutPhone_queuesAnEmailAboutTheirRecipes() = runBlocking {
        creamUsedBy("grace", alsoPies = listOf("grace"))
        emails.turnOnRecipeUpdates("grace", "grace@example.com")

        val notices = devices.claimUpdateNotices("cream", byEmail = true)

        val email = assertNotNull(emails.claimDue(1.minutes))
        assertEquals(listOf("grace" to emptyList<String>()), notices.map { it.userId to it.tokens })
        assertEquals("grace@example.com", email.address)
        val theirs = listOf(RecipeReference("pie-grace", "Pie"), RecipeReference("tart-grace", "Tart"))
        assertEquals(RecipeUpdateContent("Pastry Cream", theirs), email.content)
        assertNull(emails.claimDue(1.minutes))
    }

    @Test
    fun claimUpdateNotices_byEmailButOnlyAPhone_queuesNoEmail() = runBlocking {
        creamUsedBy("grace")
        devices.register("grace", "phone")

        val notices = devices.claimUpdateNotices("cream", byEmail = true)

        assertEquals(listOf("phone"), notices.single().tokens)
        assertNull(emails.claimDue(1.minutes))
    }

    @Test
    fun claimUpdateNotices_emailsNotSetUp_leavesOutPeopleWhoOnlyGetEmails() = runBlocking {
        creamUsedBy("grace")
        emails.turnOnRecipeUpdates("grace", "grace@example.com")

        val notices = devices.claimUpdateNotices("cream", byEmail = false)

        assertEquals(emptyList(), notices)
        assertNull(emails.claimDue(1.minutes))
    }

    @Test
    fun claimUpdateNotices_byEmailTwiceWithinAnHour_queuesOneEmail() = runBlocking {
        creamUsedBy("grace")
        emails.turnOnRecipeUpdates("grace", "grace@example.com")

        repeat(2) { devices.claimUpdateNotices("cream", byEmail = true) }

        val queued = List(2) { emails.claimDue(1.minutes) != null }
        assertEquals(listOf(true, false), queued)
    }

    // Recipes going away (RC-40).

    @Test
    fun claimRemovalAnnouncements_anothersRecipeUsesIt_tellsThemOnceByPhoneAndEmail() = runBlocking {
        creamUsedBy("grace", "linus", "ada")
        devices.register("grace", "phone")
        devices.register("ada", "adas-phone")
        emails.turnOnRecipeUpdates("linus", "linus@example.com")
        val date = assertIs<RemovalResult.Pending>(recipes.remove("cream")).removalDate

        val claimed = List(2) { devices.claimRemovalAnnouncements(byEmail = true) }

        val notices = listOf(
            UpdateNotice("grace", listOf(RecipeReference("tart-grace", "Tart")), listOf("phone")),
            UpdateNotice("linus", listOf(RecipeReference("tart-linus", "Tart")), emptyList()),
        )
        assertEquals(listOf(listOf(RemovalAnnouncement(RecipeReference("cream", "Pastry Cream"), date, notices)), emptyList()), claimed)
        val email = assertNotNull(emails.claimDue(1.minutes))
        assertEquals("linus@example.com", email.address)
        assertEquals(RecipeUpdateContent("Pastry Cream", listOf(RecipeReference("tart-linus", "Tart")), date), email.content)
        assertNull(emails.claimDue(1.minutes))
    }

    @Test
    fun claimRemovalAnnouncements_justToldAboutAnEdit_tellsThemAnyway() = runBlocking {
        creamUsedBy("grace")
        devices.register("grace", "phone")
        devices.claimUpdateNotices("cream")
        recipes.remove("cream")

        val claimed = devices.claimRemovalAnnouncements()

        assertEquals(listOf("grace"), claimed.single().notices.map { it.userId })
    }

    @Test
    fun claimRemovalAnnouncements_recipeUpdatesOff_tellsNobody() = runBlocking {
        creamUsedBy("grace")
        recipes.remove("cream")

        val claimed = devices.claimRemovalAnnouncements(byEmail = true)

        assertEquals(emptyList(), claimed.single().notices)
        assertNull(emails.claimDue(1.minutes))
    }
}
