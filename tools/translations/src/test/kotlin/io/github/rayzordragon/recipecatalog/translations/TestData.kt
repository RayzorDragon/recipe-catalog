package io.github.rayzordragon.recipecatalog.translations

internal fun english(name: String, text: String, quantity: String? = null, note: String? = "Where $name appears") =
    EnglishString("recipes", name, quantity, text, note)

internal fun translations(vararg strings: Pair<String, Translation>) = Translations(mapOf(*strings))

internal fun unreviewed(english: String, text: String) = Translation(english, text, ReviewStatus.NEEDS_REVIEW)

internal fun reviewed(english: String, text: String) = Translation(english, text, ReviewStatus.REVIEWED)

/** Answers each request with [answer] and remembers what it was asked. */
internal class FakeTranslator(
    private val answer: (attempt: Int, source: EnglishString) -> String? = { _, source -> "T:${source.text}" },
) : Translator {
    val requests = mutableListOf<List<EnglishString>>()
    val examples = mutableListOf<Map<String, String>>()

    override fun translate(strings: List<EnglishString>, language: Language, examples: Map<String, String>): Map<String, String> {
        requests += strings
        this.examples += examples
        return strings.mapNotNull { source -> answer(requests.size, source)?.let { source.id to it } }.toMap()
    }
}
