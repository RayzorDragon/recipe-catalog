package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.IngredientUnit
import io.github.rayzordragon.recipecatalog.platform.NumberFormat
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/** The cooking fractions a quantity is rounded to, each shown as one character. */
enum class Fraction(val numerator: Int, val denominator: Int, val glyph: String) {
    ONE_EIGHTH(1, 8, "⅛"),
    ONE_QUARTER(1, 4, "¼"),
    ONE_THIRD(1, 3, "⅓"),
    THREE_EIGHTHS(3, 8, "⅜"),
    ONE_HALF(1, 2, "½"),
    FIVE_EIGHTHS(5, 8, "⅝"),
    TWO_THIRDS(2, 3, "⅔"),
    THREE_QUARTERS(3, 4, "¾"),
    SEVEN_EIGHTHS(7, 8, "⅞"),
    ;

    val value: Double get() = numerator.toDouble() / denominator
}

/** A quantity as it's shown: a whole number and a fraction, or a decimal when no fraction fits. */
sealed interface DisplayQuantity {
    /** [whole] is 0 only when there's a [fraction], as in "½". */
    data class Mixed(val whole: Int, val fraction: Fraction? = null) : DisplayQuantity

    /** [value] is already rounded to two decimals. */
    data class Decimal(val value: Double) : DisplayQuantity
}

/** How close a quantity must be to a [Fraction] to be shown as one: 0.33 reads as ⅓. */
private const val TOLERANCE = 0.01

/**
 * Splits [quantity] for display: 1.75 is 1 ¾, 2.0 is 2, 0.3 stays a decimal.
 * Amounts in a metric [unit] (an [IngredientUnit.code]) are always plain
 * numbers, as metric recipes write them: 1.25 kg, not 1 ¼ kg (RC-26).
 */
fun displayQuantity(quantity: Double, unit: String? = null): DisplayQuantity {
    if (isMetric(unit)) return DisplayQuantity.Decimal(roundToHundredths(quantity))
    val whole = floor(quantity).toInt()
    val rest = quantity - whole
    return when {
        rest < TOLERANCE && whole > 0 -> DisplayQuantity.Mixed(whole)
        rest > 1 - TOLERANCE -> DisplayQuantity.Mixed(whole + 1)
        else -> Fraction.entries.firstOrNull { abs(rest - it.value) < TOLERANCE }
            ?.let { DisplayQuantity.Mixed(whole, it) }
            ?: DisplayQuantity.Decimal(roundToHundredths(quantity))
    }
}

/**
 * The visible text: "1 ¾", "½", "2" or "0.3". Fractions look the same
 * everywhere; [numbers] writes the decimals as the phone does (RC-67).
 */
fun DisplayQuantity.text(numbers: NumberFormat): String = when (this) {
    is DisplayQuantity.Decimal -> numbers.format(value)
    is DisplayQuantity.Mixed -> when {
        fraction == null -> whole.toString()
        whole == 0 -> fraction.glyph
        else -> "$whole ${fraction.glyph}"
    }
}

/**
 * The count that picks a plural form for [quantity], since plural resources
 * take whole numbers only: a whole amount is itself, a part of one counts as 1
 * and anything between as 2. So "½ cup", "1 cup", "1 ¾ cups", and in Spanish
 * "½ taza", "1 ¾ tazas".
 */
fun pluralCount(quantity: Double, unit: String? = null): Int = when (val shown = displayQuantity(quantity, unit)) {
    is DisplayQuantity.Mixed -> when {
        shown.fraction == null -> shown.whole
        shown.whole == 0 -> 1
        else -> maxOf(shown.whole, 2)
    }
    is DisplayQuantity.Decimal -> when {
        shown.value <= 1 -> 1
        else -> maxOf(shown.value.toInt(), 2)
    }
}

private fun roundToHundredths(quantity: Double): Double = (quantity * 100).roundToLong() / 100.0

/** Whether [unit] (an [IngredientUnit.code]) is grams, kilograms, millilitres or litres. */
internal fun isMetric(unit: String?): Boolean = unit != null && IngredientUnit.fromCode(unit) in METRIC_UNITS

private val METRIC_UNITS = setOf(IngredientUnit.GRAM, IngredientUnit.KILOGRAM, IngredientUnit.MILLILITER, IngredientUnit.LITER)
