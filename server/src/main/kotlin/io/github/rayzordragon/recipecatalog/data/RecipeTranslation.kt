package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Recipe

/**
 * A recipe's [text] in another language than its own (RC-74). A recipe has at
 * most one for each language.
 */
data class RecipeTranslation(
    val text: RecipeText,
    /** True when a machine wrote it, not a person. */
    val machineTranslated: Boolean,
    /** True once a person has approved or corrected it. */
    val reviewed: Boolean,
    /**
     * The [Recipe.version] it was made from. Lower than the recipe's when the
     * original has been edited since; it still fits if that left the text
     * alone (RC-78), which `RecipeTranslationService` checks.
     */
    val recipeVersion: Int,
)

/**
 * The parts of a recipe that are translated. The lists are in the recipe's
 * own order, one entry for each of its ingredients, steps and pieces of
 * equipment. Amounts, units, times and servings aren't text, so they come
 * from the recipe.
 */
data class RecipeText(
    val title: String,
    val ingredients: List<IngredientText> = emptyList(),
    val steps: List<String> = emptyList(),
    val equipment: List<String> = emptyList(),
    val notes: String? = null,
)

/** An ingredient's translated name and note; [note] is null when it has none. */
data class IngredientText(val name: String, val note: String? = null)
