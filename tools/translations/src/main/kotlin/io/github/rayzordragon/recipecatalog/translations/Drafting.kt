package io.github.rayzordragon.recipecatalog.translations

/** Result of [Drafting.draft]: the updated translations and what couldn't be drafted, by id, with the reason. */
data class DraftResult(val translations: Translations, val drafted: Int, val failed: Map<String, String>)

class Drafting(private val translator: Translator, private val batchSize: Int = 130) {

    /**
     * Drafts every string that is new or whose English changed. Reviewed
     * wording is never replaced. [onProgress] gets the translations after each
     * batch, so a run that stops halfway loses little.
     */
    fun draft(
        english: List<EnglishString>,
        existing: Translations,
        language: Language,
        onProgress: (Translations) -> Unit = {},
    ): DraftResult {
        var translations = existing.syncedWith(english)
        val todo = translations.toDraft(english)
        onProgress(translations)
        var failed = emptyMap<String, String>()

        fun run(strings: List<EnglishString>) {
            for (batch in batches(strings)) {
                val answers = translator.translate(batch, language, examples(english, translations))
                for (source in batch) {
                    val text = answers[source.id]?.trim()
                    val problem = if (text == null) "no translation came back" else TranslationCheck.problem(source, text, language)
                    if (problem == null) {
                        translations = translations.withDraft(source, text!!)
                        failed = failed - source.id
                    } else {
                        failed = failed + (source.id to problem)
                    }
                }
                onProgress(translations)
            }
        }

        run(todo)
        // One more try for the ones that came back missing or broken.
        if (failed.isNotEmpty()) run(todo.filter { it.id in failed })
        return DraftResult(translations, todo.size - failed.size, failed)
    }

    /** Splits [strings] into batches, keeping a plural's forms together so they are worded alike. */
    private fun batches(strings: List<EnglishString>): List<List<EnglishString>> =
        strings.groupBy { it.module to it.name }.values
            .fold(mutableListOf<MutableList<EnglishString>>()) { batches, forms ->
                if (batches.isEmpty() || batches.last().size + forms.size > batchSize) batches += mutableListOf<EnglishString>()
                batches.apply { last() += forms }
            }

    /** Current wording for the English of today, a person's choice winning where the same English was translated twice. */
    private fun examples(english: List<EnglishString>, translations: Translations): Map<String, String> =
        english.mapNotNull { source -> translations.strings[source.id]?.takeIf { it.english == source.text } }
            .sortedBy { it.status == ReviewStatus.REVIEWED }
            .associate { it.english to it.text }
}
