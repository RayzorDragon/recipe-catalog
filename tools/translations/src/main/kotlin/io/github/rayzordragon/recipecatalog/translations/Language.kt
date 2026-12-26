package io.github.rayzordragon.recipecatalog.translations

/** A language the app is translated into. */
enum class Language(
    /** BCP 47 tag: names the `translations/<tag>.json` file and the resource folder. */
    val tag: String,
    val displayName: String,
    /**
     * Whether the plural form `one` is used for 1 only. Filipino uses it for
     * most numbers (1, 2, 3, 5, 7, …), so its text must always show the number.
     */
    val oneMeansExactlyOne: Boolean,
    /** What the translator is told about this language. */
    val guidance: String,
) {
    SPANISH(
        tag = "es",
        displayName = "Spanish",
        oneMeansExactlyOne = true,
        guidance = """
            Write neutral Latin American Spanish that reads naturally in Puerto Rico. Avoid words used only in Spain.
            Address the user as "tú", never "usted" or "vosotros".
            Use sentence case for titles and buttons, and open questions and exclamations with ¿ and ¡.
            Use the cooking words a home cook in Puerto Rico would use, such as "taza", "cucharada" and "cucharadita".
            A string ending in #one is used for exactly 1, and #other for every other amount.
        """.trimIndent(),
    ),
    FILIPINO(
        tag = "fil",
        displayName = "Filipino",
        oneMeansExactlyOne = false,
        guidance = """
            Write everyday Filipino (Tagalog-based), as in popular apps in the Philippines, not formal or archaic Filipino.
            Keep English words that Filipinos normally use in apps and cooking, such as "Settings", "Account", "Sign in", "recipe" and "cup", when a Filipino word would sound stiff.
            Be friendly and polite without using "po".
            A string ending in #one is used for most numbers in Filipino (1, 2, 3, 5, 7, 8, 10 and so on), and #other for the rest (4, 6, 9 and so on). Never word #one as if it meant only 1: it usually reads the same as #other.
        """.trimIndent(),
    ),
    ;

    /** The Compose resource folder: `values-es`, or `values-pt-rBR` for a tag with a region. */
    val resourceFolder: String get() = "values-" + tag.replace("-", "-r")

    companion object {
        fun fromTag(tag: String): Language? = entries.find { it.tag == tag }
    }
}
