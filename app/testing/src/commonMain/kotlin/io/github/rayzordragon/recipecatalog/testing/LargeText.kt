package io.github.rayzordragon.recipecatalog.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.unit.dp
import io.github.rayzordragon.recipecatalog.platform.label
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The text size RC-58 supports: 200%, Android's largest font scale and about
 * iOS's Dynamic Type `accessibility-large`.
 */
const val LARGEST_SUPPORTED_TEXT_SCALE = 2f

/** The part of a line's height that is empty above its letters, accents included, and again below them. */
private const val LINE_STRIP = 0.12f

/** What a Material text field takes from its value's line: the space before it and the arrow after it. */
private val DROPDOWN_FIELD_INSETS = 16.dp + 48.dp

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
    val problems = shownTexts().mapNotNull { node ->
        val label = node.shownText()
        val layout = node.textLayout()
        val size = node.layoutInfo.coordinates.size
        when {
            layout != null && (0 until layout.lineCount).any { layout.isLineEllipsized(it) } -> "\"$label\" is ellipsized"
            layout != null && layout.doesNotFit() -> "\"$label\" doesn't fit its own space"
            node.isScrolledIntoView() && (node.boundsInRoot.height < size.height - 1f || node.boundsInRoot.width < size.width - 1f) ->
                "\"$label\" is clipped by its container"
            else -> null
        }
    }
    val cutOffChoices = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .filter { it.isDropdownWithCutOffValue() }
        .map { "\"${it.config[SemanticsProperties.EditableText].text}\" doesn't fit its dropdown field" }
    assertTrue((problems + cutOffChoices).isEmpty(), "Text is cut off:\n" + (problems + cutOffChoices).joinToString("\n") { "  - $it" })
}

/**
 * Fails if a word continues on the next line ("Amoun" and "t"), which means
 * its space is narrower than the word. At the largest text size a long word
 * can be wider than a small phone, so this is for the normal size.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertNoWordBroken() {
    val broken = shownTexts().filter { it.textLayout()?.breaksAWord() == true }.map { it.shownText() }
    assertTrue(broken.isEmpty(), "Words are broken across lines: $broken")
}

/** Whether a line ends inside a word: "Amoun" and "t". */
private fun TextLayoutResult.breaksAWord(): Boolean {
    val text = layoutInput.text.text
    return (0 until lineCount - 1).map { getLineEnd(it) }.any { end -> end in 1..text.lastIndex && text[end - 1].isLetter() && text[end].isLetter() }
}

/**
 * Whether this is a dropdown field ([IsEditable][SemanticsProperties.IsEditable]
 * is false) whose value is longer than its line. A field to type in scrolls
 * instead, and shows the end being typed.
 */
private fun SemanticsNode.isDropdownWithCutOffValue(): Boolean {
    if (config.getOrNull(SemanticsProperties.IsEditable) != false) return false
    val value = textLayout() ?: return false
    val room = size.width - with(layoutInfo.density) { DROPDOWN_FIELD_INSETS.toPx() }
    return (0 until value.lineCount).any { value.getLineRight(it) > room + 1f }
}

/**
 * Fails if two texts are drawn over each other, such as a label that ran into
 * the text beside it. Texts scrolled partly out of view are left out, and so is
 * a floating button over a scrolling list, since scrolling uncovers the list.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertNoTextOverlaps() {
    val texts = shownTexts().filter { it.isScrolledIntoView() }

    val problems = texts.flatMapIndexed { index, one ->
        texts.drop(index + 1)
            .filter { other -> one.root === other.root && one.scrollsVertically() == other.scrollsVertically() && one.letterBounds().overlaps(other.letterBounds()) }
            .map { other -> "\"${one.shownText()}\" and \"${other.shownText()}\"" }
    }
    assertTrue(problems.isEmpty(), "Text is drawn over other text:\n" + problems.joinToString("\n") { "  - $it" })
}

/** Where the letters are: the text's box without the empty strip a line has above and below them. */
private fun SemanticsNode.letterBounds(): Rect {
    val strip = textLayout()?.let { it.multiParagraph.getLineHeight(0) * LINE_STRIP } ?: 0f
    return boundsInRoot.let { Rect(it.left + 1f, it.top + strip, it.right - 1f, it.bottom - strip) }
}

/**
 * Every text on screen, with its own layout. A label that tells screen readers
 * something else than it shows has no [SemanticsProperties.Text], but still
 * gives its layout.
 */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.shownTexts(): List<SemanticsNode> =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .filter { SemanticsProperties.EditableText !in it.config }
        .ifEmpty { fail("Found no text on screen to check") }

private fun SemanticsNode.shownText(): String =
    textLayout()?.layoutInput?.text?.text ?: config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }

private fun SemanticsNode.scrollsVertically(): Boolean =
    generateSequence(parent) { it.parent }.any { SemanticsProperties.VerticalScrollAxisRange in it.config }

/** Whether all of this text is inside the screen and inside the area it scrolls in, if any. */
private fun SemanticsNode.isScrolledIntoView(): Boolean {
    val position = layoutInfo.coordinates.positionInRoot()
    val size = layoutInfo.coordinates.size
    val screen = layoutInfo.coordinates.findRootCoordinates().size
    val wholeOnScreen = position.x >= 0f && position.y >= 0f &&
        position.x + size.width <= screen.width && position.y + size.height <= screen.height
    // Partly scrolled out of a scrolling area (under a top bar, say) counts as off screen too.
    val scroller = generateSequence(parent) { it.parent }.firstOrNull {
        SemanticsProperties.VerticalScrollAxisRange in it.config || SemanticsProperties.HorizontalScrollAxisRange in it.config
    }
    return wholeOnScreen && (scroller == null || scroller.boundsInRoot.let { area ->
        position.x >= area.left - 1f && position.y >= area.top - 1f &&
            position.x + size.width <= area.right + 1f && position.y + size.height <= area.bottom + 1f
    })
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
