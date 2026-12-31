package io.github.rayzordragon.recipecatalog.designsystem

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
actual fun wallpaperColorsAvailable(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
internal actual fun wallpaperColorScheme(darkTheme: Boolean): ColorScheme? {
    if (!wallpaperColorsAvailable()) return null
    val context = LocalContext.current
    // A new wallpaper changes the system's color resources, which comes with a new configuration.
    return remember(context, LocalConfiguration.current, darkTheme) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
}
