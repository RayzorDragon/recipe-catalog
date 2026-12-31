package io.github.rayzordragon.recipecatalog.platform

/** The phone's own share sheet (RC-44; ADR 1, tier 1). */
interface ShareService {
    /**
     * Opens the share sheet with a link to a recipe's web page. The link holds
     * only the id, so it always opens the recipe's latest version. [title] is
     * for what the sheet shows and an email's subject.
     */
    fun shareRecipe(recipeId: String, title: String)
}
