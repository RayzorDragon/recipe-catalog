package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/**
 * A recipe's text in another language, as the API sends it (RC-76). Only what
 * is translated: the amounts, units, times and everything else come from the
 * recipe. [showIn] puts the two together.
 */
@Serializable
data class TranslatedRecipe(
    /** The language it's in, as a BCP 47 tag. */
    val language: String,
    /** The [Recipe.version] it fits: the one it was made from, or a later one with the same text (RC-78). */
    val recipeVersion: Int,
    /** True when a machine wrote it, not a person; the app says so (RC-79). */
    val machineTranslated: Boolean,
    val title: String,
    /** One for each of the recipe's ingredients, in its order. So are [steps] and [equipment]. */
    val ingredients: List<TranslatedIngredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val equipment: List<String> = emptyList(),
    val notes: String? = null,
)

@Serializable
data class TranslatedIngredient(val name: String, val note: String? = null)

/**
 * [recipe] with its text in this translation's language and everything else as
 * it was, its own [Recipe.language] included. Null when the translation is of another
 * version or doesn't have the same parts: the lists are matched by position,
 * so it could put the wrong amount beside an ingredient.
 */
fun TranslatedRecipe.showIn(recipe: Recipe): Recipe? {
    val fits = recipeVersion == recipe.version &&
        ingredients.size == recipe.ingredients.size &&
        steps.size == recipe.steps.size &&
        equipment.size == recipe.equipment.size
    if (!fits) return null
    return recipe.copy(
        title = title,
        ingredients = recipe.ingredients.zip(ingredients) { original, text -> original.copy(name = text.name, note = text.note) },
        steps = steps,
        equipment = equipment,
        notes = notes,
    )
}
