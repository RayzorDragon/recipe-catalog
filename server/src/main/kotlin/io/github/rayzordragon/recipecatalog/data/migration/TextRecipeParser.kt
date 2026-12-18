package io.github.rayzordragon.recipecatalog.data.migration

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.IngredientUnit

/** What [parseTextRecipe] finds in an MVP recipe's free-form text (RC-23). */
internal data class ParsedTextRecipe(
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val servings: Int? = null,
    val totalMinutes: Int? = null,
    /** Lines that were neither an ingredient, a step, servings nor a time. */
    val notes: String? = null,
)

/**
 * Splits an MVP recipe's text into structured parts. The text looks like:
 *
 * ```
 * Serves 4. Takes about 25 minutes.
 *
 * Ingredients:
 * - 2 cups all-purpose flour
 * - 3 tbsp melted butter, plus more for the pan
 *
 * Steps:
 * 1. Whisk the flour…
 * ```
 *
 * Nothing is dropped: an ingredient line that doesn't start with an amount
 * becomes an ingredient named with the whole line; other lines before the
 * sections become notes; and text with no "Steps:" section becomes steps,
 * one per line, so the recipe still has instructions.
 */
internal fun parseTextRecipe(text: String): ParsedTextRecipe {
    val ingredients = mutableListOf<Ingredient>()
    val steps = mutableListOf<String>()
    val otherLines = mutableListOf<String>()
    var servings: Int? = null
    var totalMinutes: Int? = null
    var section = Section.NONE

    for (rawLine in text.lines()) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue
        val header = sectionHeader(line)
        when {
            header != null -> section = header
            section == Section.INGREDIENTS -> ingredients += parseIngredientLine(stripListMarker(line))
            section == Section.STEPS -> steps += stripListMarker(line)
            else -> {
                // "Serves 4. Takes about 25 minutes.": keep what isn't either.
                val kept = line.split(SENTENCE_BREAK).filter { sentence ->
                    val serves = SERVES.matchEntire(sentence)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
                    val takes = TAKES.matchEntire(sentence)?.groupValues?.get(1)?.let(::parseMinutes)
                    when {
                        serves != null && servings == null -> { servings = serves; false }
                        takes != null && totalMinutes == null -> { totalMinutes = takes; false }
                        else -> true
                    }
                }
                if (kept.isNotEmpty()) otherLines += kept.joinToString(" ")
            }
        }
    }

    if (steps.isEmpty()) {
        return ParsedTextRecipe(ingredients, otherLines.map(::stripListMarker), servings, totalMinutes, notes = null)
    }
    return ParsedTextRecipe(ingredients, steps, servings, totalMinutes, otherLines.joinToString("\n").ifEmpty { null })
}

/**
 * One ingredient line, such as "1 1/2 cups flour, sifted" or "2 eggs". A line
 * that doesn't start with an amount above 0, or has nothing after it, is
 * kept whole as the name, with no amount or note.
 */
internal fun parseIngredientLine(line: String): Ingredient {
    val whole = Ingredient(name = line)
    val amount = AMOUNT.find(line) ?: return whole
    val quantity = parseQuantity(amount.groupValues[1])?.takeIf { it > 0 } ?: return whole
    var rest = line.substring(amount.range.last + 1).trim()

    val firstWord = rest.substringBefore(' ')
    val unit = UNIT_WORDS[firstWord.lowercase().removeSuffix(".")]
    if (unit != null) rest = rest.substring(firstWord.length).trim()
    if (rest.isEmpty()) return whole

    val name = rest.substringBefore(',').trim()
    val note = rest.substringAfter(',', missingDelimiterValue = "").trim().ifEmpty { null }
    if (name.isEmpty()) return whole
    return Ingredient(name = name, quantity = quantity, unit = unit?.code, note = note)
}

private enum class Section { NONE, INGREDIENTS, STEPS }

private fun sectionHeader(line: String): Section? {
    val word = line.removeSuffix(":").trim().lowercase()
    return when (word) {
        "ingredients" -> Section.INGREDIENTS
        "steps", "instructions", "method", "directions" -> Section.STEPS
        else -> null
    }
}

/** Removes a leading "- ", "* ", "• ", "1. " or "1) ". */
private fun stripListMarker(line: String): String = LIST_MARKER.replaceFirst(line, "").trim()

/** "2", "1.5", "1/2", "1 1/2", "½" or "1½" as a number, or null. */
private fun parseQuantity(text: String): Double? {
    var total = 0.0
    for (part in text.trim().split(Regex("\\s+"))) {
        val vulgar = part.lastOrNull()?.let { VULGAR_FRACTIONS[it] }
        total += when {
            vulgar != null -> (part.dropLast(1).ifEmpty { "0" }.toDoubleOrNull() ?: return null) + vulgar
            '/' in part -> {
                val (top, bottom) = part.split('/').map { it.toDoubleOrNull() ?: return null }
                if (bottom == 0.0) return null
                top / bottom
            }
            else -> part.toDoubleOrNull() ?: return null
        }
    }
    return total
}

/** "25 minutes", "1 hour", "1 hour 30 minutes" or "1 hr 15 min" in minutes, or null. */
private fun parseMinutes(text: String): Int? {
    val match = DURATION.matchEntire(text.trim()) ?: return null
    val hours = match.groupValues[1].toIntOrNull() ?: 0
    val minutes = match.groupValues[2].toIntOrNull() ?: 0
    return (hours * 60 + minutes).takeIf { it > 0 }
}

private val SENTENCE_BREAK = Regex("(?<=\\.)\\s+")
private val SERVES = Regex("""serves\s+(\d+)\.?""", RegexOption.IGNORE_CASE)
private val TAKES = Regex("""takes(?:\s+about)?\s+(.+?)\.?""", RegexOption.IGNORE_CASE)
private val DURATION = Regex(
    """(?:(\d+)\s*(?:hours?|hrs?|h))?\s*(?:(\d+)\s*(?:minutes?|mins?|m))?""",
    RegexOption.IGNORE_CASE,
)
private val LIST_MARKER = Regex("""^(?:[-*•]|\d+[.)])\s+""")
private val VULGAR_FRACTIONS = mapOf(
    '½' to 1.0 / 2, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3, '¼' to 1.0 / 4, '¾' to 3.0 / 4,
    '⅛' to 1.0 / 8, '⅜' to 3.0 / 8, '⅝' to 5.0 / 8, '⅞' to 7.0 / 8,
)

/** A leading amount: a whole or decimal number, a fraction, or both ("1 1/2"), then a space or the end. */
private val AMOUNT = Regex("""^(\d+(?:\.\d+)?\s+\d+/\d+|\d+/\d+|\d+(?:\.\d+)?[½⅓⅔¼¾⅛⅜⅝⅞]?|[½⅓⅔¼¾⅛⅜⅝⅞])(?=\s|$)""")

private val UNIT_WORDS: Map<String, IngredientUnit> = buildMap {
    fun add(unit: IngredientUnit, vararg words: String) = words.forEach { put(it, unit) }
    add(IngredientUnit.GRAM, "g", "gram", "grams")
    add(IngredientUnit.KILOGRAM, "kg", "kilogram", "kilograms")
    add(IngredientUnit.MILLILITER, "ml", "milliliter", "milliliters", "millilitre", "millilitres")
    add(IngredientUnit.LITER, "l", "liter", "liters", "litre", "litres")
    add(IngredientUnit.TEASPOON, "tsp", "teaspoon", "teaspoons")
    add(IngredientUnit.TABLESPOON, "tbsp", "tablespoon", "tablespoons")
    add(IngredientUnit.CUP, "cup", "cups")
    add(IngredientUnit.OUNCE, "oz", "ounce", "ounces")
    add(IngredientUnit.POUND, "lb", "lbs", "pound", "pounds")
    add(IngredientUnit.PINCH, "pinch", "pinches")
}
