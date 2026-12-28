package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeEmailRepository
import io.github.rayzordragon.recipecatalog.data.UpdateNotice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class RecipeUpdateNotifierTest {

    private val devices = FakeDeviceRepository()
    private val push = FakePushSender()
    private val tart = RecipeReference("tart", "Fruit Tart")

    private fun CoroutineScope.edited(sender: PushSender? = push, emails: EmailOutbox? = null) =
        RecipeUpdateNotifier(devices, sender, emails, scope = this).recipeEdited("cream", "Pastry Cream")

    @Test
    fun recipeEdited_oneRecipeUsesIt_sendsAMessageThatOpensIt() = runBlocking {
        devices.notices["cream"] = listOf(UpdateNotice("grace", listOf(tart), listOf("phone", "tablet")))

        edited()?.join()

        val message = PushMessage("Pastry Cream was updated", "Your recipe Fruit Tart uses it.", recipeId = "tart")
        assertEquals(listOf("phone" to message, "tablet" to message), push.sent)
    }

    @Test
    fun recipeEdited_severalRecipesUseIt_sendsAMessageThatOpensTheEditedOne() = runBlocking {
        devices.notices["cream"] = listOf(UpdateNotice("grace", listOf(tart, RecipeReference("pie", "Pie")), listOf("phone")))

        edited()?.join()

        val message = PushMessage("Pastry Cream was updated", "2 of your recipes use it.", recipeId = "cream")
        assertEquals(listOf("phone" to message), push.sent)
    }

    @Test
    fun recipeEdited_tokenGone_unregistersOnlyThatPhone() = runBlocking {
        listOf("old", "busy").forEach { devices.register("grace", it) }
        devices.notices["cream"] = listOf(UpdateNotice("grace", listOf(tart), listOf("old", "busy")))
        push.results = mapOf("old" to PushResult.TokenGone, "busy" to PushResult.Failed)

        edited()?.join()

        assertEquals(setOf("busy"), devices.owners.keys)
    }

    @Test
    fun recipeEdited_notSetUp_claimsNothing() = runBlocking {
        val notices = listOf(UpdateNotice("grace", listOf(tart), listOf("phone")))
        devices.notices["cream"] = notices

        val job = edited(sender = null)

        assertNull(job)
        assertEquals(notices, devices.notices["cream"])
    }

    @Test
    fun recipeEdited_onlyEmailsSetUp_claimsAndSendsNoPush() = runBlocking {
        devices.notices["cream"] = listOf(UpdateNotice("grace", listOf(tart), listOf("phone")))
        val outbox = EmailOutbox(FakeEmailRepository(), EmailConfig(FakeEmailSender(), "https://api.example.com"))

        edited(sender = null, emails = outbox)?.join()

        assertEquals(emptyMap(), devices.notices)
        assertEquals(emptyList(), push.sent)
    }
}
