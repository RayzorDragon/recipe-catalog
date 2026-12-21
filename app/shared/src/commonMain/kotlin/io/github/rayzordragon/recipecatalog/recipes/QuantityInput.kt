package io.github.rayzordragon.recipecatalog.recipes

/** "1.5", "1,5", ".5" or "2". */
private val DECIMAL = Regex("""\d+(?:[.,]\d+)?|[.,]\d+""")

/** "1 1/2", "1/2", "1½", "1 ½" or "½": an optional whole number, then a fraction. */
private val MIXED = Regex("""(?:(\d+)\s*)?(?:(\d+)/(\d+)|([${Fraction.entries.joinToString("") { it.glyph }}]))""")

/**
 * The amount typed in an ingredient's quantity field (RC-47): "1 1/2", "1.5"
 * and "½" all give 1.5. A comma works as the decimal mark too ("1,5"), and so
 * does the fraction slash some keyboards type ("1⁄2"). Null when [text] isn't
 * an amount, or isn't more than 0.
 */
fun parseQuantity(text: String): Double? {
    val typed = text.trim().replace('\u2044', '/')
    val value = when {
        DECIMAL.matches(typed) -> typed.replace(',', '.').toDouble()
        else -> MIXED.matchEntire(typed)?.let { match ->
            val (whole, numerator, denominator, glyph) = match.destructured
            val fraction = if (glyph.isNotEmpty()) {
                Fraction.entries.first { it.glyph == glyph }.value
            } else {
                val bottom = denominator.toDouble()
                if (bottom == 0.0) return null
                numerator.toDouble() / bottom
            }
            (whole.toDoubleOrNull() ?: 0.0) + fraction
        }
    }
    return value?.takeIf { it > 0 }
}
