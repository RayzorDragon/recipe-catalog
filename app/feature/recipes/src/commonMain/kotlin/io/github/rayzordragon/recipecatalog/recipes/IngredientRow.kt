package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.displayQuantity
import io.github.rayzordragon.recipecatalog.DisplayQuantity
import io.github.rayzordragon.recipecatalog.Fraction
import io.github.rayzordragon.recipecatalog.pluralCount
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.IngredientUnit
import io.github.rayzordragon.recipecatalog.platform.LocalNumberFormat
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.*

/**
 * One ingredient, e.g. "1 ¾ cups flour", "2 × acorn squash" or "salt, to
 * taste". Screen readers get the same line with fractions and units in words:
 * "1 and three quarters cups flour".
 *
 * With [onOpenRecipe], the ingredient is made from another recipe (RC-30):
 * the line is styled as a link, tapping it calls [onOpenRecipe], and screen
 * readers hear "…, linked recipe" with the action "Open recipe".
 */
@Composable
fun IngredientRow(ingredient: Ingredient, modifier: Modifier = Modifier, onOpenRecipe: (() -> Unit)? = null) {
    val spoken = ingredientText(ingredient, spoken = true)
    val text = ingredientText(ingredient, spoken = false)
    if (onOpenRecipe == null) {
        Text(text, modifier = modifier.semantics { contentDescription = spoken }, style = MaterialTheme.typography.bodyLarge)
    } else {
        val linkedSpoken = stringResource(Res.string.ingredient_linked_spoken, spoken)
        RecipeLink(text, onOpenRecipe, modifier.semantics { contentDescription = linkedSpoken })
    }
}

/**
 * [text] styled as a link that opens another recipe: a linked ingredient, a
 * "Used in" entry or a related recipe. At least the minimum touch target tall, focusable with a
 * keyboard or switch, and announced with the action "Open recipe".
 */
@Composable
internal fun RecipeLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClickLabel = stringResource(Res.string.open_recipe_action), role = Role.Button, onClick = onClick),
        style = MaterialTheme.typography.bodyLarge.copy(textDecoration = TextDecoration.Underline),
        color = MaterialTheme.colorScheme.primary,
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
            quantityText(quantity, unit = null, spoken),
            ingredient.name,
        )
        else -> stringResource(
            Res.string.ingredient_measured,
            quantityText(quantity, unit, spoken),
            unitText(unit, quantity, spoken),
            ingredient.name,
        )
    }
    val note = ingredient.note
    return if (note.isNullOrBlank()) line else stringResource(Res.string.ingredient_with_note, line, note)
}

/** "1 ¾", or for screen readers "1 and three quarters". [unit] is an [IngredientUnit.code] or null. */
@Composable
internal fun quantityText(quantity: Double, unit: String?, spoken: Boolean): String {
    val shown = displayQuantity(quantity, unit)
    val fraction = (shown as? DisplayQuantity.Mixed)?.fraction
    if (!spoken || fraction == null) return shown.text(LocalNumberFormat.current)
    val words = stringResource(fraction.words())
    return if (shown.whole == 0) words else stringResource(Res.string.quantity_spoken_mixed, shown.whole.toString(), words)
}

/** The unit's short name ("tbsp"), or for screen readers its full name ("tablespoons"). */
@Composable
private fun unitText(code: String, quantity: Double, spoken: Boolean): String {
    // A unit added on the server after this app was built: show its code.
    val unit = IngredientUnit.fromCode(code) ?: return code
    return pluralStringResource(if (spoken) unit.spokenName() else unit.shortName(), pluralCount(quantity, code))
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

internal fun IngredientUnit.spokenName(): PluralStringResource = when (this) {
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
