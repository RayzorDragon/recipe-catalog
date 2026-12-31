package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import io.github.rayzordragon.recipecatalog.Allergen
import io.github.rayzordragon.recipecatalog.DietaryLabel
import io.github.rayzordragon.recipecatalog.LabelConflict
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.containedAllergens
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.inLabelOrder
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.allergen_eggs
import recipecatalog.app.feature.recipes.generated.resources.allergen_fish
import recipecatalog.app.feature.recipes.generated.resources.allergen_list_pair
import recipecatalog.app.feature.recipes.generated.resources.allergen_milk
import recipecatalog.app.feature.recipes.generated.resources.allergen_peanuts
import recipecatalog.app.feature.recipes.generated.resources.allergen_sesame
import recipecatalog.app.feature.recipes.generated.resources.allergen_shellfish
import recipecatalog.app.feature.recipes.generated.resources.allergen_soy
import recipecatalog.app.feature.recipes.generated.resources.allergen_tree_nuts
import recipecatalog.app.feature.recipes.generated.resources.allergen_wheat
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_dairy_free
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_gluten_free
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_nut_free
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_vegan
import recipecatalog.app.feature.recipes.generated.resources.dietary_label_vegetarian
import recipecatalog.app.feature.recipes.generated.resources.ic_dietary_label
import recipecatalog.app.feature.recipes.generated.resources.ic_warning
import recipecatalog.app.feature.recipes.generated.resources.label_conflict_line
import recipecatalog.app.feature.recipes.generated.resources.label_conflict_save
import recipecatalog.app.feature.recipes.generated.resources.label_conflict_title
import recipecatalog.app.feature.recipes.generated.resources.recipe_allergens_note
import recipecatalog.app.feature.recipes.generated.resources.recipe_contains
import recipecatalog.app.feature.recipes.generated.resources.recipe_form_leave_keep_editing

/** True when [AllergenInfo] has something to show for this recipe. */
internal fun Recipe.hasAllergenInfo(): Boolean = dietaryLabels.isNotEmpty() || containedAllergens().isNotEmpty()

/**
 * The recipe's dietary labels and a "Contains: milk, eggs" summary of its
 * ingredients' allergens, linked recipes included (RC-31), with a note that
 * cooks enter both and nobody guarantees them. Each has an icon and text, so
 * neither relies on color. A recipe with no flagged allergens says nothing
 * about them: it may only mean that nobody flagged any.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AllergenInfo(recipe: Recipe, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        if (recipe.dietaryLabels.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
            ) {
                recipe.dietaryLabels.inLabelOrder().forEach { code ->
                    IconBadge(
                        Res.drawable.ic_dietary_label,
                        dietaryLabelText(code),
                        MaterialTheme.typography.labelLarge,
                        colors.secondaryContainer,
                        colors.onSecondaryContainer,
                    )
                }
            }
        }
        val allergens = recipe.containedAllergens()
        if (allergens.isNotEmpty()) {
            IconBadge(
                Res.drawable.ic_warning,
                stringResource(Res.string.recipe_contains, allergenListText(allergens)),
                MaterialTheme.typography.bodyLarge,
                colors.tertiaryContainer,
                colors.onTertiaryContainer,
                Modifier.fillMaxWidth(),
            )
        }
        Text(
            stringResource(Res.string.recipe_allergens_note),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

/** An icon and [text] on a colored background. The icon is decorative: the text says it all. */
@Composable
internal fun IconBadge(
    icon: DrawableResource,
    text: String,
    style: TextStyle,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Surface(modifier, shape = MaterialTheme.shapes.small, color = container, contentColor = content) {
        Row(
            Modifier.padding(MaterialTheme.spacing.small),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), contentDescription = null)
            Text(text, style = style)
        }
    }
}

/**
 * Warns, when saving, that the ingredients contradict the recipe's dietary
 * labels, such as vegan with eggs (RC-31 AC2). The cook decides: save it
 * anyway, or go back to the form.
 */
@Composable
internal fun LabelConflictDialog(conflicts: List<LabelConflict>, onSaveAnyway: () -> Unit, onKeepEditing: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        icon = { Icon(painterResource(Res.drawable.ic_warning), contentDescription = null) },
        title = { Text(stringResource(Res.string.label_conflict_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
                conflicts.forEach { conflict ->
                    Text(
                        stringResource(
                            Res.string.label_conflict_line,
                            dietaryLabelText(conflict.label.code),
                            allergenListText(conflict.allergens.map(Allergen::code)),
                        ),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSaveAnyway) { Text(stringResource(Res.string.label_conflict_save)) }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) { Text(stringResource(Res.string.recipe_form_leave_keep_editing)) }
        },
    )
}

/** The dietary label's name, or its [code] when it was added after this app was built. */
@Composable
internal fun dietaryLabelText(code: String): String = when (DietaryLabel.fromCode(code)) {
    null -> code
    DietaryLabel.VEGAN -> stringResource(Res.string.dietary_label_vegan)
    DietaryLabel.VEGETARIAN -> stringResource(Res.string.dietary_label_vegetarian)
    DietaryLabel.GLUTEN_FREE -> stringResource(Res.string.dietary_label_gluten_free)
    DietaryLabel.DAIRY_FREE -> stringResource(Res.string.dietary_label_dairy_free)
    DietaryLabel.NUT_FREE -> stringResource(Res.string.dietary_label_nut_free)
}

/** "milk, eggs, wheat". Joined two at a time, so a language can write its lists its own way. */
@Composable
internal fun allergenListText(codes: List<String>): String {
    var text = allergenText(codes.first())
    codes.drop(1).forEach { code -> text = stringResource(Res.string.allergen_list_pair, text, allergenText(code)) }
    return text
}

/** The allergen's name, or its [code] when it was added after this app was built. */
@Composable
internal fun allergenText(code: String): String = when (Allergen.fromCode(code)) {
    null -> code
    Allergen.MILK -> stringResource(Res.string.allergen_milk)
    Allergen.EGGS -> stringResource(Res.string.allergen_eggs)
    Allergen.FISH -> stringResource(Res.string.allergen_fish)
    Allergen.SHELLFISH -> stringResource(Res.string.allergen_shellfish)
    Allergen.TREE_NUTS -> stringResource(Res.string.allergen_tree_nuts)
    Allergen.PEANUTS -> stringResource(Res.string.allergen_peanuts)
    Allergen.WHEAT -> stringResource(Res.string.allergen_wheat)
    Allergen.SOY -> stringResource(Res.string.allergen_soy)
    Allergen.SESAME -> stringResource(Res.string.allergen_sesame)
}
