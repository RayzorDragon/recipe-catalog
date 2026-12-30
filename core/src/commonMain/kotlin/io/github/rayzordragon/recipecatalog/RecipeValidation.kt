package io.github.rayzordragon.recipecatalog

/**
 * Checks the recipe's structured fields. Returns every problem found, or an
 * empty list if it's valid. The server runs this before saving; the recipe
 * form (RC-45) checks the same required fields before sending.
 */
fun Recipe.validate(): List<FieldError> = buildList {
    if (title.isBlank()) {
        add(FieldError("title", FieldErrorCode.TITLE_REQUIRED, "Title is required."))
    }
    if (ingredients.isEmpty()) {
        add(FieldError("ingredients", FieldErrorCode.INGREDIENT_REQUIRED, "At least one ingredient is required."))
    }
    ingredients.forEachIndexed { index, ingredient -> addAll(ingredient.validate("ingredients[$index]")) }
    if (steps.isEmpty()) {
        add(FieldError("steps", FieldErrorCode.STEP_REQUIRED, "At least one step is required."))
    }
    steps.forEachIndexed { index, step ->
        if (step.isBlank()) add(FieldError("steps[$index]", FieldErrorCode.STEP_EMPTY, "A step can't be empty."))
    }
    when {
        servings == null -> add(FieldError("servings", FieldErrorCode.SERVINGS_REQUIRED, "Servings is required."))
        servings < 1 -> add(FieldError("servings", FieldErrorCode.INVALID_SERVINGS, "Servings must be a whole number of at least 1."))
    }
    if (yieldLabel != null && yieldLabel.isBlank()) {
        add(FieldError("yield", FieldErrorCode.YIELD_EMPTY, "Yield can't be empty. Leave it out instead."))
    }
    yieldParts?.let { addAll(it.validate("yieldParts", yieldLabel)) }
    equipment.forEachIndexed { index, item ->
        if (item.isBlank()) add(FieldError("equipment[$index]", FieldErrorCode.EQUIPMENT_EMPTY, "Equipment can't be empty."))
    }
    tags.forEachIndexed { index, tag ->
        if (tag.isBlank()) add(FieldError("tags[$index]", FieldErrorCode.TAG_EMPTY, "A tag can't be empty."))
    }
    val unknownLabels = dietaryLabels.filter { DietaryLabel.fromCode(it) == null }
    if (unknownLabels.isNotEmpty()) {
        val codes = DietaryLabel.entries.joinToString { it.code }
        add(FieldError("dietaryLabels", FieldErrorCode.INVALID_DIETARY_LABEL, "Unknown dietary label \"${unknownLabels.first()}\". Use any of: $codes."))
    }
    listOf("prepMinutes" to prepMinutes, "cookMinutes" to cookMinutes, "totalMinutes" to totalMinutes)
        .forEach { (field, minutes) ->
            if (minutes != null && minutes < 0) {
                add(FieldError(field, FieldErrorCode.INVALID_TIME, "Time must be a whole number of minutes, 0 or more."))
            }
        }
    val sum = (prepMinutes ?: 0) + (cookMinutes ?: 0)
    if (totalMinutes != null && totalMinutes >= 0 && totalMinutes < sum) {
        add(FieldError("totalMinutes", FieldErrorCode.TOTAL_TIME_TOO_SHORT, "Total time can't be less than prep and cook time together ($sum minutes)."))
    }
    if (!isLanguageTag(language)) {
        add(FieldError("language", FieldErrorCode.INVALID_LANGUAGE, INVALID_LANGUAGE_MESSAGE))
    }
    source?.let { addAll(it.validate("source")) }
    relatedRecipes.forEachIndexed { index, related ->
        val path = "relatedRecipes[$index].id"
        if (related.id == id) {
            add(FieldError(path, FieldErrorCode.RELATED_TO_ITSELF, "A recipe can't be related to itself."))
        } else if (relatedRecipes.take(index).any { it.id == related.id }) {
            add(FieldError(path, FieldErrorCode.RELATED_TWICE, "A related recipe can only be listed once."))
        }
    }
}

/** Goes with [FieldErrorCode.INVALID_LANGUAGE]. */
const val INVALID_LANGUAGE_MESSAGE = "Language must be a code like \"en\" or \"pt-BR\"."

/** An http or https address with a host, and nothing that can't appear in a URL. */
private val WEB_URL = Regex("https?://[^\\s/?#]+[^\\s]*", RegexOption.IGNORE_CASE)

/**
 * True when [url] is a web address [validate] accepts for [RecipeSource.url]:
 * http or https with a host. The recipe form checks it before saving (RC-49).
 */
fun isWebUrl(url: String): Boolean = WEB_URL.matches(url)

/** [label] is the recipe's yield text, which older apps show instead of the parts. */
private fun YieldParts.validate(path: String, label: String?): List<FieldError> = buildList {
    if (label == null) {
        add(FieldError("yield", FieldErrorCode.YIELD_EMPTY, "A yield with an amount and an item needs its text too."))
    }
    if (!(amount.isFinite() && amount > 0)) {
        add(FieldError("$path.amount", FieldErrorCode.INVALID_QUANTITY, "Quantity must be a number greater than 0."))
    }
    if (singular == null && plural == null) {
        add(FieldError("$path.singular", FieldErrorCode.YIELD_EMPTY, "A yield's item needs a singular or a plural form."))
    }
    listOf("singular" to singular, "plural" to plural).forEach { (form, text) ->
        if (text != null && text.isBlank()) {
            add(FieldError("$path.$form", FieldErrorCode.YIELD_EMPTY, "A form of the yield's item can't be empty. Leave it out instead."))
        }
    }
}

private fun RecipeSource.validate(path: String): List<FieldError> = buildList {
    if (name.isNullOrBlank() && author.isNullOrBlank() && url.isNullOrBlank()) {
        add(FieldError(path, FieldErrorCode.SOURCE_EMPTY, "A source needs a name, an author or a URL. Leave it out otherwise."))
    }
    if (url != null && !isWebUrl(url)) {
        add(FieldError("$path.url", FieldErrorCode.INVALID_SOURCE_URL, "URL must be a web address starting with http:// or https://."))
    }
}

private fun Ingredient.validate(path: String): List<FieldError> = buildList {
    if (name.isBlank()) {
        add(FieldError("$path.name", FieldErrorCode.INGREDIENT_NAME_REQUIRED, "Name is required."))
    }
    if (quantity != null && !(quantity.isFinite() && quantity > 0)) {
        add(FieldError("$path.quantity", FieldErrorCode.INVALID_QUANTITY, "Quantity must be a number greater than 0."))
    }
    if (unit != null) {
        if (IngredientUnit.fromCode(unit) == null) {
            val codes = IngredientUnit.entries.joinToString { it.code }
            add(FieldError("$path.unit", FieldErrorCode.INVALID_UNIT, "Unknown unit \"$unit\". Use one of: $codes."))
        } else if (quantity == null) {
            add(FieldError("$path.unit", FieldErrorCode.UNIT_NEEDS_QUANTITY, "A unit needs a quantity."))
        }
    }
    if (recipeId != null && recipeId.isBlank()) {
        add(FieldError("$path.recipeId", FieldErrorCode.LINKED_RECIPE_ID_EMPTY, "A linked recipe needs an id. Leave it out for a plain ingredient."))
    }
    if (recipeVersion != null && (recipeId == null || recipeVersion < 1)) {
        add(FieldError("$path.recipeVersion", FieldErrorCode.INVALID_LINKED_VERSION, "A version to stay on needs a linked recipe and must be 1 or more."))
    }
    val unknownAllergens = allergens.filter { Allergen.fromCode(it) == null }
    if (unknownAllergens.isNotEmpty()) {
        val codes = Allergen.entries.joinToString { it.code }
        add(FieldError("$path.allergens", FieldErrorCode.INVALID_ALLERGEN, "Unknown allergen \"${unknownAllergens.first()}\". Use any of: $codes."))
    }
}
