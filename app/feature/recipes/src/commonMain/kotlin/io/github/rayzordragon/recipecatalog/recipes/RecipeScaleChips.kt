package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.ic_check
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_double
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_double_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_half
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_half_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_one
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_one_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_triple
import recipecatalog.app.feature.recipes.generated.resources.recipe_scale_triple_spoken

/**
 * One chip per batch size: ½×, 1×, 2×, 3× (RC-26). The selected one has a
 * check mark as well as its colour. Screen readers hear the size in words
 * ("Double batch") and whether it's selected. Wraps onto a second line at
 * large text sizes.
 */
@Composable
internal fun RecipeScaleChips(selected: RecipeScale, onSelect: (RecipeScale) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        RecipeScale.entries.forEach { scale ->
            val isSelected = scale == selected
            val spoken = stringResource(scale.spokenLabel())
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(scale) },
                label = { Text(stringResource(scale.label()), Modifier.clearAndSetSemantics {}) },
                modifier = Modifier.semantics { contentDescription = spoken },
                leadingIcon = if (isSelected) {
                    {
                        // Decorative: screen readers already hear that the chip is selected.
                        Icon(
                            painterResource(Res.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

private fun RecipeScale.label(): StringResource = when (this) {
    RecipeScale.HALF -> Res.string.recipe_scale_half
    RecipeScale.ONE -> Res.string.recipe_scale_one
    RecipeScale.DOUBLE -> Res.string.recipe_scale_double
    RecipeScale.TRIPLE -> Res.string.recipe_scale_triple
}

private fun RecipeScale.spokenLabel(): StringResource = when (this) {
    RecipeScale.HALF -> Res.string.recipe_scale_half_spoken
    RecipeScale.ONE -> Res.string.recipe_scale_one_spoken
    RecipeScale.DOUBLE -> Res.string.recipe_scale_double_spoken
    RecipeScale.TRIPLE -> Res.string.recipe_scale_triple_spoken
}
