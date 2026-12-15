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
 * form (RC-13) can run the same checks before sending.
 */
fun Recipe.validate(): List<FieldError> = buildList {
    ingredients.forEachIndexed { index, ingredient -> addAll(ingredient.validate("ingredients[$index]")) }
    if (steps.isEmpty()) {
        add(FieldError("steps", "At least one step is required."))
    }
    steps.forEachIndexed { index, step ->
        if (step.isBlank()) add(FieldError("steps[$index]", "A step can't be empty."))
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
}
