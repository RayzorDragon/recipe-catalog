package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.IngredientUnit
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.shared.generated.resources.*

/**
 * One ingredient, e.g. "1 ¾ cups flour", "2 × acorn squash" or "salt, to
 * taste". Screen readers get the same line with fractions and units in words:
 * "1 and three quarters cups flour".
 */
@Composable
fun IngredientRow(ingredient: Ingredient, modifier: Modifier = Modifier) {
    val spoken = ingredientText(ingredient, spoken = true)
    Text(
        ingredientText(ingredient, spoken = false),
        modifier = modifier.semantics { contentDescription = spoken },
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun ingredientText(ingredient: Ingredient, spoken: Boolean): String {
    val quantity = ingredient.quantity
    val unit = ingredient.unit
    val line = when {
        quantity == null -> ingredient.name
        unit == null -> stringResource(
            if (spoken) Res.string.ingredient_counted_spoken else Res.string.ingredient_counted,
            quantityText(quantity, spoken),
            ingredient.name,
        )
        else -> stringResource(
            Res.string.ingredient_measured,
            quantityText(quantity, spoken),
            unitText(unit, quantity, spoken),
            ingredient.name,
        )
    }
    val note = ingredient.note
    return if (note.isNullOrBlank()) line else stringResource(Res.string.ingredient_with_note, line, note)
}

@Composable
private fun quantityText(quantity: Double, spoken: Boolean): String {
    val shown = displayQuantity(quantity)
    if (!spoken || shown !is DisplayQuantity.Mixed || shown.fraction == null) return shown.text()
    val words = stringResource(shown.fraction.words())
    return if (shown.whole == 0) words else stringResource(Res.string.quantity_spoken_mixed, shown.whole.toString(), words)
}

/** The unit's short name ("tbsp"), or for screen readers its full name ("tablespoons"). */
@Composable
private fun unitText(code: String, quantity: Double, spoken: Boolean): String {
    // A unit added on the server after this app was built: show its code.
    val unit = IngredientUnit.fromCode(code) ?: return code
    val count = if (takesPluralUnit(quantity)) 2 else 1
    return pluralStringResource(if (spoken) unit.spokenName() else unit.shortName(), count)
}

private fun Fraction.words() = when (this) {
    Fraction.ONE_EIGHTH -> Res.string.fraction_one_eighth
    Fraction.ONE_QUARTER -> Res.string.fraction_one_quarter
    Fraction.ONE_THIRD -> Res.string.fraction_one_third
    Fraction.THREE_EIGHTHS -> Res.string.fraction_three_eighths
    Fraction.ONE_HALF -> Res.string.fraction_one_half
    Fraction.FIVE_EIGHTHS -> Res.string.fraction_five_eighths
    Fraction.TWO_THIRDS -> Res.string.fraction_two_thirds
    Fraction.THREE_QUARTERS -> Res.string.fraction_three_quarters
    Fraction.SEVEN_EIGHTHS -> Res.string.fraction_seven_eighths
}

private fun IngredientUnit.shortName(): PluralStringResource = when (this) {
    IngredientUnit.GRAM -> Res.plurals.unit_g
    IngredientUnit.KILOGRAM -> Res.plurals.unit_kg
    IngredientUnit.MILLILITER -> Res.plurals.unit_ml
    IngredientUnit.LITER -> Res.plurals.unit_l
    IngredientUnit.TEASPOON -> Res.plurals.unit_tsp
    IngredientUnit.TABLESPOON -> Res.plurals.unit_tbsp
    IngredientUnit.CUP -> Res.plurals.unit_cup
    IngredientUnit.OUNCE -> Res.plurals.unit_oz
    IngredientUnit.POUND -> Res.plurals.unit_lb
    IngredientUnit.PINCH -> Res.plurals.unit_pinch
}

private fun IngredientUnit.spokenName(): PluralStringResource = when (this) {
    IngredientUnit.GRAM -> Res.plurals.unit_g_spoken
    IngredientUnit.KILOGRAM -> Res.plurals.unit_kg_spoken
    IngredientUnit.MILLILITER -> Res.plurals.unit_ml_spoken
    IngredientUnit.LITER -> Res.plurals.unit_l_spoken
    IngredientUnit.TEASPOON -> Res.plurals.unit_tsp_spoken
    IngredientUnit.TABLESPOON -> Res.plurals.unit_tbsp_spoken
    IngredientUnit.CUP -> Res.plurals.unit_cup_spoken
    IngredientUnit.OUNCE -> Res.plurals.unit_oz_spoken
    IngredientUnit.POUND -> Res.plurals.unit_lb_spoken
    IngredientUnit.PINCH -> Res.plurals.unit_pinch_spoken
}
