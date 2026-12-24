package io.github.rayzordragon.recipecatalog.testing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.dp
import io.github.rayzordragon.recipecatalog.designsystem.RecipeCatalogTheme
import kotlin.io.encoding.Base64
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.LocalResourceReader
import org.jetbrains.compose.resources.ResourceCaches
import org.jetbrains.compose.resources.ResourceReader

/*
 * Pseudo-localization (RC-70): screens shown with their own text made about
 * 40% longer and accented, as a translation might be, so tests find layouts
 * that only fit English. Nothing here ships in the app.
 */

/** How much longer than English each word gets. */
private const val EXTRA_LENGTH = 0.4

/** The width of a common small phone, so that iOS tests, whose screen is as wide as a tablet, check the same layout. */
private val PHONE_WIDTH = 360.dp

private const val PLAIN = "ACDEGHIJKLNORSTUWYZacdeghijklnorstuwyz"
private const val ACCENTED = "ÅÇĎÉĜĤÎĴĶĻÑÖŔŠŢÛŴÝŽåçďéĝĥîĵķļñöŕšţûŵýž"
private const val VOWELS = "AEIOUYaeiouy"

/** A `%1$s` placeholder, or a word. */
private val PLACEHOLDER_OR_WORD = Regex("""%\d+\$[ds]|\p{L}+""")

/**
 * [text] with accents and about 40% longer: "Retry" becomes "Ŕééţŕýý".
 * Vowels are repeated, so each word grows, which is harder on a layout than
 * more words. Placeholders, digits and punctuation stay as they are.
 */
fun pseudoLocalize(text: String): String = PLACEHOLDER_OR_WORD.replace(text) { found ->
    if (found.value.startsWith("%")) found.value else lengthen(found.value)
}

private fun lengthen(word: String): String {
    val extra = (word.length * EXTRA_LENGTH + 0.5).toInt()
    val growing = word.indices.filter { word[it] in VOWELS }.ifEmpty { listOf(word.lastIndex) }
    return word.mapIndexed { index, letter ->
        val place = growing.indexOf(index)
        val repeats = if (place < 0) 0 else extra / growing.size + if (place < extra % growing.size) 1 else 0
        val accented = PLAIN.indexOf(letter).let { if (it < 0) letter else ACCENTED[it] }
        accented.toString() + accented.lowercase().repeat(repeats)
    }.joinToString("")
}

/** Reads the app's real resources, with [pseudoLocalize] applied to their text. */
@OptIn(ExperimentalResourceApi::class)
private class LongerTextReader(private val real: ResourceReader) : ResourceReader by real {

    // A record is `string|name|<base64>` or `plurals|name|ONE:<base64>,OTHER:<base64>`.
    override suspend fun readPart(path: String, offset: Long, size: Long): ByteArray {
        val record = real.readPart(path, offset, size).decodeToString()
        val texts = record.substringAfterLast('|').split(',').joinToString(",") { item ->
            val quantity = item.substringBefore(':', missingDelimiterValue = "")
            val text = Base64.decode(item.substringAfter(':')).decodeToString()
            val longer = Base64.encode(pseudoLocalize(text).encodeToByteArray())
            if (quantity.isEmpty()) longer else "$quantity:$longer"
        }
        return "${record.substringBeforeLast('|')}|$texts".encodeToByteArray()
    }
}

/**
 * Compose keeps every string it has read for the life of the process, so the
 * longer text would otherwise leak into other tests, and their English into
 * these. The library's own way to clear it is internal; if an update removes
 * it, this stops compiling and needs another way.
 */
@Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
private fun forgetLoadedText() = ResourceCaches.clear()

/** A screen shown in longer text by [setContentInLongerText]. */
@OptIn(ExperimentalTestApi::class)
class LongerTextScreen internal constructor(private val test: ComposeUiTest) {

    internal var textScale by mutableStateOf(1f)

    /**
     * Fails if any text is cut off or drawn over other text, at the normal and
     * the largest text size, anywhere the screen scrolls down to. At the normal
     * size, no word may be broken across lines either.
     */
    fun assertTextFits() {
        listOf(1f, LARGEST_SUPPORTED_TEXT_SCALE).forEach { scale ->
            textScale = scale
            test.waitForIdle()
            test.assertShowsLongerText()
            test.atEveryScrollPosition {
                test.assertNoTextCutOff()
                test.assertNoTextOverlaps()
                if (scale == 1f) test.assertNoWordBroken()
            }
        }
    }
}

/**
 * Shows [content] in the app's theme with [pseudoLocalize]d text, as wide as
 * a small phone. In the test, `getString` gives the longer text too for
 * strings that are on screen, so nodes can still be found by it.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalResourceApi::class)
fun ComposeUiTest.setContentInLongerText(content: @Composable () -> Unit): LongerTextScreen {
    val screen = LongerTextScreen(this)
    setContent {
        val real = LocalResourceReader.current
        val longer = remember {
            forgetLoadedText()
            LongerTextReader(real)
        }
        DisposableEffect(Unit) { onDispose { forgetLoadedText() } }
        CompositionLocalProvider(LocalResourceReader provides longer) {
            AtTextScale(screen.textScale) {
                RecipeCatalogTheme { Box(Modifier.widthIn(max = PHONE_WIDTH)) { content() } }
            }
        }
    }
    return screen
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.assertShowsLongerText() {
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }
    assertTrue(texts.any { text -> text.any { it in ACCENTED } }, "The screen isn't in longer text: $texts")
}

/** Runs [check] at the top, then after each screenful scrolled down to the end. */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.atEveryScrollPosition(check: () -> Unit) {
    fun scroller() = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true)
        .fetchSemanticsNodes().lastOrNull { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() > 0f }

    fun scrollBy(share: Float): Boolean {
        val node = scroller() ?: return false
        val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
        val before = range.value()
        runOnIdle { node.config[SemanticsActions.ScrollBy].action?.invoke(0f, node.size.height * share) }
        waitForIdle()
        return range.value() != before
    }
    // Back to the top: the previous text size may have left it at the end.
    while (scrollBy(-1f)) Unit
    check()
    while (scrollBy(0.5f)) check()
}
