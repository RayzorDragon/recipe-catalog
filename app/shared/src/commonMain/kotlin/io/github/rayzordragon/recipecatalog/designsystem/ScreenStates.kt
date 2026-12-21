package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign

/*
 * The states a screen shows instead of its content (RC-62), shared so every
 * screen looks and reads the same: loading, and a message with an optional
 * action (empty, or couldn't load with Retry). Text comes in as parameters;
 * features pick the words.
 */

/**
 * A spinner with [label] under it ("Loading recipes…"), centred in the space
 * it's given. Screen readers hear the label once, as one item.
 */
@Composable
fun LoadingState(label: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .padding(MaterialTheme.spacing.large)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
        ) {
            CircularProgressIndicator()
            // Full width, so centring holds on iOS too, where a one-line text
            // shrunk to its own width is drawn off centre and clipped.
            Text(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}

/** A button under a [MessageState]'s text. */
class StateAction(val label: String, val onClick: () -> Unit)

/**
 * A centred [message] with an optional [action] button under it: an empty
 * list ("Add your first recipe") or a failed load ("Retry"). It scrolls when
 * large text makes it taller than the screen. Screen readers announce the
 * message when it appears.
 */
@Composable
fun MessageState(message: String, modifier: Modifier = Modifier, action: StateAction? = null) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .padding(MaterialTheme.spacing.large),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium, Alignment.CenterVertically),
        ) {
            Text(
                message,
                Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (action != null) {
                Button(onClick = action.onClick) {
                    Text(action.label)
                }
            }
        }
    }
}
