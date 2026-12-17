package io.github.rayzordragon.recipecatalog.account

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.ScreenTest
import org.jetbrains.compose.resources.getString
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.account_placeholder
import recipecatalog.app.shared.generated.resources.account_title
import recipecatalog.app.shared.generated.resources.navigate_back
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AccountScreenTest : ScreenTest() {

    @Test
    fun content_signedOut_showsTitleAndPlaceholder() = runComposeUiTest {
        setContent { AccountScreen(onBack = {}) }

        onNodeWithText(getString(Res.string.account_title)).assertIsDisplayed()
        onNodeWithText(getString(Res.string.account_placeholder)).assertIsDisplayed()
    }

    @Test
    fun backButton_tapped_callsOnBack() = runComposeUiTest {
        var backs = 0
        setContent { AccountScreen(onBack = { backs++ }) }

        onNodeWithContentDescription(getString(Res.string.navigate_back)).performClick()

        assertEquals(1, backs)
    }
}
