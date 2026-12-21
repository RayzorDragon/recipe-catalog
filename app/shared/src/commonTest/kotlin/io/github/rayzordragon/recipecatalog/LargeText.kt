package io.github.rayzordragon.recipecatalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The text size RC-58 supports: 200%, Android's largest font scale and about
 * iOS's Dynamic Type `accessibility-large`.
 */
const val LARGEST_SUPPORTED_TEXT_SCALE = 2f

/** Shows [content] as if the phone's text size were [fontScale] times normal. */
@Composable
fun AtTextScale(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale), content = content)
}

/**
 * Fails if any text on screen is cut off: wrapped past its line limit,
 * ellipsized, or clipped by a container too small for it (such as a top bar
 * with a fixed height). Text a scrolling list has moved partly off screen, or
 * partly out of the list's own area, is left out, since scrolling shows it. Text in a dialog is measured against
 * the dialog's window.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertNoTextCutOff() {
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes()
    if (texts.isEmpty()) fail("Found no text on screen to check")

    val problems = texts.mapNotNull { node ->
        val label = node.config[SemanticsProperties.Text].joinToString(" ") { it.text }
        val layout = node.textLayout()
        val position = node.layoutInfo.coordinates.positionInRoot()
        val size = node.layoutInfo.coordinates.size
        val screen = node.layoutInfo.coordinates.findRootCoordinates().size
        val wholeOnScreen = position.x >= 0f && position.y >= 0f &&
            position.x + size.width <= screen.width && position.y + size.height <= screen.height
        // Partly scrolled out of a scrolling area (under a top bar, say) counts as off screen too.
        val scroller = generateSequence(node.parent) { it.parent }.firstOrNull {
            SemanticsProperties.VerticalScrollAxisRange in it.config || SemanticsProperties.HorizontalScrollAxisRange in it.config
        }
        val wholeInScroller = scroller == null || scroller.boundsInRoot.let { area ->
            position.x >= area.left - 1f && position.y >= area.top - 1f &&
                position.x + size.width <= area.right + 1f && position.y + size.height <= area.bottom + 1f
        }
        when {
            layout != null && (0 until layout.lineCount).any { layout.isLineEllipsized(it) } -> "\"$label\" is ellipsized"
            layout != null && layout.doesNotFit() -> "\"$label\" doesn't fit its own space"
            wholeOnScreen && wholeInScroller && (node.boundsInRoot.height < size.height - 1f || node.boundsInRoot.width < size.width - 1f) ->
                "\"$label\" is clipped by its container"
            else -> null
        }
    }
    assertTrue(problems.isEmpty(), "Text is cut off:\n" + problems.joinToString("\n") { "  - $it" })
}

/**
 * Whether the text needs more lines than it may have, or more room than it
 * got. `hasVisualOverflow` isn't used: it compares the box with the widest
 * the text was allowed to be, not with the text, so it flags short words.
 */
private fun TextLayoutResult.doesNotFit(): Boolean =
    multiParagraph.didExceedMaxLines ||
        (0 until lineCount).any { getLineRight(it) > size.width + 1f } ||
        multiParagraph.height > size.height + 1f

private fun SemanticsNode.textLayout(): TextLayoutResult? {
    val layouts = mutableListOf<TextLayoutResult>()
    config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
    return layouts.firstOrNull()
}
