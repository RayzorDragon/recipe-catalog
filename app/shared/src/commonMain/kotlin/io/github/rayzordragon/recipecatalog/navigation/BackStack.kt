package io.github.rayzordragon.recipecatalog.navigation

import androidx.navigation3.runtime.NavKey
import io.github.rayzordragon.recipecatalog.recipes.EditRecipe
import io.github.rayzordragon.recipecatalog.recipes.RecipeDetail

/**
 * Shows [key]: pushes it, or, when it's already on the stack, goes back to it
 * by removing everything above it. Linked recipes can lead in a circle (Apple
 * Pie → Pie Crust → "Used in" Apple Pie, RC-30), and each key may be on the
 * stack only once: its saved state and ViewModels are kept by key.
 */
internal fun MutableList<NavKey>.openOrReturnTo(key: NavKey) {
    val existing = indexOf(key)
    if (existing == -1) {
        add(key)
    } else {
        while (lastIndex > existing) removeAt(lastIndex)
    }
}

/** Takes recipe [id], which was deleted (RC-54), off the stack, in every version and with its edit form. */
internal fun MutableList<NavKey>.closeRecipe(id: String) {
    removeAll { (it is RecipeDetail && it.recipeId == id) || it == EditRecipe(id) }
}
