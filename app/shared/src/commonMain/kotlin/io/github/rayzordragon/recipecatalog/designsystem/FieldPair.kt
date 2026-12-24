package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The space a Material text field keeps on each side of its text. */
private val FIELD_PADDING = 16.dp

/** The space a dropdown field's arrow takes, in place of the padding on that side. */
private val DROPDOWN_ARROW = 48.dp

/** One of the two fields in a [FieldPair]. */
class PairedField(
    /** Everything the field may have to show on one line: its label and, for a dropdown, its choices. */
    val texts: List<String>,
    val isDropdown: Boolean = false,
    /** The field; it must use the modifier it's given, which sets its width. */
    val content: @Composable (Modifier) -> Unit,
)

/**
 * Two short text fields side by side, or one above the other when their texts
 * don't fit a shared line (RC-70). It measures the texts rather than looking at
 * the text size, because a translation can be too long at any size.
 */
@Composable
fun FieldPair(first: PairedField, second: PairedField, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.bodyLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val firstWidth = remember(first.texts, style, density) { with(density) { measurer.widest(first.texts, style).toDp() } + first.insets }
    val secondWidth = remember(second.texts, style, density) { with(density) { measurer.widest(second.texts, style).toDp() } + second.insets }
    val gap = MaterialTheme.spacing.small
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val room = maxWidth - gap
        if (firstWidth + secondWidth <= room) {
            // Equal halves when both fit in one; otherwise the longer one gets more.
            val equal = maxOf(firstWidth, secondWidth) <= room / 2
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                first.content(Modifier.weight(if (equal) 1f else firstWidth.value))
                second.content(Modifier.weight(if (equal) 1f else secondWidth.value))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                first.content(Modifier.fillMaxWidth())
                second.content(Modifier.fillMaxWidth())
            }
        }
    }
}

private val PairedField.insets: Dp
    get() = FIELD_PADDING + if (isDropdown) DROPDOWN_ARROW else FIELD_PADDING

private fun TextMeasurer.widest(texts: List<String>, style: TextStyle): Int =
    texts.maxOf { measure(it, style, softWrap = false, maxLines = 1).size.width }
