package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.ui.graphics.toArgb
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The launch screens' background colors are copies of the theme's, because the
 * system draws them before shared code runs (ADR 1, RC-61). If this fails after
 * a theme change, copy the new background into the file it names.
 */
class LaunchBackgroundTest {

    private val app = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }
        .resolve("app")

    @Test
    fun androidLaunchColors_lightAndDark_matchTheTheme() {
        val colors = listOf("values", "values-night").map { folder ->
            val xml = app.resolve("androidApp/src/main/res/$folder/launch_colors.xml").readText()
            Regex("""name="launch_background">(#\w{6})<""").find(xml)?.groupValues?.get(1)
        }

        assertEquals(themeBackgrounds, colors)
    }

    @Test
    fun iosLaunchColorSet_lightAndDark_matchesTheTheme() {
        val json = app.resolve("iosApp/iosApp/Assets.xcassets/LaunchBackground.colorset/Contents.json").readText()

        val byAppearance = json.split("\"idiom\"").dropLast(1).associate { entry ->
            val hex = listOf("red", "green", "blue").joinToString("", prefix = "#") { channel ->
                Regex(""""$channel" : "0x(\w{2})"""").find(entry)?.groupValues?.get(1).orEmpty()
            }
            ("\"dark\"" in entry) to hex
        }

        assertEquals(themeBackgrounds, listOf(byAppearance[false], byAppearance[true]))
    }

    private val themeBackgrounds: List<String?> = listOf(LightColors, DarkColors).map { scheme ->
        "#" + scheme.background.toArgb().toUInt().toString(16).uppercase().drop(2)
    }
}
