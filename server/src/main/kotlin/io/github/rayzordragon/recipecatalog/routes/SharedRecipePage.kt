package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.AdaptedFrom
import io.github.rayzordragon.recipecatalog.Allergen
import io.github.rayzordragon.recipecatalog.API_V1_PATH
import io.github.rayzordragon.recipecatalog.DietaryLabel
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.IngredientUnit
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeReference
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.containedAllergens
import io.github.rayzordragon.recipecatalog.displayQuantity
import io.github.rayzordragon.recipecatalog.englishDate
import io.github.rayzordragon.recipecatalog.inLabelOrder
import io.github.rayzordragon.recipecatalog.pluralCount
import io.github.rayzordragon.recipecatalog.recipeImagePath
import io.github.rayzordragon.recipecatalog.recipeLink
import io.github.rayzordragon.recipecatalog.text
import io.github.rayzordragon.recipecatalog.totalTimeMinutes
import io.ktor.util.escapeHTML
import java.math.BigDecimal

// The page's own words are in English until RC-69, like the emails; they match the app's.
// Everything from a recipe is someone else's text and must go through escapeHTML().

/** [recipe] as a web page. [site] is the page's own address without a path, for the preview chat apps show. */
internal fun recipePage(recipe: Recipe, site: String): String {
    val cover = recipe.images.firstOrNull()
    val summary = listOfNotNull(servingsLine(recipe), recipe.totalTimeMinutes()?.let { "Total ${durationText(it)}" }).joinToString(" · ")
    val preview = buildString {
        appendMeta("og:type", "article")
        appendMeta("og:site_name", "Recipe Catalog")
        appendMeta("og:title", recipe.title)
        appendMeta("og:url", recipeLink(site, recipe.id))
        if (summary.isNotEmpty()) appendMeta("og:description", summary)
        if (cover != null) {
            appendMeta("og:image", site + API_V1_PATH + recipeImagePath(cover.id, thumbnail = false))
            appendMeta("og:image:alt", cover.altText ?: recipe.title)
        }
    }
    return page(recipe.title, preview, recipeBody(recipe))
}

/** What a link to a deleted recipe shows. The same for one that never existed: the server can't tell them apart. */
internal fun missingRecipePage(): String = page(
    "Recipe no longer available",
    preview = "",
    "<h1>This recipe is no longer available</h1>\n<p>It may have been deleted, or the link may be incomplete.</p>\n",
)

private fun page(title: String, preview: String, body: String): String = buildString {
    appendLine("<!DOCTYPE html>")
    appendLine("<html lang=\"en\">")
    appendLine("<head>")
    appendLine("<meta charset=\"utf-8\">")
    appendLine("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
    appendLine("<meta name=\"color-scheme\" content=\"light dark\">")
    appendLine("<title>${title.escapeHTML()} - Recipe Catalog</title>")
    append(preview)
    appendLine("<style>")
    append(STYLE)
    appendLine("</style>")
    appendLine("</head>")
    appendLine("<body>")
    appendLine("<main>")
    append(body)
    appendLine("</main>")
    appendLine("<footer>Shared from Recipe Catalog</footer>")
    appendLine("</body>")
    appendLine("</html>")
}

private val STYLE: String by lazy {
    checkNotNull(object {}.javaClass.getResource("/web/shared-recipe.css")) { "The web page's style is missing" }.readText()
}

private fun recipeBody(recipe: Recipe): String = buildString {
    // The recipe's own text is in its language, which may be written from right to left.
    val own = "lang=\"${recipe.language.escapeHTML()}\" dir=\"auto\""
    appendLine("<h1 $own>${recipe.title.escapeHTML()}</h1>")
    recipe.ownerName?.takeIf { it.isNotBlank() }?.let { appendDetail("By $it") }
    recipe.adaptedFrom?.let { appendLine("<p class=\"detail\">${adaptedFromCredit(it)}</p>") }
    recipe.images.firstOrNull()?.let { appendPhoto(it.id, it.altText ?: recipe.title, "cover") }
    servingsLine(recipe)?.let(::appendDetail)
    timesLine(recipe)?.let(::appendDetail)
    appendAllergens(recipe)
    val equipment = recipe.equipment.filter { it.isNotBlank() }
    appendList("Equipment needed", "ul", equipment.map { it.escapeHTML() }, own)
    appendList("Ingredients", "ul", recipe.ingredients.map(::ingredientLine), own)
    appendList("Steps", "ol", recipe.steps.map { it.escapeHTML() }, own)
    recipe.notes?.takeIf { it.isNotBlank() }?.let {
        appendLine("<h2>Notes</h2>")
        appendLine("<p class=\"text\" $own>${it.escapeHTML()}</p>")
    }
    recipe.source?.let(::sourceCredit)?.let {
        appendLine("<h2>Source</h2>")
        appendLine("<p>$it</p>")
    }
    if (recipe.images.size > 1) {
        appendLine("<h2>Photos</h2>")
        recipe.images.drop(1).forEach { appendPhoto(it.id, it.altText ?: recipe.title, "photo") }
    }
    appendList("Related recipes", "ul", recipe.relatedRecipes.map(::recipeAnchor), own)
    appendList("Used in", "ul", recipe.usedIn.map(::recipeAnchor), own)
}

private fun StringBuilder.appendMeta(property: String, content: String) {
    appendLine("<meta property=\"$property\" content=\"${content.escapeHTML()}\">")
}

private fun StringBuilder.appendDetail(text: String) {
    appendLine("<p class=\"detail\">${text.escapeHTML()}</p>")
}

private fun StringBuilder.appendPhoto(id: String, altText: String, style: String) {
    val address = API_V1_PATH + recipeImagePath(id, thumbnail = false)
    appendLine("<img class=\"$style\" src=\"${address.escapeHTML()}\" alt=\"${altText.escapeHTML()}\">")
}

/** [items] are HTML already. Nothing when there are none. */
private fun StringBuilder.appendList(heading: String, tag: String, items: List<String>, attributes: String) {
    if (items.isEmpty()) return
    appendLine("<h2>$heading</h2>")
    appendLine("<$tag $attributes>")
    items.forEach { appendLine("<li>$it</li>") }
    appendLine("</$tag>")
}

private fun StringBuilder.appendAllergens(recipe: Recipe) {
    val allergens = recipe.containedAllergens()
    if (recipe.dietaryLabels.isEmpty() && allergens.isEmpty()) return
    if (recipe.dietaryLabels.isNotEmpty()) {
        val labels = recipe.dietaryLabels.inLabelOrder().joinToString("") { "<li>${dietaryLabelText(it).escapeHTML()}</li>" }
        appendLine("<ul class=\"labels\" aria-label=\"Dietary labels\">$labels</ul>")
    }
    if (allergens.isNotEmpty()) {
        appendLine("<p class=\"allergens\">Contains: ${allergens.joinToString { allergenText(it) }.escapeHTML()}</p>")
    }
    appendLine("<p class=\"small\">Allergens and dietary labels are entered by users and aren’t guaranteed. Check the ingredients yourself.</p>")
}

/**
 * "1 ¾ cups flour, sifted". Made from another recipe, it's a link to that one,
 * unless it stays on an older version (RC-120): pages show only the latest,
 * which may be a different recipe by now.
 */
private fun ingredientLine(ingredient: Ingredient): String {
    val quantity = ingredient.quantity
    val amount = quantity?.let { displayQuantity(it, ingredient.unit).text(::decimalText) }
    val line = when {
        quantity == null -> ingredient.name
        ingredient.unit == null -> "$amount × ${ingredient.name}"
        else -> "$amount ${unitText(ingredient.unit!!, quantity)} ${ingredient.name}"
    }
    val note = ingredient.note?.takeIf { it.isNotBlank() }
    val text = if (note == null) line else "$line, $note"
    val linked = ingredient.recipeId?.takeIf { ingredient.newerRecipeVersion == null }
    val shown = if (linked == null) text.escapeHTML() else recipeAnchor(RecipeReference(linked, text))
    val removalDate = ingredient.linkedRemovalDate ?: return shown
    return "$shown <span class=\"small\">Unavailable after ${englishDate(removalDate).escapeHTML()}</span>"
}

private fun recipeAnchor(recipe: RecipeReference): String =
    "<a href=\"${recipeLink("", recipe.id).escapeHTML()}\">${recipe.title.escapeHTML()}</a>"

private fun adaptedFromCredit(original: AdaptedFrom): String {
    val id = original.recipeId
    val title = if (id == null) original.title.escapeHTML() else recipeAnchor(RecipeReference(id, original.title))
    val author = original.author
    return when {
        original.formerMember -> "Adapted from $title by a former member"
        author != null -> "Adapted from $title by ${author.escapeHTML()}"
        else -> "Adapted from $title"
    }
}

/** "Name, by Author", linked when the source has a web address. Null when it's empty. */
private fun sourceCredit(source: RecipeSource): String? {
    val name = source.name?.takeIf { it.isNotBlank() }
    val author = source.author?.takeIf { it.isNotBlank() }
    // Checked when it was saved too; a link must never hold anything but a web address.
    val url = source.url?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
    val credit = when {
        name != null && author != null -> "$name, by $author"
        name != null -> name
        author != null -> "By $author"
        else -> url
    }
    return when {
        credit == null -> null
        url == null -> credit.escapeHTML()
        else -> "<a href=\"${url.escapeHTML()}\" rel=\"nofollow noopener\">${credit.escapeHTML()}</a>"
    }
}

private fun servingsLine(recipe: Recipe): String? =
    listOfNotNull(recipe.servings?.let { "Serves $it" }, recipe.yieldLabel?.takeIf { it.isNotBlank() })
        .joinToString(" · ").ifEmpty { null }

private fun timesLine(recipe: Recipe): String? = listOfNotNull(
    recipe.prepMinutes?.let { "Prep ${durationText(it)}" },
    recipe.cookMinutes?.let { "Cook ${durationText(it)}" },
    recipe.totalTimeMinutes()?.let { "Total ${durationText(it)}" },
).joinToString(" · ").ifEmpty { null }

private fun durationText(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} hr"
    else -> "${minutes / 60} hr ${minutes % 60} min"
}

private fun decimalText(value: Double): String = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

private fun unitText(code: String, quantity: Double): String {
    val one = pluralCount(quantity, code) == 1
    return when (IngredientUnit.fromCode(code)) {
        IngredientUnit.CUP -> if (one) "cup" else "cups"
        IngredientUnit.PINCH -> if (one) "pinch" else "pinches"
        // The others' codes are what recipes write, whatever the amount.
        else -> code
    }
}

private fun allergenText(code: String): String = when (Allergen.fromCode(code)) {
    Allergen.TREE_NUTS -> "tree nuts"
    // The others' codes are the words themselves.
    else -> code
}

private fun dietaryLabelText(code: String): String = when (DietaryLabel.fromCode(code)) {
    null -> code
    DietaryLabel.VEGAN -> "Vegan"
    DietaryLabel.VEGETARIAN -> "Vegetarian"
    DietaryLabel.GLUTEN_FREE -> "Gluten-free"
    DietaryLabel.DAIRY_FREE -> "Dairy-free"
    DietaryLabel.NUT_FREE -> "Nut-free"
}
