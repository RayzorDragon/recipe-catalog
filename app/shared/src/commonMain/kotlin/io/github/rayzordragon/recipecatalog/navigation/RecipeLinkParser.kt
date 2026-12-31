package io.github.rayzordragon.recipecatalog.navigation

import io.github.rayzordragon.recipecatalog.SHARED_RECIPE_PATH
import io.github.rayzordragon.recipecatalog.platform.RecipeToOpen

private val LINK = Regex("^https?://[^/?#]+$SHARED_RECIPE_PATH/([A-Za-z0-9_-]+)/?(?:[?#].*)?$", RegexOption.IGNORE_CASE)

/**
 * The id of the recipe that [link] is to, or null when it isn't a recipe link
 * (RC-44; ADR 5). Any host will do: the phone gives the app only links to our
 * own, and the recipe is always read from the app's own server.
 */
fun recipeIdInLink(link: String): String? = LINK.find(link)?.groupValues?.get(1)

/** Asks for the recipe that [link] is to. Called by iOS with each web address the app is opened with; others do nothing. */
fun openRecipeLink(link: String, recipeToOpen: RecipeToOpen) {
    recipeIdInLink(link)?.let(recipeToOpen::open)
}
