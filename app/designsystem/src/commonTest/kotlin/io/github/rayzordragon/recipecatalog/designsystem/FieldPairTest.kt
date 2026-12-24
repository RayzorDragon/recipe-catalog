package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FieldPairTest : ScreenTest() {

    @Test
    fun content_bothFitInHalf_sharesTheLineEqually() = runComposeUiTest {
        setContent { Pair("Hours", "Minutes", width = 300.dp) }

        val (first, second) = bounds("Hours", "Minutes")

        assertEquals(first.top, second.top)
        assertEquals(first.width.value, second.width.value, absoluteTolerance = 1f)
    }

    @Test
    fun content_onlyOneNeedsMoreThanHalf_givesItMoreRoom() = runComposeUiTest {
        setContent { Pair("Amount", "a very long unit", width = 300.dp) }

        val (first, second) = bounds("Amount", "a very long unit")

        assertEquals(first.top, second.top)
        assertTrue(second.width > first.width, "first ${first.width}, second ${second.width}")
    }

    @Test
    fun content_textsTooLongForOneLine_stacksThem() = runComposeUiTest {
        setContent { Pair("Amount", "a very long unit", width = 200.dp) }

        val (first, second) = bounds("Amount", "a very long unit")

        assertTrue(second.top >= first.bottom, "first ends at ${first.bottom}, second starts at ${second.top}")
        assertEquals(200f, second.width.value, absoluteTolerance = 1f)
    }

    @Test
    fun content_largestTextSize_stacksWhatFitsAtNormalSize() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { Pair("Amount", "a very long unit", width = 300.dp) } }

        val (first, second) = bounds("Amount", "a very long unit")

        assertTrue(second.top >= first.bottom, "first ends at ${first.bottom}, second starts at ${second.top}")
    }

    @Composable
    private fun Pair(first: String, second: String, width: Dp) {
        Box(Modifier.width(width)) {
            FieldPair(PairedField(listOf(first)) { Text(first, it) }, PairedField(listOf(second)) { Text(second, it) })
        }
    }

    private fun ComposeUiTest.bounds(first: String, second: String) =
        onNodeWithText(first).getUnclippedBoundsInRoot() to onNodeWithText(second).getUnclippedBoundsInRoot()
}
