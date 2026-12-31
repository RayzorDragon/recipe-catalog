package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The web page of a shared recipe (RC-44) has its own copy of the theme's
 * colors, because the server doesn't depend on the app. If this fails, run
 * design/colors/generate.py, which writes both.
 */
class SharedPageColorsTest {

    private val css = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }
        .resolve("server/src/main/resources/web/shared-recipe.css")
        .readText()

    @Test
    fun sharedPageColors_lightAndDark_matchTheTheme() {
        val (light, dark) = css.substringBefore("/* End of generated colors. */").split("@media")

        val colors = listOf(light, dark).map { part ->
            Regex("""--(\w+): (#\w{6});""").findAll(part).associate { it.groupValues[1] to it.groupValues[2] }
        }

        assertEquals(listOf(LightColors, DarkColors).map { scheme ->
            mapOf(
                "background" to scheme.background,
                "onBackground" to scheme.onBackground,
                "onSurfaceVariant" to scheme.onSurfaceVariant,
                "primary" to scheme.primary,
                "secondaryContainer" to scheme.secondaryContainer,
                "onSecondaryContainer" to scheme.onSecondaryContainer,
                "tertiaryContainer" to scheme.tertiaryContainer,
                "onTertiaryContainer" to scheme.onTertiaryContainer,
                "outlineVariant" to scheme.outlineVariant,
            ).mapValues { hex(it.value) }
        }, colors)
    }

    private fun hex(color: Color) = "#" + color.toArgb().toUInt().toString(16).uppercase().drop(2)
}
