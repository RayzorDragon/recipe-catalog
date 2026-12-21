package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/** A problem with one field of a recipe. [field] is its path, e.g. `ingredients[2].unit`. */
@Serializable
data class FieldError(val field: String, val message: String)

/** The body of the API's 400 responses: every invalid field of the request. */
@Serializable
data class ValidationErrors(val errors: List<FieldError>)

/**
 * Checks the recipe's structured fields. Returns every problem found, or an
 * empty list if it's valid. The server runs this before saving; the recipe
 * form (RC-45) checks the same required fields before sending.
 */
fun Recipe.validate(): List<FieldError> = buildList {
    if (title.isBlank()) {
        add(FieldError("title", "Title is required."))
    }
    if (ingredients.isEmpty()) {
        add(FieldError("ingredients", "At least one ingredient is required."))
    }
    ingredients.forEachIndexed { index, ingredient -> addAll(ingredient.validate("ingredients[$index]")) }
    if (steps.isEmpty()) {
        add(FieldError("steps", "At least one step is required."))
    }
    steps.forEachIndexed { index, step ->
        if (step.isBlank()) add(FieldError("steps[$index]", "A step can't be empty."))
    }
    when {
        servings == null -> add(FieldError("servings", "Servings is required."))
        servings < 1 -> add(FieldError("servings", "Servings must be a whole number of at least 1."))
    }
    if (yieldLabel != null && yieldLabel.isBlank()) {
        add(FieldError("yield", "Yield can't be empty. Leave it out instead."))
    }
    equipment.forEachIndexed { index, item ->
        if (item.isBlank()) add(FieldError("equipment[$index]", "Equipment can't be empty."))
    }
    tags.forEachIndexed { index, tag ->
        if (tag.isBlank()) add(FieldError("tags[$index]", "A tag can't be empty."))
    }
    listOf("prepMinutes" to prepMinutes, "cookMinutes" to cookMinutes, "totalMinutes" to totalMinutes)
        .forEach { (field, minutes) ->
            if (minutes != null && minutes < 0) add(FieldError(field, "Time must be a whole number of minutes, 0 or more."))
        }
    val sum = (prepMinutes ?: 0) + (cookMinutes ?: 0)
    if (totalMinutes != null && totalMinutes >= 0 && totalMinutes < sum) {
        add(FieldError("totalMinutes", "Total time can't be less than prep and cook time together ($sum minutes)."))
    }
    if (!LANGUAGE_TAG.matches(language)) {
        add(FieldError("language", "Language must be a code like \"en\" or \"pt-BR\"."))
    }
    source?.let { addAll(it.validate("source")) }
}

/**
 * The BCP 47 tags the app needs: a 2–3 letter language, then optionally a
 * script (`zh-Hant`) and a region (`pt-BR`, `es-419`). Case matters, as the
 * standard writes it, so each language has one spelling.
 */
private val LANGUAGE_TAG = Regex("[a-z]{2,3}(-[A-Z][a-z]{3})?(-([A-Z]{2}|[0-9]{3}))?")

/** An http or https address with a host, and nothing that can't appear in a URL. */
private val WEB_URL = Regex("https?://[^\\s/?#]+[^\\s]*", RegexOption.IGNORE_CASE)

/**
 * True when [url] is a web address [validate] accepts for [RecipeSource.url]:
 * http or https with a host. The recipe form checks it before saving (RC-49).
 */
fun isWebUrl(url: String): Boolean = WEB_URL.matches(url)

private fun RecipeSource.validate(path: String): List<FieldError> = buildList {
    if (name.isNullOrBlank() && author.isNullOrBlank() && url.isNullOrBlank()) {
        add(FieldError(path, "A source needs a name, an author or a URL. Leave it out otherwise."))
    }
    if (url != null && !isWebUrl(url)) {
        add(FieldError("$path.url", "URL must be a web address starting with http:// or https://."))
    }
}

private fun Ingredient.validate(path: String): List<FieldError> = buildList {
    if (name.isBlank()) {
        add(FieldError("$path.name", "Name is required."))
    }
    if (quantity != null && !(quantity.isFinite() && quantity > 0)) {
        add(FieldError("$path.quantity", "Quantity must be a number greater than 0."))
    }
    if (unit != null) {
        if (IngredientUnit.fromCode(unit) == null) {
            val codes = IngredientUnit.entries.joinToString { it.code }
            add(FieldError("$path.unit", "Unknown unit \"$unit\". Use one of: $codes."))
        } else if (quantity == null) {
            add(FieldError("$path.unit", "A unit needs a quantity."))
        }
    }
    if (recipeId != null && recipeId.isBlank()) {
        add(FieldError("$path.recipeId", "A linked recipe needs an id. Leave it out for a plain ingredient."))
    }
}
