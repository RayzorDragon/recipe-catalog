package io.github.rayzordragon.recipecatalog

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.designsystem.DarkColors
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AppContentTest : ScreenTest() {

    @Test
    fun appContent_themeNotReadYet_holdsTheContentBack() = runComposeUiTest {
        setContent { AppContent(darkTheme = false, themeKnown = false) { Text("Recipes") } }

        waitForIdle()

        onNodeWithText("Recipes").assertDoesNotExist()
    }

    @Test
    fun appContent_darkThemeKnown_showsTheContentInDarkColors() = runComposeUiTest {
        var background: Color? = null

        setContent {
            AppContent(darkTheme = true, themeKnown = true) {
                background = MaterialTheme.colorScheme.background
                Text("Recipes")
            }
        }

        onNodeWithText("Recipes").assertIsDisplayed()
        assertEquals(DarkColors.background, background)
    }
}
