package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/**
 * Whether this phone can give the app colors made from its wallpaper
 * (Material You): Android 12 and later. Settings offers the choice only then
 * (RC-63).
 */
expect fun wallpaperColorsAvailable(): Boolean

/** The colors the phone made from its wallpaper, or null where it makes none ([wallpaperColorsAvailable]). */
@Composable
internal expect fun wallpaperColorScheme(darkTheme: Boolean): ColorScheme?

/**
 * These colors with the ones whose hue people learn to recognize taken from
 * [brand]: red for errors, and terracotta (tertiary) for the allergen box.
 */
internal fun ColorScheme.withFixedColorsOf(brand: ColorScheme): ColorScheme = copy(
    tertiary = brand.tertiary,
    onTertiary = brand.onTertiary,
    tertiaryContainer = brand.tertiaryContainer,
    onTertiaryContainer = brand.onTertiaryContainer,
    tertiaryFixed = brand.tertiaryFixed,
    tertiaryFixedDim = brand.tertiaryFixedDim,
    onTertiaryFixed = brand.onTertiaryFixed,
    onTertiaryFixedVariant = brand.onTertiaryFixedVariant,
    error = brand.error,
    onError = brand.onError,
    errorContainer = brand.errorContainer,
    onErrorContainer = brand.onErrorContainer,
)
