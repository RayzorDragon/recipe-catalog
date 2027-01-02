package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/**
 * One line of a recipe's ingredient list, e.g. 1.75 [IngredientUnit.CUP] of
 * "flour", or 2 "acorn squash" with no unit.
 */
@Serializable
data class Ingredient(
    val name: String,
    /**
     * How much: a decimal such as 1.5 or 1.75, shown as a fraction where one
     * fits. With no [unit] it's a count ("2 × acorn squash"). Null for
     * ingredients without an amount, such as "salt, to taste".
     */
    val quantity: Double? = null,
    /**
     * An [IngredientUnit.code], or null. Kept as text on the wire so an app
     * that doesn't know a unit added later can still show the recipe;
     * [validate] rejects codes that aren't on the list.
     */
    val unit: String? = null,
    /** Extra detail shown after the name, e.g. "diced" or "to taste". */
    val note: String? = null,
    /**
     * The id of the recipe this ingredient is made from, such as a pie crust
     * used by several pies (RC-30), or null for a plain ingredient. The
     * [name], amount and note still describe it, so an app that doesn't know
     * links shows it as plain text.
     */
    val recipeId: String? = null,
    /**
     * The [Recipe.version] of the linked recipe this ingredient stays on, so
     * later edits of that recipe don't change it (RC-120). Null to follow the
     * latest version. Needs a [recipeId].
     */
    val recipeVersion: Int? = null,
    /**
     * The linked recipe's latest version when [recipeVersion] is an older one,
     * otherwise null. The server fills this in when reading and ignores it
     * when saving.
     */
    val newerRecipeVersion: Int? = null,
    /**
     * The [Allergen.code]s this ingredient is flagged with (RC-31). Kept as
     * text on the wire, like [unit]; [validate] rejects codes that aren't on
     * the list. Saved recipes have each once, in the list's order.
     */
    val allergens: List<String> = emptyList(),
    /**
     * The [Allergen.code]s in the recipe this ingredient is made from
     * ([recipeId], at [recipeVersion] if it has one), and in the recipes that one links to. The server fills
     * this in when reading and ignores it when saving: it follows from those
     * recipes' own ingredients.
     */
    val linkedAllergens: List<String> = emptyList(),
    /**
     * The last day the recipe this ingredient is made from is there, as its
     * [Recipe.removalDate], or null when it stays (RC-40). After that day this
     * is a plain ingredient. The server fills this in when reading and ignores
     * it when saving.
     */
    val linkedRemovalDate: String? = null,
)

/** The units an ingredient can be measured in. Counted ingredients have none. */
enum class IngredientUnit(val code: String) {
    GRAM("g"),
    KILOGRAM("kg"),
    MILLILITER("ml"),
    LITER("l"),
    TEASPOON("tsp"),
    TABLESPOON("tbsp"),
    CUP("cup"),
    OUNCE("oz"),
    POUND("lb"),
    PINCH("pinch"),
    ;

    companion object {
        /** The unit with this [code], or null if there's none. */
        fun fromCode(code: String): IngredientUnit? = entries.firstOrNull { it.code == code }
    }
}
