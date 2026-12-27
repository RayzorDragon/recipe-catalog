package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

/** The space an icon button takes, touch area included. */
private val ICON_BUTTON = 48.dp

/** The space a Material text field keeps on both sides of its text together. */
private val FIELD_PADDINGS = 32.dp

/**
 * A small [picture], an [InitialsTile]'s size, next to the text field about it
 * and an icon button (RC-50). When the field's [label] doesn't fit there, in
 * large text or a longer language, the field goes below them at full width.
 */
@Composable
fun PictureFieldRow(
    label: String,
    picture: @Composable () -> Unit,
    button: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** The field; it must use the modifier it's given, which sets its width. */
    field: @Composable (Modifier) -> Unit,
) {
    val style = MaterialTheme.typography.bodyLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelWidth = remember(label, style, density) { with(density) { measurer.measure(label, style, maxLines = 1).size.width.toDp() } }
    val gap = MaterialTheme.spacing.small
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (TILE_SIZE + gap + FIELD_PADDINGS + labelWidth + ICON_BUTTON <= maxWidth) {
            Row(verticalAlignment = Alignment.Top) {
                picture()
                field(Modifier.weight(1f).padding(start = gap))
                button()
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    picture()
                    button()
                }
                field(Modifier.fillMaxWidth())
            }
        }
    }
}
