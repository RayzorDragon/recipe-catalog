package io.github.rayzordragon.recipecatalog.translations

/** How far a language's review is. */
data class ReviewProgress(val language: Language, val total: Int, val reviewed: Int, val needsReview: Int, val inApp: Boolean) {
    val missing: Int get() = total - reviewed - needsReview

    companion object {
        fun of(english: List<EnglishString>, translations: Translations, language: Language, inApp: Boolean): ReviewProgress {
            // Synced first, so English changed without a new draft counts as unreviewed too.
            val statuses = translations.syncedWith(english).strings.values.map { it.status }
            val reviewed = statuses.count { it == ReviewStatus.REVIEWED }
            return ReviewProgress(language, english.size, reviewed, statuses.size - reviewed, inApp)
        }
    }
}

/** What CI shows about reviews. It informs and never fails a build: unreviewed strings still ship. */
object ReviewReport {

    fun markdown(progress: List<ReviewProgress>): String = buildString {
        appendLine("## Translation review")
        appendLine()
        appendLine("| Language | Needs review | Reviewed | Not translated | In the app |")
        appendLine("| --- | --- | --- | --- | --- |")
        progress.forEach {
            appendLine("| ${it.language.displayName} | ${it.needsReview} | ${it.reviewed} of ${it.total} | ${it.missing} | ${if (it.inApp) "yes" else "not yet"} |")
        }
    }

    /** A GitHub notice for each language with strings left to review. */
    fun annotations(progress: List<ReviewProgress>): String =
        progress.filter { it.needsReview > 0 }.joinToString("") {
            "::notice title=Translations to review::${it.language.displayName}: ${it.needsReview} of ${it.total} strings are unreviewed\n"
        }
}
