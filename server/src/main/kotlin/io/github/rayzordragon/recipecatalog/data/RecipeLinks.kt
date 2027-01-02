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
 * Finds the ingredients of [recipe] that link to a recipe that doesn't exist
 * (RC-40), or stay on a version it doesn't have (RC-120).
 */
suspend fun findMissingLinks(recipe: Recipe, exists: suspend (RecipeLink) -> Boolean): List<FieldError> =
    recipe.ingredients.mapIndexedNotNull { index, ingredient ->
        val link = ingredient.link
        when {
            link == null || exists(link) -> null
            link.version == null || !exists(RecipeLink(link.recipeId)) -> FieldError(
                "ingredients[$index].recipeId",
                FieldErrorCode.LINKED_RECIPE_MISSING,
                "The recipe \"${ingredient.name}\" links to doesn't exist any more.",
            )
            else -> FieldError(
                "ingredients[$index].recipeVersion",
                FieldErrorCode.INVALID_LINKED_VERSION,
                "The recipe \"${ingredient.name}\" links to has no version ${link.version}.",
            )
        }
    }

/**
 * Finds the ingredients of [recipe] that link to a recipe that's going away
 * (RC-54), which nothing new can link to. The ones in [alreadyLinked], the ids
 * the stored recipe links to, may stay: the cook can still save other changes.
 */
suspend fun findLinksGoingAway(recipe: Recipe, alreadyLinked: Set<String>, isGoingAway: suspend (recipeId: String) -> Boolean): List<FieldError> =
    recipe.ingredients.mapIndexedNotNull { index, ingredient ->
        val linkedId = ingredient.recipeId
        if (linkedId == null || linkedId in alreadyLinked || !isGoingAway(linkedId)) return@mapIndexedNotNull null
        FieldError(
            "ingredients[$index].recipeId",
            FieldErrorCode.LINKED_RECIPE_GOING_AWAY,
            "The recipe \"${ingredient.name}\" links to is being deleted, so nothing new can use it.",
        )
    }

/**
 * What's wrong with the recipes that [recipe]'s ingredients link to: one
 * that's missing (RC-40, RC-120), one that's going away (RC-54) or a loop (RC-45).
 */
suspend fun RecipeRepository.linkErrors(recipe: Recipe): List<FieldError> =
    findMissingLinks(recipe) { byId(it.recipeId, it.version) != null }
        .ifEmpty {
            val alreadyLinked = byId(recipe.id)?.ingredients.orEmpty().mapNotNull { it.recipeId }.toSet()
            findLinksGoingAway(recipe, alreadyLinked) { byId(it)?.removalDate != null }
        }
        .ifEmpty { listOfNotNull(findLinkLoop(recipe) { linksOf(it) }) }

/** What the ingredients of the stored recipe [link] names link to, or null if there's no such recipe or version. */
suspend fun RecipeRepository.linksOf(link: RecipeLink): List<RecipeLink>? =
    byId(link.recipeId, link.version)?.ingredients?.mapNotNull { it.link }
