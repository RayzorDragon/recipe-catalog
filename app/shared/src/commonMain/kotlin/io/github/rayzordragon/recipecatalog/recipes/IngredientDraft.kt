package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Ingredient

/** Why an ingredient row can't be saved yet (RC-47). */
enum class IngredientProblem {
    /** It has an amount, unit or note but no name. */
    NameMissing,

    /** The amount isn't one, such as "a few" or "0". */
    BadQuantity,

    /** A unit was picked without an amount. */
    UnitWithoutQuantity,
}

/**
 * One ingredient row of the recipe form, as typed (RC-47).
 *
 * @param key stays with the row when rows move, so errors and focus follow it.
 * @param quantity the amount as typed: "1 1/2", "1.5", "½" or empty for none.
 * @param unit an [io.github.rayzordragon.recipecatalog.IngredientUnit.code], or null for counted
 *   ingredients and ones with no amount.
 * @param recipeId a linked recipe (RC-30), kept as it was; the form can't change it yet (RC-121).
 */
data class IngredientDraft(
    val key: Long,
    val name: String = "",
    val quantity: String = "",
    val unit: String? = null,
    val note: String = "",
    val recipeId: String? = null,
) {
    /** Nothing typed: the row is left out when saving. */
    val isBlank: Boolean get() = name.isBlank() && quantity.isBlank() && unit == null && note.isBlank()

    val problem: IngredientProblem?
        get() = when {
            isBlank -> null
            quantity.isNotBlank() && parseQuantity(quantity) == null -> IngredientProblem.BadQuantity
            unit != null && quantity.isBlank() -> IngredientProblem.UnitWithoutQuantity
            name.isBlank() -> IngredientProblem.NameMissing
            else -> null
        }

    /** The ingredient to send. Call only when there's no [problem]. */
    fun toIngredient() = Ingredient(
        name = name.trim(),
        quantity = parseQuantity(quantity),
        unit = unit,
        note = note.trim().ifEmpty { null },
        recipeId = recipeId,
    )
}
