package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.data.FakeEmailRepository
import io.github.rayzordragon.recipecatalog.data.QueuedEmail
import io.github.rayzordragon.recipecatalog.data.RecipeUpdateContent
import kotlinx.coroutines.runBlocking
import java.util.UUID
import kotlin.test.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

class EmailOutboxTest {

    private val emails = FakeEmailRepository()
    private val sender = FakeEmailSender()
    private val outbox = EmailOutbox(emails, EmailConfig(sender, "https://api.example.com/"))
    private val tart = RecipeReference("tart", "Fruit Tart")

    private fun queued(attempts: Int = 1, title: String = "Pastry Cream", usedBy: List<RecipeReference> = listOf(tart)) =
        QueuedEmail(UUID.randomUUID(), "grace@example.com", "secret", RecipeUpdateContent(title, usedBy), attempts)

    @Test
    fun sendDue_severalWaiting_sendsEachUnderItsOwnKey() = runBlocking {
        val waiting = listOf(queued(), queued())
        emails.due += waiting

        outbox.sendDue()

        assertEquals(waiting.map { "${it.id}" }, sender.sent.map { (key, _) -> key })
        assertEquals(waiting.associate { it.id to "sent" }, emails.outcomes)
    }

    @Test
    fun sendDue_providerDown_waitsLongerAfterEachTryThenGivesUp() = runBlocking {
        val tries = (1..RETRY_DELAYS.size + 1).map { queued(attempts = it) }
        emails.due += tries
        sender.result = EmailResult.Failed

        outbox.sendDue()

        assertEquals(RETRY_DELAYS.map { "$it" } + "failed", emails.outcomes.values.toList())
        assertEquals(RETRY_DELAYS.sorted(), RETRY_DELAYS)
        assertTrue(RETRY_DELAYS.reduce(Duration::plus) < 24.hours)
    }

    @Test
    fun sendDue_emailRejected_givesUpAtOnce() = runBlocking {
        val email = queued()
        emails.due += email
        sender.result = EmailResult.Rejected

        outbox.sendDue()

        assertEquals(mapOf(email.id to "failed"), emails.outcomes)
    }

    @Test
    fun sendDue_oneRecipeUsesIt_namesBothAndLinksToUnsubscribe() = runBlocking {
        emails.due += queued()

        outbox.sendDue()

        val email = sender.sent.single().second
        val link = "https://api.example.com/unsubscribe/recipe-updates?token=secret"
        assertEquals("grace@example.com", email.to)
        assertEquals("Pastry Cream was updated", email.subject)
        assertContains(email.text, "Someone edited Pastry Cream. Your recipe Fruit Tart uses it.")
        assertEquals(link, email.unsubscribeUrl)
        assertContains(email.text, "Unsubscribe: $link")
        assertContains(email.html, "<a href=\"$link\">Unsubscribe</a>")
    }

    @Test
    fun sendDue_severalRecipesUseIt_listsThem() = runBlocking {
        emails.due += queued(usedBy = listOf(RecipeReference("pie", "Pie"), tart))

        outbox.sendDue()

        val email = sender.sent.single().second
        assertContains(email.text, "2 of your recipes use it:\n- Pie\n- Fruit Tart\n")
        assertContains(email.html, "<ul><li>Pie</li><li>Fruit Tart</li></ul>")
    }

    @Test
    fun sendDue_recipeGoingAway_saysUntilWhenAndWhatToDo() = runBlocking {
        val content = RecipeUpdateContent("Pastry Cream", listOf(tart), removalDate = "2027-01-31")
        emails.due += queued().copy(content = content)

        outbox.sendDue()

        val email = sender.sent.single().second
        assertEquals("Pastry Cream is being removed", email.subject)
        assertContains(email.text, "It's unavailable after January 31, 2027. Your recipe Fruit Tart uses it.")
        assertContains(email.text, "before then to save a copy")
        assertContains(email.text, "Unsubscribe: ")
    }

    @Test
    fun sendDue_titleWithHtmlAndLineBreaks_isShownAsPlainText() = runBlocking {
        emails.due += queued(title = "<b>Cream</b>\r\nBcc: all@example.com")

        outbox.sendDue()

        val email = sender.sent.single().second
        assertEquals("<b>Cream</b> Bcc: all@example.com was updated", email.subject)
        assertContains(email.html, "Someone edited &lt;b&gt;Cream&lt;/b&gt; Bcc: all@example.com.")
    }

    @Test
    fun fromEnvironment_somethingMissingOrWrong_isOff() {
        val complete = mapOf("RESEND_API_KEY" to "key", "EMAIL_FROM" to "a@example.com", "PUBLIC_URL" to "https://api.example.com")
        val environments = complete.keys.map { complete - it } + listOf(complete + ("RESEND_API_KEY" to " "), complete + ("PUBLIC_URL" to "api.example.com"))

        val configs = environments.map { EmailConfig.fromEnvironment(it::get) }

        assertEquals(List(5) { null }, configs)
        assertNotNull(EmailConfig.fromEnvironment(complete::get))
    }
}
