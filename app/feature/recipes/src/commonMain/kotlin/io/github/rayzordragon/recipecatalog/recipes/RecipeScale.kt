package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.displayQuantity
import io.github.rayzordragon.recipecatalog.pluralCount
import io.github.rayzordragon.recipecatalog.IngredientUnit
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.platform.NumberFormat
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * A batch size the recipe detail screen can show a recipe at (RC-26). [ONE]
 * is the recipe as written. Scaling only changes what's shown, never the
 * stored recipe.
 */
enum class RecipeScale(val factor: Double) {
    HALF(0.5),
    ONE(1.0),
    DOUBLE(2.0),
    TRIPLE(3.0),
}

/**
 * [quantity] of [unit] (an [IngredientUnit.code], or null for a count) at
 * [scale], rounded to what a cook measures: grams and millilitres to whole
 * numbers, kilograms and litres to hundredths, everything else to the nearest
 * eighth or third. A scaled amount is never rounded down to 0. At
 * [RecipeScale.ONE] the quantity is returned as written.
 */
fun scaleQuantity(quantity: Double, unit: String?, scale: RecipeScale): Double {
    if (scale == RecipeScale.ONE) return quantity
    val scaled = quantity * scale.factor
    return when (unit?.let(IngredientUnit::fromCode)) {
        IngredientUnit.GRAM, IngredientUnit.MILLILITER -> roundToStep(scaled, 1.0)
        IngredientUnit.KILOGRAM, IngredientUnit.LITER -> roundToStep(scaled, 0.01)
        else -> roundToCookingFraction(scaled)
    }
}

/**
 * What [recipe] makes at [scale]. With an amount and an item (RC-118) the item
 * takes the form that fits: "1 pie" at double is "2 pies", at half "½ pie". If
 * that form is missing, the other one is shown. A yield that's only text has
 * its number scaled ([scaleYieldText]). At [RecipeScale.ONE] it's the text as
 * written.
 */
fun scaleYield(recipe: Recipe, scale: RecipeScale, numbers: NumberFormat): String? {
    val parts = recipe.yieldParts
    if (parts == null || scale == RecipeScale.ONE) return scaleYieldText(recipe.yieldLabel, scale, numbers)
    val scaled = roundToCookingFraction(parts.amount * scale.factor)
    val item = if (pluralCount(scaled) == 1) parts.singular ?: parts.plural else parts.plural ?: parts.singular
    return listOfNotNull(displayQuantity(scaled).text(numbers), item).joinToString(" ")
}

/**
 * [yieldLabel] at [scale], with its leading number scaled: "24 cookies" at
 * double is "48 cookies", "1 pie" at half is "½ pie". The rest is free text,
 * so it isn't changed ("2 loaf"). Null when there's no label, or when the
 * recipe is scaled and the label doesn't start with a number ("2-3 dozen",
 * "one loaf") or starts with one that may have a thousands mark ("1,000
 * cookies"), so the screen never shows a yield that's wrong.
 */
fun scaleYieldText(yieldLabel: String?, scale: RecipeScale, numbers: NumberFormat): String? {
    val label = yieldLabel?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (scale == RecipeScale.ONE) return label
    val match = LEADING_NUMBER.matchEntire(label) ?: return null
    val scaled = roundToCookingFraction(match.groupValues[1].replace(',', '.').toDouble() * scale.factor)
    return displayQuantity(scaled).text(numbers) + match.groupValues[2]
}

/** A whole number or one with one or two decimals ("1.5", "1,5"), then either nothing or a space and text that isn't a range ("2-3"). */
private val LEADING_NUMBER = Regex("""(\d+(?:[.,]\d{1,2})?)(\s+\S.*)?""")

private fun roundToStep(value: Double, step: Double): Double {
    val steps = (value / step).roundToLong()
    return if (steps == 0L) step else steps * step
}

/** The nearest multiple of ⅛ or ⅓, whichever is closer; at least ⅛. */
private fun roundToCookingFraction(value: Double): Double {
    val eighths = (value * 8).roundToLong() / 8.0
    val thirds = (value * 3).roundToLong() / 3.0
    val nearest = if (abs(value - thirds) < abs(value - eighths)) thirds else eighths
    return if (nearest == 0.0) 1 / 8.0 else nearest
}
