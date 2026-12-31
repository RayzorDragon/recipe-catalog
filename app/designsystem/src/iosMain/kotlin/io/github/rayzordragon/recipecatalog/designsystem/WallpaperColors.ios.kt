package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** iOS makes no colors from the wallpaper for apps. */
actual fun wallpaperColorsAvailable(): Boolean = false

@Composable
internal actual fun wallpaperColorScheme(darkTheme: Boolean): ColorScheme? = null
