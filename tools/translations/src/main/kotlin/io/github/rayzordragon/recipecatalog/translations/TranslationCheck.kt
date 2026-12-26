package io.github.rayzordragon.recipecatalog.translations

/** Finds translations that would show wrongly in the app, whoever wrote them. */
object TranslationCheck {

    private val PLACEHOLDER = Regex("""%\d+\$[a-zA-Z]""")

    /** What's wrong with [text] as a translation of [source], in words a reviewer understands; null if nothing. */
    fun problem(source: EnglishString, text: String, language: Language): String? {
        val expected = placeholders(source.text)
        val actual = placeholders(text)
        // "one recipe" may leave the number out, but only where that form is never used for another number.
        val mayOmit = source.quantity == "one" && language.oneMeansExactlyOne
        return when {
            text.isBlank() -> "it's empty"
            (actual - expected).isNotEmpty() -> "it has ${(actual - expected).joinToString()}, which the English doesn't"
            (expected - actual).isNotEmpty() && !mayOmit -> "it's missing ${(expected - actual).joinToString()}"
            '%' in PLACEHOLDER.replace(text, "").replace("%%", "") -> "it has a % that isn't part of a placeholder like %1\$s"
            '\\' in text -> "it has a backslash, which would show in the app"
            '\n' in text && '\n' !in source.text -> "it has a line break, which the English doesn't"
            else -> null
        }
    }

    private fun placeholders(text: String): Set<String> = PLACEHOLDER.findAll(text).map { it.value }.toSet()
}
