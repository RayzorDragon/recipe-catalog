package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.pluralCount
import io.github.rayzordragon.recipecatalog.YieldParts
import kotlinx.serialization.Serializable

/**
 * A typed yield that has an amount and an item (RC-118): "1 pie" is 1 and
 * "pie". [isPlural] says which form of the item was typed: the one for more
 * than one, or the one for one or less.
 */
data class SplitYield(val amount: Double, val item: String) {
    val isPlural: Boolean get() = pluralCount(amount) != 1
}

/**
 * The amount and item in [text], or null when it can't be split and stays free
 * text: "one loaf", "2-3 dozen", "2 to 3 dozen", "1 1/2 loaves", or "1,000
 * cookies", whose comma may be a decimal or a thousands mark. The V27 migration
 * split the yields from before RC-118 the same way.
 */
fun splitYield(text: String): SplitYield? {
    val match = AMOUNT_AND_ITEM.matchEntire(text.trim()) ?: return null
    val amount = match.groupValues[1].replace(',', '.').toDouble()
    return if (amount > 0) SplitYield(amount, match.groupValues[2]) else null
}

private val AMOUNT_AND_ITEM =
    Regex("""(\d{1,9}(?:[.,]\d{1,2})?)\s+((?!(?:to|or|and)\s)[^\s\d½⅓⅔¼¾⅛⅜⅝⅞/.,–—-].*)""", RegexOption.IGNORE_CASE)

/**
 * The item's other form as the cook left it in the form: [text] is the plural
 * of [item], or its singular when [itemIsPlural]. It only counts while the
 * yield still names that item, so "pies" isn't kept when "1 pie" becomes "1
 * tart", but is when only the amount changes.
 */
@Serializable
data class OtherYieldForm(val item: String, val itemIsPlural: Boolean, val text: String) {
    fun fits(split: SplitYield): Boolean = item == split.item && itemIsPlural == split.isPlural
}

/** This yield with its item's other form, which may be blank. */
fun SplitYield.withOtherForm(other: String): YieldParts {
    val otherOrNull = other.trim().ifEmpty { null }
    return if (isPlural) YieldParts(amount, singular = otherOrNull, plural = item) else YieldParts(amount, singular = item, plural = otherOrNull)
}

/** The other form suggested for this yield's item in a recipe in [language]: empty unless that's English. */
fun SplitYield.suggestedOtherForm(language: String): String = when {
    !isEnglish(language) -> ""
    isPlural -> englishSingular(item)
    else -> englishPlural(item)
}
