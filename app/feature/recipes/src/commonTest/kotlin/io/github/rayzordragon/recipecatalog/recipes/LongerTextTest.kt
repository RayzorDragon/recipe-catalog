package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.pseudoLocalize
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.duration_hours_spoken
import recipecatalog.app.feature.recipes.generated.resources.retry

/**
 * The longer text the screen tests use (RC-70), and that its checks find what
 * they should. It is here, not in `:app:testing`, because it needs real strings.
 */
@OptIn(ExperimentalTestApi::class)
class LongerTextTest : ScreenTest() {

    @Test
    fun pseudoLocalize_words_addsAccentsAndAboutFortyPercent() {
        val result = pseudoLocalize("Retry the ingredients")

        assertEquals("Ŕééţŕýý ţĥéé îîñĝŕééðîîééñţš".replace('ð', 'ď'), result)
    }

    @Test
    fun pseudoLocalize_placeholdersAndNumbers_keepsThem() {
        val result = pseudoLocalize("%1\$s of %2\$d, 100%")

        assertEquals("%1\$s ööƒ %2\$d, 100%".replace('ƒ', 'f'), result)
    }

    @Test
    fun setContentInLongerText_stringsAndPlurals_showsBothLonger() = runComposeUiTest {
        setContentInLongerText { Text(stringResource(Res.string.retry) + pluralStringResource(Res.plurals.duration_hours_spoken, 2, 2)) }

        onNodeWithText(pseudoLocalize("Retry") + "2 " + pseudoLocalize("hours")).assertIsDisplayed()
    }

    @Test
    fun setContent_afterLongerText_showsEnglishAgain() {
        runComposeUiTest { setContentInLongerText { Text(stringResource(Res.string.retry)) } }

        runComposeUiTest {
            setContent { Text(stringResource(Res.string.retry)) }

            onNodeWithText("Retry").assertIsDisplayed()
        }
    }

    @Test
    fun assertTextFits_oneLineTooNarrow_fails() = runComposeUiTest {
        val screen = setContentInLongerText { Text(stringResource(Res.string.retry), Modifier.width(20.dp), maxLines = 1) }

        val failure = assertFailsWith<AssertionError> { screen.assertTextFits() }

        assertTrue("cut off" in failure.message.orEmpty(), failure.message)
    }

    @Test
    fun assertTextFits_textsOnTopOfEachOther_fails() = runComposeUiTest {
        val screen = setContentInLongerText {
            Box {
                Text(stringResource(Res.string.retry))
                Text(stringResource(Res.string.retry))
            }
        }

        val failure = assertFailsWith<AssertionError> { screen.assertTextFits() }

        assertTrue("over other text" in failure.message.orEmpty(), failure.message)
    }

    @Test
    fun assertTextFits_wordWiderThanItsSpace_fails() = runComposeUiTest {
        val screen = setContentInLongerText { Text(stringResource(Res.string.retry), Modifier.width(30.dp)) }

        val failure = assertFailsWith<AssertionError> { screen.assertTextFits() }

        assertTrue("broken across lines" in failure.message.orEmpty(), failure.message)
    }
}
