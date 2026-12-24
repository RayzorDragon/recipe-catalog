package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.totalTimeMinutes
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.duration_hours
import recipecatalog.app.feature.recipes.generated.resources.duration_hours_minutes
import recipecatalog.app.feature.recipes.generated.resources.duration_hours_spoken
import recipecatalog.app.feature.recipes.generated.resources.duration_minutes
import recipecatalog.app.feature.recipes.generated.resources.duration_minutes_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_time_cook
import recipecatalog.app.feature.recipes.generated.resources.recipe_time_prep
import recipecatalog.app.feature.recipes.generated.resources.recipe_time_total

/**
 * "Prep 15 min  Cook 45 min  Total 1 hr": each time the recipe gives, then the
 * total ([totalTimeMinutes]). Items wrap onto a new line when they don't fit.
 * Screen readers hear the durations in words: "Total 1 hour". Shows nothing
 * when the recipe has no times.
 */
@Composable
fun RecipeTimesRow(recipe: Recipe, modifier: Modifier = Modifier) {
    val times = listOfNotNull(
        recipe.prepMinutes?.let { Res.string.recipe_time_prep to it },
        recipe.cookMinutes?.let { Res.string.recipe_time_cook to it },
        recipe.totalTimeMinutes()?.let { Res.string.recipe_time_total to it },
    )
    if (times.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)) {
        times.forEach { (label, minutes) -> TimeItem(label, minutes) }
    }
}

@Composable
private fun TimeItem(label: StringResource, minutes: Int) {
    val spoken = stringResource(label, durationText(minutes, spoken = true))
    Text(
        stringResource(label, durationText(minutes, spoken = false)),
        modifier = Modifier.semantics { contentDescription = spoken },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** "45 min", "1 hr" or "1 hr 30 min"; in words for screen readers: "1 hour 30 minutes". */
@Composable
internal fun durationText(minutes: Int, spoken: Boolean): String {
    val hours = minutes / 60
    val rest = minutes % 60
    val hoursText = pluralStringResource(if (spoken) Res.plurals.duration_hours_spoken else Res.plurals.duration_hours, hours, hours)
    val minutesText = pluralStringResource(if (spoken) Res.plurals.duration_minutes_spoken else Res.plurals.duration_minutes, rest, rest)
    return when {
        hours == 0 -> minutesText
        rest == 0 -> hoursText
        else -> stringResource(Res.string.duration_hours_minutes, hoursText, minutesText)
    }
}
