package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Fraction

/** "1.5", "1,5", ".5" or "2". */
private val DECIMAL = Regex("""\d+(?:[.,]\d+)?|[.,]\d+""")

/** "1 1/2", "1/2", "1½", "1 ½" or "½": an optional whole number, then a fraction. */
private val MIXED = Regex("""(?:(\d+)\s*)?(?:(\d+)/(\d+)|([${Fraction.entries.joinToString("") { it.glyph }}]))""")

/**
 * The amount typed in an ingredient's quantity field (RC-47): "1 1/2", "1.5"
 * and "1½" all give 1.5. A comma works as the decimal mark too ("1,5"), and so
 * does the fraction slash some keyboards type ("1⁄2"). [thousandsMark] is the
 * phone's, from `NumberFormat`: with a comma, "1,000" is one thousand (RC-123).
 * Null when [text] isn't an amount, or isn't more than 0.
 */
fun parseQuantity(text: String, thousandsMark: Char?): Double? {
    val typed = text.trim().replace('\u2044', '/')
    val value = when {
        typed.all { it in '0'..'9' || it == ',' || it == '.' } -> parseDecimal(typed, thousandsMark)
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

/**
 * A number without a fraction. After the [thousandsMark], three digits are
 * thousands ("1,000") and one or two are decimals ("1,5"); anything else, like
 * "1,00,0", is a mistake. A number that starts with 0 has no thousands, so
 * "0,125" is a decimal. Where thousands are separated by something other than
 * a comma or point, both are only decimal marks.
 */
private fun parseDecimal(typed: String, thousandsMark: Char?): Double? {
    if ((thousandsMark == ',' || thousandsMark == '.') && thousandsMark in typed) {
        val mark = "[$thousandsMark]"
        val decimalMark = if (thousandsMark == ',') "[.]" else "[,]"
        if (Regex("""[1-9]\d{0,2}(?:$mark\d{3})+(?:$decimalMark\d+)?""").matches(typed)) {
            return typed.replace(thousandsMark.toString(), "").replace(',', '.').toDouble()
        }
        if (!Regex("""\d+$mark\d{1,2}|0*$mark\d+""").matches(typed)) return null
    }
    return if (DECIMAL.matches(typed)) typed.replace(',', '.').toDouble() else null
}
