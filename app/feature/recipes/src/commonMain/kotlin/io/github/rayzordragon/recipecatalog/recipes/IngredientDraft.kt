package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.displayQuantity
import io.github.rayzordragon.recipecatalog.Allergen
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.inAllergenOrder
import io.github.rayzordragon.recipecatalog.platform.NumberFormat
import kotlinx.serialization.Serializable

/** Why an ingredient row can't be saved yet (RC-47). */
enum class IngredientProblem {
    /** It has an amount, unit, note, linked recipe or allergen but no name. */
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
 * @param recipeId the recipe the ingredient is made from (RC-30), picked in the form (RC-121), or null.
 * @param keepVersion true when the link stays on one version of that recipe, false when it follows the latest (RC-120).
 * @param recipeVersion the version it stays on; null with [keepVersion] until saving picks the latest one.
 * @param newerRecipeVersion that recipe's latest version when it was loaded, if [recipeVersion] is an older one.
 * @param allergens the ingredient's allergen codes (RC-31) that the cook flagged (RC-52), in the list's order.
 * @param linkedAllergens the linked recipe's, to warn about labels they contradict.
 * @param loaded the stored amount, when the row was loaded from a recipe ([from], RC-46).
 */
@Serializable
data class IngredientDraft(
    val key: Long,
    val name: String = "",
    val quantity: String = "",
    val unit: String? = null,
    val note: String = "",
    val recipeId: String? = null,
    val keepVersion: Boolean = false,
    val recipeVersion: Int? = null,
    val newerRecipeVersion: Int? = null,
    val allergens: List<String> = emptyList(),
    val linkedAllergens: List<String> = emptyList(),
    val loaded: LoadedQuantity? = null,
) {
    /** This row linked to [recipeId], following its latest version, whose allergens are [allergens]; or to nothing. */
    fun linkedTo(recipeId: String?, allergens: List<String>) =
        copy(recipeId = recipeId, keepVersion = false, recipeVersion = null, newerRecipeVersion = null, linkedAllergens = allergens)

    /** This row with the allergen [code] flagged, or no longer flagged if it was (RC-52). */
    fun withAllergenToggled(code: String) =
        copy(allergens = (if (code in allergens) allergens - code else allergens + code).inAllergenOrder())

    /**
     * Codes of allergens the name suggests, for a recipe in [language] (RC-52):
     * none unless that's English, and none that the row or its linked recipe
     * already has. They count for nothing until the cook flags them.
     */
    fun suggestedAllergens(language: String): List<String> =
        if (isEnglish(language)) suggestAllergens(name).map(Allergen::code) - (allergens + linkedAllergens).toSet() else emptyList()

    /** Nothing typed, linked or flagged: the row is left out when saving. */
    val isBlank: Boolean
        get() = name.isBlank() && quantity.isBlank() && unit == null && note.isBlank() && recipeId == null && allergens.isEmpty()

    /** Why the row can't be saved yet, on a phone with this [thousandsMark] ([parseQuantity]), or null. */
    fun problem(thousandsMark: Char?): IngredientProblem? = when {
        isBlank -> null
        quantity.isNotBlank() && parseQuantity(quantity, thousandsMark) == null -> IngredientProblem.BadQuantity
        unit != null && quantity.isBlank() -> IngredientProblem.UnitWithoutQuantity
        name.isBlank() -> IngredientProblem.NameMissing
        else -> null
    }

    /** The ingredient to send. Call only when there's no [problem] with the same [thousandsMark]. */
    fun toIngredient(thousandsMark: Char?) = Ingredient(
        name = name.trim(),
        // Untouched, the stored amount goes back as it was: 0.333 shows as ⅓ but mustn't be saved as 0.3333….
        quantity = if (loaded != null && quantity == loaded.text) loaded.value else parseQuantity(quantity, thousandsMark),
        unit = unit,
        note = note.trim().ifEmpty { null },
        recipeId = recipeId,
        recipeVersion = recipeVersion,
        allergens = allergens,
        linkedAllergens = linkedAllergens,
    )

    companion object {
        /** A row for a stored [ingredient], its amount written as the recipe shows it ("1 ¾", or by [numbers] "1.25"), for editing (RC-46). */
        fun from(key: Long, ingredient: Ingredient, numbers: NumberFormat): IngredientDraft {
            val loaded = ingredient.quantity?.let { LoadedQuantity(it, displayQuantity(it, ingredient.unit).text(numbers)) }
            return IngredientDraft(
                key = key,
                name = ingredient.name,
                quantity = loaded?.text.orEmpty(),
                unit = ingredient.unit,
                note = ingredient.note.orEmpty(),
                recipeId = ingredient.recipeId,
                keepVersion = ingredient.recipeVersion != null,
                recipeVersion = ingredient.recipeVersion,
                newerRecipeVersion = ingredient.newerRecipeVersion,
                allergens = ingredient.allergens,
                linkedAllergens = ingredient.linkedAllergens,
                loaded = loaded,
            )
        }
    }
}

/** A stored amount ([value]) and how the form showed it ([text]). */
@Serializable
data class LoadedQuantity(val value: Double, val text: String)
