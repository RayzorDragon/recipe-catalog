package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ScreenStatesTest : ScreenTest() {

    @Test
    fun loadingState_shown_showsSpinnerAndLabel() = runComposeUiTest {
        setContent { RecipeCatalogTheme { LoadingState("Loading recipes…") } }

        onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true).assertIsDisplayed()
        onNodeWithText("Loading recipes…").assertIsDisplayed()
    }

    @Test
    fun messageState_actionTapped_reportsIt() = runComposeUiTest {
        var taps = 0
        setContent { RecipeCatalogTheme { MessageState("No recipes yet.", action = StateAction("Add your first recipe") { taps++ }) } }

        onNode(hasText("Add your first recipe") and hasClickAction()).performClick()

        onNodeWithText("No recipes yet.").assertIsDisplayed()
        assertEquals(1, taps)
    }

    @Test
    fun messageState_noAction_showsOnlyTheMessage() = runComposeUiTest {
        setContent { RecipeCatalogTheme { MessageState("This recipe isn’t available any more.") } }

        onNodeWithText("This recipe isn’t available any more.").assertIsDisplayed()
        onNode(hasClickAction()).assertDoesNotExist()
    }

    @Test
    fun messageState_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        val message = "Something went wrong on our side, so the recipes didn’t load. Try again in a moment."
        setContent {
            RecipeCatalogTheme {
                AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { MessageState(message, action = StateAction("Retry") {}) }
            }
        }

        onNodeWithText("Retry").assertIsDisplayed()
        assertNoTextCutOff()
    }
}
