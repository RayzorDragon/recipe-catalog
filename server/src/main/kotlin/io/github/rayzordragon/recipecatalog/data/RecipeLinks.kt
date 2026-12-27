package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe

/**
 * Finds an ingredient of [recipe] whose linked recipe ([Ingredient.recipeId])
 * leads back to [recipe] itself, directly (a self-link) or through other
 * recipes (A → B → A). Saving such a recipe would make a loop that scaling and
 * "used in" can't follow, so the write routes reject it (RC-45 AC6).
 *
 * [linksOf] gives the recipe ids that a stored recipe's ingredients link to,
 * or null when there's no such recipe. Recipes are only looked up once.
 *
 * @return a [FieldError] on the first ingredient that closes a loop, or null.
 */
suspend fun findLinkLoop(recipe: Recipe, linksOf: suspend (recipeId: String) -> List<String>?): FieldError? {
    val known = mutableMapOf<String, List<String>>()
    suspend fun links(id: String): List<String> = known.getOrPut(id) { linksOf(id).orEmpty() }

    recipe.ingredients.forEachIndexed { index, ingredient ->
        val start = ingredient.recipeId ?: return@forEachIndexed
        val seen = mutableSetOf<String>()
        val toVisit = ArrayDeque(listOf(start))
        while (toVisit.isNotEmpty()) {
            val id = toVisit.removeFirst()
            if (id == recipe.id) {
                return FieldError(
                    "ingredients[$index].recipeId",
                    FieldErrorCode.LINK_LOOP,
                    "\"${ingredient.name}\" links back to this recipe, which would make a loop.",
                )
            }
            if (seen.add(id)) toVisit.addAll(links(id))
        }
    }
    return null
}

/** The ids that the stored recipe [id]'s ingredients link to, or null if there's no such recipe. */
suspend fun RecipeRepository.linksOf(id: String): List<String>? =
    byId(id)?.ingredients?.mapNotNull { it.recipeId }
