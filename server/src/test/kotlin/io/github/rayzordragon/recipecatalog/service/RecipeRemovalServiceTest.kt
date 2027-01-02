package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeImageStore
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.ProcessedPhoto
import io.github.rayzordragon.recipecatalog.data.RemovalAnnouncement
import io.github.rayzordragon.recipecatalog.data.RemovalResult
import io.github.rayzordragon.recipecatalog.data.UpdateNotice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class RecipeRemovalServiceTest {

    private val recipes = FakeRecipeRepository()
    private val images = FakeImageStore()
    private val devices = FakeDeviceRepository()
    private val push = FakePushSender()

    private fun CoroutineScope.service() = RecipeRemovalService(recipes, images, RecipeUpdateNotifier(devices, push, emails = null, scope = this))

    /** Runs [block] and waits for the notifications it sends. */
    private suspend fun <T> withService(block: suspend (RecipeRemovalService) -> T): T = coroutineScope { block(service()) }

    /** Ada's cream, in version 2, with a photo; Grace's [users] use it. */
    private suspend fun creamUsedBy(vararg users: Recipe) {
        recipes.save(Recipe("cream", "Pastry Cream", steps = listOf("Whisk by hand.")), ownerId = "ada")
        recipes.save(Recipe("cream", "Pastry Cream", steps = listOf("Whisk.")), ownerId = "ada")
        recipes.addImage("cream", RecipeImage("photo"))
        images.save("photo", ProcessedPhoto(ByteArray(1), ByteArray(1)))
        users.forEach { recipes.save(it, ownerId = "grace") }
    }

    private fun using(id: String, version: Int? = null) =
        Recipe(id, id, ingredients = listOf(Ingredient("fruit"), Ingredient("cream", note = "cold", recipeId = "cream", recipeVersion = version)), steps = listOf("Fill."))

    @Test
    fun remove_nobodyElseLinksToIt_deletesItsPhotoFiles() = runBlocking {
        creamUsedBy()

        val result = withService { it.remove("cream") }

        assertEquals(RemovalResult.Deleted(listOf("photo")), result)
        assertEquals(emptySet(), images.photos.keys)
        assertEquals(emptyList(), push.sent)
    }

    @Test
    fun remove_someoneElseLinksToIt_keepsItAndTellsThem() = runBlocking {
        creamUsedBy(using("tart"))
        val notice = UpdateNotice("grace", listOf(RecipeReference("tart", "tart")), listOf("phone"))
        devices.removals += RemovalAnnouncement(RecipeReference("cream", "Pastry Cream"), "2027-01-31", listOf(notice))

        val result = withService { it.remove("cream") }

        assertEquals(RemovalResult.Pending("2027-01-31"), result)
        assertEquals(setOf("photo"), images.photos.keys)
        assertEquals(listOf("phone"), push.sent.map { (token, _) -> token })
    }

    @Test
    fun cleanUp_twice_deletesOnceWithThePhotos() = runBlocking {
        creamUsedBy(using("tart"))
        recipes.remove("cream")
        recipes.due += "cream"

        withService { service -> repeat(2) { service.cleanUp() } }

        assertNull(recipes.byId("cream"))
        assertEquals(emptySet(), images.photos.keys)
        assertEquals(listOf("tart"), recipes.all().map { it.id })
    }

    @Test
    fun cleanUp_oneRecipeFails_deletesTheOthers() = runBlocking {
        creamUsedBy(using("tart"))
        recipes.undeletable += "broken"
        recipes.due += listOf("broken", "cream")

        withService { it.cleanUp() }

        assertNull(recipes.byId("cream"))
        assertEquals(listOf("broken"), recipes.due)
    }

    @Test
    fun saveLinkedCopy_recipeGoingAway_linksToTheUsersOwnCopy() = runBlocking {
        creamUsedBy(using("tart"))
        recipes.remove("cream")

        val result = withService { it.saveLinkedCopy("tart", "cream", "grace") }

        val done = assertIs<LinkedCopyResult.Done>(result)
        assertTrue(done.changed)
        val line = done.recipe.ingredients.last()
        val copyId = assertNotNull(line.recipeId)
        assertEquals(Ingredient("cream", note = "cold", recipeId = copyId), line)
        val copy = recipes.byId(copyId)!!
        assertEquals("cream", copy.adaptedFrom?.recipeId)
        assertEquals("grace", recipes.ownership(copyId)?.ownerId)
        assertEquals(emptyList(), recipes.removalNotices("grace"))
    }

    @Test
    fun saveLinkedCopy_secondRecipeUsesItToo_linksToTheSameCopy() = runBlocking {
        creamUsedBy(using("tart"), using("pie"))
        recipes.remove("cream")

        val copies = withService { service ->
            listOf("tart", "pie").map { assertIs<LinkedCopyResult.Done>(service.saveLinkedCopy(it, "cream", "grace")).recipe.ingredients.last().recipeId }
        }

        assertEquals(1, copies.distinct().size)
        assertNotEquals("cream", copies.first())
    }

    @Test
    fun saveLinkedCopy_linkStaysOnAnOlderVersion_copiesThatVersion() = runBlocking {
        creamUsedBy(using("tart", version = 1))
        recipes.remove("cream")

        val result = withService { it.saveLinkedCopy("tart", "cream", "grace") }

        val line = assertIs<LinkedCopyResult.Done>(result).recipe.ingredients.last()
        assertNull(line.recipeVersion)
        assertEquals(listOf("Whisk by hand."), recipes.byId(line.recipeId!!)?.steps)
    }

    @Test
    fun saveLinkedCopy_again_changesNothing() = runBlocking {
        creamUsedBy(using("tart"))
        recipes.remove("cream")
        val first = withService { it.saveLinkedCopy("tart", "cream", "grace") }

        val second = withService { it.saveLinkedCopy("tart", "cream", "grace") }

        assertEquals(LinkedCopyResult.Done(assertIs<LinkedCopyResult.Done>(first).recipe, changed = false), second)
        assertEquals(3, recipes.all(viewerId = "ada").size)
    }

    @Test
    fun saveLinkedCopy_recipeStaysAfterAll_keepsTheLink() = runBlocking {
        creamUsedBy(using("tart"))

        val result = withService { it.saveLinkedCopy("tart", "cream", "grace") }

        assertEquals("cream", assertIs<LinkedCopyResult.Done>(result).recipe.ingredients.last().recipeId)
        assertEquals(2, recipes.all().size)
    }

    @Test
    fun saveLinkedCopy_copyWasEditedToUseTheRecipe_refusesTheLoop() = runBlocking {
        creamUsedBy(using("tart"), using("pie"))
        recipes.remove("cream")
        val copyId = withService { assertIs<LinkedCopyResult.Done>(it.saveLinkedCopy("tart", "cream", "grace")).recipe.ingredients.last().recipeId!! }
        recipes.update(recipes.byId(copyId)!!.copy(ingredients = listOf(Ingredient("pie", recipeId = "pie"))))

        val result = withService { it.saveLinkedCopy("pie", "cream", "grace") }

        assertEquals(listOf("LINK_LOOP"), assertIs<LinkedCopyResult.Invalid>(result).errors.map { it.code })
        assertEquals("cream", recipes.byId("pie")?.ingredients?.last()?.recipeId)
    }
}
