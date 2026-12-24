package io.github.rayzordragon.recipecatalog.designsystem

import android.app.Activity
import android.app.UiModeManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Dark icons on the light theme's bars and light icons on the dark theme's.
 * On Android 12+ it also tells the system the user's choice, which the system
 * remembers and uses for the splash screen the next time the app starts.
 */
@Composable
actual fun SystemBarsAppearance(darkTheme: Boolean, followSystem: Boolean) {
    val view = LocalView.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        LaunchedEffect(followSystem, darkTheme) {
            val nightMode = when {
                followSystem -> UiModeManager.MODE_NIGHT_AUTO // For one app, "auto" is the phone's setting.
                darkTheme -> UiModeManager.MODE_NIGHT_YES
                else -> UiModeManager.MODE_NIGHT_NO
            }
            view.context.getSystemService(UiModeManager::class.java).setApplicationNightMode(nightMode)
        }
    }
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
}
