package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

/**
 * The app's theme, shared by Android and iOS. Every screen gets its colors
 * from `MaterialTheme.colorScheme`, its text styles from
 * `MaterialTheme.typography`, its shapes from `MaterialTheme.shapes` and its
 * spacing from `MaterialTheme.spacing`; values are written only in this
 * package (ArchitectureTest checks it).
 *
 * @param darkTheme which scheme to use. The app root passes the user's
 * System/Light/Dark choice (RC-57); the default follows the phone.
 */
@Composable
fun RecipeCatalogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
    ) {
        CompositionLocalProvider(LocalSpacing provides Spacing(), content = content)
    }
}

/**
 * Material 3's baseline schemes. Both meet WCAG AA (RC-59): 4.5:1 for text and
 * 3:1 for icons and control outlines on every surface, which
 * `ColorContrastTest` checks. Brand colors replace them here, and only here,
 * once they are chosen (RC-109), and must pass that test; screens don't change.
 * Color never carries meaning alone: errors and warnings also say it in text.
 */
internal val LightColors: ColorScheme = lightColorScheme()
internal val DarkColors: ColorScheme = darkColorScheme()

/**
 * The type scale (RC-58): Material 3's baseline sizes in the phone's own font,
 * Roboto on Android and San Francisco on iOS. Sizes are in sp, so they follow
 * the user's text size setting (font scale on Android, Dynamic Type on iOS).
 * A brand font, if one is chosen, is set here and nowhere else.
 */
internal val AppTypography = Typography()

/** Corner rounding for cards, sheets and dialogs, smallest to largest. */
internal val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
