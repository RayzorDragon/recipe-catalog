package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe

/** What an ingredient links to: recipe [recipeId], at [version] or, when that's null, at its latest (RC-120). */
data class RecipeLink(val recipeId: String, val version: Int? = null)

/** What this ingredient links to, or null for a plain one. */
val Ingredient.link: RecipeLink?
    get() = recipeId?.let { RecipeLink(it, recipeVersion) }

/**
 * Finds an ingredient of [recipe] whose linked recipe ([Ingredient.recipeId])
 * leads back to [recipe] itself, directly (a self-link) or through other
 * recipes (A → B → A). Saving such a recipe would make a loop that scaling and
 * "used in" can't follow, so the write routes reject it (RC-45 AC6). A link
 * that stays on a version is followed through that version's own links
 * (RC-120). Leading back to any version of [recipe] counts as a loop.
 *
 * [linksOf] gives what a stored recipe's ingredients link to, or null when
 * there's no such recipe. Recipes are only looked up once.
 *
 * @return a [FieldError] on the first ingredient that closes a loop, or null.
 */
suspend fun findLinkLoop(recipe: Recipe, linksOf: suspend (RecipeLink) -> List<RecipeLink>?): FieldError? {
    val known = mutableMapOf<RecipeLink, List<RecipeLink>>()
    suspend fun links(link: RecipeLink): List<RecipeLink> = known.getOrPut(link) { linksOf(link).orEmpty() }

    recipe.ingredients.forEachIndexed { index, ingredient ->
        val start = ingredient.link ?: return@forEachIndexed
        val seen = mutableSetOf<RecipeLink>()
        val toVisit = ArrayDeque(listOf(start))
        while (toVisit.isNotEmpty()) {
            val link = toVisit.removeFirst()
            if (link.recipeId == recipe.id) {
                return FieldError(
                    "ingredients[$index].recipeId",
                    FieldErrorCode.LINK_LOOP,
                    "\"${ingredient.name}\" links back to this recipe, which would make a loop.",
                )
            }
            if (seen.add(link)) toVisit.addAll(links(link))
        }
    }
    return null
}

/**
 * Finds the ingredients of [recipe] that stay on a version their linked recipe
 * doesn't have (RC-120).
 */
suspend fun findMissingVersions(recipe: Recipe, exists: suspend (RecipeLink) -> Boolean): List<FieldError> =
    recipe.ingredients.mapIndexedNotNull { index, ingredient ->
        val link = ingredient.link?.takeIf { it.version != null }
        if (link == null || exists(link)) return@mapIndexedNotNull null
        FieldError(
            "ingredients[$index].recipeVersion",
            FieldErrorCode.INVALID_LINKED_VERSION,
            "The recipe \"${ingredient.name}\" links to has no version ${link.version}.",
        )
    }

/** What the ingredients of the stored recipe [link] names link to, or null if there's no such recipe or version. */
suspend fun RecipeRepository.linksOf(link: RecipeLink): List<RecipeLink>? =
    byId(link.recipeId, link.version)?.ingredients?.mapNotNull { it.link }
