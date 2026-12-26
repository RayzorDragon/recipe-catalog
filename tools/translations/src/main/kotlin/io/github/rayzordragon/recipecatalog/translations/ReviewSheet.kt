package io.github.rayzordragon.recipecatalog.translations

/** What [ReviewSheet.import] did. [skipped] says, by id, why an answer wasn't used. */
data class ImportResult(
    val translations: Translations,
    val approved: Int,
    val corrected: Int,
    val skipped: Map<String, String>,
)

/** The spreadsheet a friend reviews: one row for each string that needs it. */
object ReviewSheet {

    const val NOTE = "Where it's used"
    const val ENGLISH = "English"
    const val TRANSLATION = "Translation now"
    const val SUGGESTION = "New suggestion (the English changed)"
    const val LOOKS_GOOD = "Looks good? (type yes)"
    const val BETTER = "Or type better wording"
    const val ID = "ID (please don't change)"

    private val COLUMNS = listOf(NOTE, ENGLISH, TRANSLATION, SUGGESTION, LOOKS_GOOD, BETTER, ID)
    private val YES = setOf("yes", "y", "x", "ok", "true", "si", "sí", "oo", "✓", "✔")

    /** The strings of [translations] nobody has reviewed for the English of today. */
    fun export(english: List<EnglishString>, translations: Translations): String {
        val synced = translations.syncedWith(english)
        val rows = english.mapNotNull { source ->
            val current = synced.strings[source.id]?.takeIf { it.status != ReviewStatus.REVIEWED } ?: return@mapNotNull null
            listOf(noteFor(source), source.text, current.text, current.suggestion?.text.orEmpty(), "", "", source.id)
        }
        return Csv.write(listOf(COLUMNS) + rows)
    }

    /**
     * Takes a friend's answers back in. Better wording replaces the
     * translation; "yes" approves it as it is; a row with neither still needs
     * review. An answer about a translation that has changed since the export
     * is skipped, so an old sheet can't undo a newer review.
     */
    fun import(csv: String, english: List<EnglishString>, translations: Translations, language: Language): ImportResult {
        val rows = Csv.read(csv)
        val header = rows.firstOrNull().orEmpty().map(String::trim)
        val missing = listOf(ENGLISH, TRANSLATION, LOOKS_GOOD, BETTER, ID).filter { it !in header }
        require(missing.isEmpty()) { "This isn't a review file: it has no column ${missing.joinToString { "\"$it\"" }}" }

        val sources = english.associateBy { it.id }
        var updated = translations.syncedWith(english)
        val skipped = linkedMapOf<String, String>()
        var approved = 0
        var corrected = 0
        for (row in rows.drop(1)) {
            fun cell(column: String) = row.getOrNull(header.indexOf(column)).orEmpty().trim()
            val id = cell(ID)
            val better = cell(BETTER)
            val looksGood = cell(LOOKS_GOOD).lowercase()
            if (better.isEmpty() && looksGood.isEmpty()) continue

            val source = sources[id]
            val current = updated.strings[id]
            // Already taken in, as when a friend sends the same sheet again with more rows done.
            if (current?.status == ReviewStatus.REVIEWED && current.text == better.ifEmpty { cell(TRANSLATION) }) continue
            val problem = when {
                source == null || current == null -> "the app no longer has this string"
                better.isEmpty() && looksGood !in YES -> "\"${cell(LOOKS_GOOD)}\" isn't yes, and there's no better wording"
                cell(ENGLISH) != source.text.trim() -> "the English changed after the file was exported"
                cell(TRANSLATION) != current.text.trim() -> "the translation changed after the file was exported"
                better.isEmpty() -> TranslationCheck.problem(source, current.text, language)
                else -> TranslationCheck.problem(source, better, language)
            }
            if (problem != null) {
                skipped[id] = problem
                continue
            }
            val text = better.ifEmpty { current!!.text }
            updated = Translations(updated.strings + (id to Translation(source!!.text, text, ReviewStatus.REVIEWED)))
            if (better.isEmpty()) approved++ else corrected++
        }
        return ImportResult(updated, approved, corrected, skipped)
    }

    private fun noteFor(source: EnglishString): String = when (source.quantity) {
        "one" -> "(Singular form) "
        "other" -> "(Plural form) "
        else -> ""
    } + source.note.orEmpty()
}
