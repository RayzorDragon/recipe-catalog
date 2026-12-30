package io.github.rayzordragon.recipecatalog.recipes

/**
 * Simple English rules for a yield's other form (RC-118). They only make a
 * suggestion, which the cook sees and can change, so they needn't cover every
 * word. In "loaf of bread" it's the loaf that changes.
 */

/** "pie" is "pies", "batch" is "batches", "loaf of bread" is "loaves of bread". Empty when there's nothing to suggest. */
fun englishPlural(item: String): String = item.changeNoun { word ->
    val lower = word.lowercase()
    when {
        lower in UNCHANGED -> word
        lower.endsWith("loaf") || lower.endsWith("half") -> word.dropLast(1) + "ves"
        SIBILANT_ENDINGS.any(lower::endsWith) -> word + "es"
        lower.endsWith("y") && lower.length > 1 && lower[lower.length - 2] !in VOWELS -> word.dropLast(1) + "ies"
        else -> word + "s"
    }
}

/** "cookies" is "cookie", "batches" is "batch", "loaves of bread" is "loaf of bread". Empty when there's nothing to suggest. */
fun englishSingular(item: String): String = item.changeNoun { word ->
    val lower = word.lowercase()
    when {
        lower in UNCHANGED -> word
        lower.endsWith("loaves") || lower.endsWith("halves") -> word.dropLast(3) + "f"
        IE_WORDS.any(lower::endsWith) || CHE_WORDS.any(lower::endsWith) -> word.dropLast(1)
        lower.endsWith("ies") -> word.dropLast(3) + "y"
        ES_ENDINGS.any(lower::endsWith) -> word.dropLast(2)
        lower.endsWith("s") && !lower.endsWith("ss") -> word.dropLast(1)
        else -> ""
    }
}

/** The item with its noun changed: the word before "of", or the last one. Empty if that isn't a word or [change] has nothing. */
private fun String.changeNoun(change: (String) -> String): String {
    val end = indexOf(" of ").takeIf { it > 0 } ?: length
    val start = lastIndexOf(' ', end - 1) + 1
    val noun = substring(start, end)
    if (noun.isEmpty() || !noun.last().isLetter()) return ""
    val changed = change(noun)
    return if (changed.isEmpty()) "" else replaceRange(start, end, changed)
}

private const val VOWELS = "aeiou"
private val SIBILANT_ENDINGS = listOf("s", "x", "z", "ch", "sh")

/** How plurals end that lose "es", not only "s". */
private val ES_ENDINGS = listOf("xes", "ches", "shes", "sses", "zzes")

/** Words that are the same for one and for more, or that people write so after a number. */
private val UNCHANGED = setOf("dozen", "g", "kg", "ml", "cl", "dl", "l", "oz", "lb", "tsp", "tbsp")

/** Plurals in "ies" whose singular ends in "ie", not "y". */
private val IE_WORDS = listOf("pies", "cookies", "brownies", "blondies", "smoothies", "veggies")

/** Plurals in "ches" whose singular ends in "che", not "ch". */
private val CHE_WORDS = listOf("quiches", "brioches", "ceviches")
