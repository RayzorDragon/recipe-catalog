package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The side of the square tile in a list row or next to a field. */
internal val TILE_SIZE: Dp = 56.dp

/** The letters' size as a part of the tile's, so that two wide ones ("WM") fit. */
private const val LETTERS_TO_TILE = 0.36f

/**
 * A square with one or two [initials], standing in for a picture (RC-29), with
 * the picture ([content]) on top once there is one. The letters are decoration
 * next to the name they come from: screen readers skip them, and they keep
 * the tile's size instead of growing with the phone's text size.
 */
@Composable
fun InitialsTile(initials: String, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    Surface(
        modifier.size(TILE_SIZE),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                initials,
                Modifier.clearAndSetSemantics {},
                fontSize = with(LocalDensity.current) { (TILE_SIZE * LETTERS_TO_TILE).toSp() },
                maxLines = 1,
                softWrap = false,
                style = MaterialTheme.typography.titleMedium,
            )
            content()
        }
    }
}
