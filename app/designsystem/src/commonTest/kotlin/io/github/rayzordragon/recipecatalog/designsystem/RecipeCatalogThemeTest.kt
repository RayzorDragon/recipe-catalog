package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

@OptIn(ExperimentalTestApi::class)
class RecipeCatalogThemeTest : ScreenTest() {

    @Test
    fun recipeCatalogTheme_lightTheme_providesLightColors() = runComposeUiTest {
        var colors: ColorScheme? = null

        setContent { RecipeCatalogTheme(darkTheme = false) { colors = MaterialTheme.colorScheme } }

        assertEquals(LightColors, colors)
    }

    @Test
    fun recipeCatalogTheme_darkTheme_providesDarkColors() = runComposeUiTest {
        var colors: ColorScheme? = null

        setContent { RecipeCatalogTheme(darkTheme = true) { colors = MaterialTheme.colorScheme } }

        assertEquals(DarkColors, colors)
        assertNotEquals(LightColors.surface, DarkColors.surface)
    }

    @Test
    fun withFixedColorsOf_wallpaperScheme_changesOnlyErrorAndTertiary() {
        val wallpaper = RecordedWallpaperSchemes.first().light

        val colors = wallpaper.withFixedColorsOf(LightColors)

        assertEquals(LightColors.error, colors.error)
        assertEquals(LightColors.onError, colors.onError)
        assertEquals(LightColors.errorContainer, colors.errorContainer)
        assertEquals(LightColors.onErrorContainer, colors.onErrorContainer)
        assertEquals(LightColors.tertiary, colors.tertiary)
        assertEquals(LightColors.onTertiary, colors.onTertiary)
        assertEquals(LightColors.tertiaryContainer, colors.tertiaryContainer)
        assertEquals(LightColors.onTertiaryContainer, colors.onTertiaryContainer)
        assertEquals(wallpaper.primary, colors.primary)
        assertEquals(wallpaper.secondaryContainer, colors.secondaryContainer)
        assertEquals(wallpaper.surface, colors.surface)
    }

    @Test
    fun recipeCatalogTheme_anyMode_providesSharedTypographyShapesAndSpacing() = runComposeUiTest {
        var typography: Typography? = null
        var shapes: Shapes? = null
        var spacing: Spacing? = null

        setContent {
            RecipeCatalogTheme(darkTheme = true) {
                typography = MaterialTheme.typography
                shapes = MaterialTheme.shapes
                spacing = MaterialTheme.spacing
            }
        }

        assertEquals(AppTypography, typography)
        assertEquals(AppShapes, shapes)
        assertEquals(Spacing(), spacing)
    }
}
