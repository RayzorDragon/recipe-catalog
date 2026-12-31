package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * WCAG AA contrast for both color schemes, and for wallpaper colors (RC-59): 4.5:1 for text, 3:1 for
 * large text, icons and the borders that show a control's shape. The pairs are
 * the ones Material components and our screens put together. If one is too low
 * after a color change, fix the palette in design/colors (RC-109).
 */
class ColorContrastTest {

    @Test
    fun textColors_lightScheme_reachFourAndAHalfToOne() {
        val tooLow = below(TEXT_MINIMUM, textPairs(LightColors))

        assertEquals(emptyList(), tooLow)
    }

    @Test
    fun textColors_darkScheme_reachFourAndAHalfToOne() {
        val tooLow = below(TEXT_MINIMUM, textPairs(DarkColors))

        assertEquals(emptyList(), tooLow)
    }

    @Test
    fun iconAndBorderColors_lightScheme_reachThreeToOne() {
        val tooLow = below(LARGE_MINIMUM, graphicPairs(LightColors))

        assertEquals(emptyList(), tooLow)
    }

    @Test
    fun iconAndBorderColors_darkScheme_reachThreeToOne() {
        val tooLow = below(LARGE_MINIMUM, graphicPairs(DarkColors))

        assertEquals(emptyList(), tooLow)
    }

    // Wallpaper colors with the brand's error and allergen colors laid over them (RC-63).

    @Test
    fun textColors_wallpaperSchemes_reachFourAndAHalfToOne() {
        val tooLow = wallpaperSchemes().mapValues { (_, scheme) -> below(TEXT_MINIMUM, textPairs(scheme)) }

        assertEquals(emptyMap(), tooLow.filterValues { it.isNotEmpty() })
    }

    @Test
    fun iconAndBorderColors_wallpaperSchemes_reachThreeToOne() {
        val tooLow = wallpaperSchemes().mapValues { (_, scheme) -> below(LARGE_MINIMUM, graphicPairs(scheme)) }

        assertEquals(emptyMap(), tooLow.filterValues { it.isNotEmpty() })
    }

    @Test
    fun contrastRatio_blackOnWhite_isTwentyOneToOne() {
        val ratio = contrastRatio(Color.Black, Color.White)

        assertTrue(ratio in 20.99..21.01, "was $ratio")
    }

    private fun wallpaperSchemes(): Map<String, ColorScheme> = RecordedWallpaperSchemes.flatMap {
        listOf(
            "${it.name}, light" to it.light.withFixedColorsOf(LightColors),
            "${it.name}, dark" to it.dark.withFixedColorsOf(DarkColors),
        )
    }.toMap()

    private class ColorPair(val name: String, val foreground: Color, val background: Color)

    private fun below(minimum: Double, pairs: List<ColorPair>): List<String> =
        pairs.mapNotNull { pair ->
            val ratio = contrastRatio(pair.foreground, pair.background)
            if (ratio < minimum) "${pair.name}: ${ratio.toString().take(4)}:1" else null
        }

    /** Text, and the colors used as text: links, error messages, buttons. */
    private fun textPairs(c: ColorScheme): List<ColorPair> {
        val surfaces = surfaces(c)
        return buildList {
            for ((name, surface) in surfaces) {
                add(ColorPair("onSurface on $name", c.onSurface, surface))
                add(ColorPair("onSurfaceVariant on $name", c.onSurfaceVariant, surface))
                add(ColorPair("primary on $name", c.primary, surface))
                add(ColorPair("error on $name", c.error, surface))
            }
            add(ColorPair("onBackground on background", c.onBackground, c.background))
            add(ColorPair("onPrimary on primary", c.onPrimary, c.primary))
            add(ColorPair("onPrimaryContainer on primaryContainer", c.onPrimaryContainer, c.primaryContainer))
            add(ColorPair("onSecondary on secondary", c.onSecondary, c.secondary))
            add(ColorPair("onSecondaryContainer on secondaryContainer", c.onSecondaryContainer, c.secondaryContainer))
            add(ColorPair("onTertiary on tertiary", c.onTertiary, c.tertiary))
            add(ColorPair("onTertiaryContainer on tertiaryContainer", c.onTertiaryContainer, c.tertiaryContainer))
            add(ColorPair("onError on error", c.onError, c.error))
            add(ColorPair("onErrorContainer on errorContainer", c.onErrorContainer, c.errorContainer))
            add(ColorPair("inverseOnSurface on inverseSurface", c.inverseOnSurface, c.inverseSurface))
            add(ColorPair("inversePrimary on inverseSurface", c.inversePrimary, c.inverseSurface))
        }
    }

    /** Icons and the outlines of fields, chips and buttons. */
    private fun graphicPairs(c: ColorScheme): List<ColorPair> =
        surfaces(c).flatMap { (name, surface) ->
            listOf(
                ColorPair("outline on $name", c.outline, surface),
                ColorPair("onSurfaceVariant on $name", c.onSurfaceVariant, surface),
                ColorPair("primary on $name", c.primary, surface),
                ColorPair("error on $name", c.error, surface),
            )
        }

    /** Every background screens, cards, dialogs, menus and sheets use. */
    private fun surfaces(c: ColorScheme): List<kotlin.Pair<String, Color>> = listOf(
        "surface" to c.surface,
        "surfaceContainerLowest" to c.surfaceContainerLowest,
        "surfaceContainerLow" to c.surfaceContainerLow,
        "surfaceContainer" to c.surfaceContainer,
        "surfaceContainerHigh" to c.surfaceContainerHigh,
        "surfaceContainerHighest" to c.surfaceContainerHighest,
        "surfaceDim" to c.surfaceDim,
        "surfaceBright" to c.surfaceBright,
    )

    /** WCAG's ratio of relative luminances, 1:1 to 21:1. */
    private fun contrastRatio(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private companion object {
        const val TEXT_MINIMUM = 4.5
        const val LARGE_MINIMUM = 3.0
    }
}
