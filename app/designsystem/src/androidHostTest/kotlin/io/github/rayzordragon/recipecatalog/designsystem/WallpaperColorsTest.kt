package io.github.rayzordragon.recipecatalog.designsystem

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.core.app.ApplicationProvider
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Colors from the wallpaper, on Android 12 and later (RC-63). */
@OptIn(ExperimentalTestApi::class)
class WallpaperColorsTest : ScreenTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun recipeCatalogTheme_matchWallpaper_usesItsColorsInLightAndDark() = runComposeUiTest {
        var darkTheme by mutableStateOf(false)
        var colors: ColorScheme? = null
        setContent { RecipeCatalogTheme(darkTheme, matchWallpaper = true) { colors = MaterialTheme.colorScheme } }
        waitForIdle()
        val light = colors

        darkTheme = true
        waitForIdle()

        assertEquals(dynamicLightColorScheme(context).primary, light?.primary)
        assertEquals(dynamicDarkColorScheme(context).primary, colors?.primary)
        assertNotEquals(LightColors.primary, light?.primary)
        assertNotEquals(DarkColors.primary, colors?.primary)
    }

    @Test
    fun recipeCatalogTheme_matchWallpaper_keepsTheErrorAndAllergenColors() = runComposeUiTest {
        var colors: ColorScheme? = null

        setContent { RecipeCatalogTheme(darkTheme = false, matchWallpaper = true) { colors = MaterialTheme.colorScheme } }
        waitForIdle()

        assertEquals(LightColors.error, colors?.error)
        assertEquals(LightColors.errorContainer, colors?.errorContainer)
        assertEquals(LightColors.tertiaryContainer, colors?.tertiaryContainer)
        assertEquals(LightColors.onTertiaryContainer, colors?.onTertiaryContainer)
    }

    @Test
    fun recipeCatalogTheme_wallpaperSwitchedOn_changesAtOnce() = runComposeUiTest {
        var matchWallpaper by mutableStateOf(false)
        var colors: ColorScheme? = null
        setContent { RecipeCatalogTheme(darkTheme = false, matchWallpaper) { colors = MaterialTheme.colorScheme } }
        waitForIdle()
        val before = colors

        matchWallpaper = true
        waitForIdle()

        assertEquals(LightColors, before)
        assertEquals(dynamicLightColorScheme(context).surface, colors?.surface)
    }

    @Test
    @Config(sdk = [30])
    fun recipeCatalogTheme_matchWallpaperOnAndroid11_usesTheBrandColors() = runComposeUiTest {
        var colors: ColorScheme? = null

        setContent { RecipeCatalogTheme(darkTheme = false, matchWallpaper = true) { colors = MaterialTheme.colorScheme } }
        waitForIdle()

        assertEquals(LightColors, colors)
        assertFalse(wallpaperColorsAvailable())
    }

    @Test
    fun wallpaperColorsAvailable_android12OrLater_isTrue() {
        val available = wallpaperColorsAvailable()

        assertTrue(available)
    }
}
