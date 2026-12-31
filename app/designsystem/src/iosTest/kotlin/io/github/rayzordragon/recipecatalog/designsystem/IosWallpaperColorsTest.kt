package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalTestApi::class)
class IosWallpaperColorsTest : ScreenTest() {

    @Test
    fun recipeCatalogTheme_matchWallpaperStoredAsOn_usesTheBrandColors() = runComposeUiTest {
        var colors: ColorScheme? = null

        setContent { RecipeCatalogTheme(darkTheme = false, matchWallpaper = true) { colors = MaterialTheme.colorScheme } }
        waitForIdle()

        assertEquals(LightColors, colors)
        assertFalse(wallpaperColorsAvailable())
    }
}
