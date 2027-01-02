package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.data.QueuedEmail
import io.github.rayzordragon.recipecatalog.englishDate
import io.ktor.util.escapeHTML

/** [queued] as the email that's sent. In English until RC-69 writes it in the user's language. */
internal fun recipeUpdateEmail(queued: QueuedEmail, unsubscribeUrl: String): Email {
    // Titles are other people's text: on one line, and escaped in the HTML.
    val title = queued.content.title.onOneLine()
    val usedBy = queued.content.usedBy.map { it.title.onOneLine() }
    val removedAfter = queued.content.removalDate?.let(::englishDate)
    val changed = if (removedAfter == null) "Someone edited $title." else "$title is being removed by its cook. It's unavailable after $removedAfter."
    val uses = if (usedBy.size == 1) "Your recipe ${usedBy.single()} uses it." else "${usedBy.size} of your recipes use it:"
    val listed = if (usedBy.size == 1) emptyList() else usedBy
    val open = if (removedAfter == null) {
        "Open Recipe Catalog to see what it says now."
    } else {
        "Open Recipe Catalog before then to save a copy. Otherwise the ingredient stays in your recipe without its link."
    }
    val why = "You get this email because you turned on recipe updates by email in Recipe Catalog."
    return Email(
        to = queued.address,
        subject = if (removedAfter == null) "$title was updated" else "$title is being removed",
        text = buildString {
            appendLine("$changed $uses")
            listed.forEach { appendLine("- $it") }
            appendLine().appendLine(open)
            appendLine().appendLine("--").appendLine(why)
            appendLine("Unsubscribe: $unsubscribeUrl")
        },
        html = buildString {
            append("<!DOCTYPE html><html lang=\"en\"><body>")
            append("<p>${"$changed $uses".escapeHTML()}</p>")
            if (listed.isNotEmpty()) append(listed.joinToString("", "<ul>", "</ul>") { "<li>${it.escapeHTML()}</li>" })
            append("<p>$open</p><hr>")
            append("<p><small>$why <a href=\"${unsubscribeUrl.escapeHTML()}\">Unsubscribe</a></small></p>")
            append("</body></html>")
        },
        unsubscribeUrl = unsubscribeUrl,
    )
}

private fun String.onOneLine() = replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim()
