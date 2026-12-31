package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.rayzordragon.recipecatalog.Allergen
import io.github.rayzordragon.recipecatalog.DietaryLabel
import io.github.rayzordragon.recipecatalog.LabelConflict
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.inAllergenOrder
import io.github.rayzordragon.recipecatalog.inLabelOrder
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.ic_check
import recipecatalog.app.feature.recipes.generated.resources.ic_dietary_label
import recipecatalog.app.feature.recipes.generated.resources.ic_expand_more
import recipecatalog.app.feature.recipes.generated.resources.ic_warning
import recipecatalog.app.feature.recipes.generated.resources.label_conflict_line
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergen_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergen_suggestion
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergen_suggestion_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergens_add
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergens_add_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergens_flagged
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_allergens_flagged_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_collapsed
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_details_expanded

/**
 * The allergens of an ingredient row (RC-52): a button that names the flagged
 * ones and opens the whole list as chips, and a chip for each [suggested] one
 * ("Contains milk?"), which flags it when tapped and does nothing until then.
 *
 * @param number the row's number, which screen readers hear with every button.
 * @param onAllergenClick flags the allergen with this code, or takes the flag off.
 */
@Composable
internal fun IngredientAllergens(
    draft: IngredientDraft,
    number: String,
    suggested: List<String>,
    onAllergenClick: (code: String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    if (suggested.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
            suggested.forEach { code ->
                val name = allergenText(code)
                val spoken = stringResource(Res.string.new_recipe_allergen_suggestion_spoken, number, name)
                SuggestionChip(
                    onClick = { onAllergenClick(code) },
                    label = { SpokenLabel(stringResource(Res.string.new_recipe_allergen_suggestion, name), spoken) },
                )
            }
        }
    }
    val flagged = if (draft.allergens.isEmpty()) null else allergenListText(draft.allergens)
    val spoken = if (flagged == null) {
        stringResource(Res.string.new_recipe_allergens_add_spoken, number)
    } else {
        stringResource(Res.string.new_recipe_allergens_flagged_spoken, number, flagged)
    }
    val state = stringResource(if (expanded) Res.string.new_recipe_details_expanded else Res.string.new_recipe_details_collapsed)
    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.semantics { stateDescription = state }) {
        Text(
            if (flagged == null) stringResource(Res.string.new_recipe_allergens_add) else stringResource(Res.string.new_recipe_allergens_flagged, flagged),
            Modifier.weight(1f, fill = false).semantics { contentDescription = spoken },
        )
        Icon(
            painterResource(Res.drawable.ic_expand_more),
            contentDescription = null,
            modifier = Modifier.padding(start = MaterialTheme.spacing.small).rotate(if (expanded) 180f else 0f),
        )
    }
    if (expanded) {
        // A flagged code this app doesn't know is listed too, so it can be taken off.
        ChoiceChips((Allergen.entries.map(Allergen::code) + draft.allergens).inAllergenOrder(), draft.allergens, onAllergenClick) { code ->
            val name = allergenText(code)
            SpokenLabel(name, stringResource(Res.string.new_recipe_allergen_spoken, number, name))
        }
    }
}

/**
 * The recipe's dietary labels to pick from (RC-52), and under them a warning
 * for each one the ingredients contradict, for as long as they do. The
 * warning is only that: the recipe can still be saved.
 */
@Composable
internal fun DietaryLabelEditor(
    selected: List<String>,
    conflicts: List<LabelConflict>,
    onLabelClick: (code: String) -> Unit,
) {
    ChoiceChips((DietaryLabel.entries.map(DietaryLabel::code) + selected).inLabelOrder(), selected, onLabelClick, Res.drawable.ic_dietary_label) { code ->
        Text(dietaryLabelText(code))
    }
    conflicts.forEach { conflict ->
        IconBadge(
            Res.drawable.ic_warning,
            stringResource(
                Res.string.label_conflict_line,
                dietaryLabelText(conflict.label.code),
                allergenListText(conflict.allergens.map(Allergen::code)),
            ),
            MaterialTheme.typography.bodyMedium,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** A chip per code, any number of them [selected]. A selected one has a check mark as well as its color. */
@Composable
private fun ChoiceChips(
    codes: List<String>,
    selected: List<String>,
    onClick: (code: String) -> Unit,
    icon: DrawableResource? = null,
    label: @Composable (code: String) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        codes.forEach { code ->
            val shownIcon = if (code in selected) Res.drawable.ic_check else icon
            FilterChip(
                selected = code in selected,
                onClick = { onClick(code) },
                label = { label(code) },
                leadingIcon = shownIcon?.let {
                    { Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                },
            )
        }
    }
}
