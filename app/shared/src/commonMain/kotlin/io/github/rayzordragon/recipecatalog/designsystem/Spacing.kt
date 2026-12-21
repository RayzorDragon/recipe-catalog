package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The spacing scale. Screens pick a step (`MaterialTheme.spacing.medium`)
 * instead of writing a number, so gaps stay consistent and can be tuned in
 * one place.
 */
@Immutable
data class Spacing(
    /** Between lines of one list, e.g. ingredients. */
    val extraSmall: Dp = 4.dp,
    /** Between related items, e.g. a step's number and its text. */
    val small: Dp = 8.dp,
    /** Screen edges and the gap between sections. */
    val medium: Dp = 16.dp,
    /** Around a lone message, e.g. an error with Retry. */
    val large: Dp = 24.dp,
    /**
     * Room left under the end of a list so a floating action button
     * (56 dp high, 16 dp from the edge) never covers its last item.
     */
    val floatingButtonClearance: Dp = 88.dp,
)

internal val LocalSpacing = staticCompositionLocalOf { Spacing() }

/** The current [Spacing], set by [RecipeCatalogTheme]. */
@Suppress("UnusedReceiverParameter") // Read like colorScheme and shapes: MaterialTheme.spacing.
val MaterialTheme.spacing: Spacing
    @Composable
    @ReadOnlyComposable
    get() = LocalSpacing.current
