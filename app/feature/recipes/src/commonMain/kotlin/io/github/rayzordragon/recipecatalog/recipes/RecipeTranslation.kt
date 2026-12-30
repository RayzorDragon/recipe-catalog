package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.error_too_many_requests
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_sign_in
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_error_daily_limit
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_error_paused
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_translate_sign_in
import recipecatalog.app.feature.recipes.generated.resources.recipe_translated
import recipecatalog.app.feature.recipes.generated.resources.recipe_translated_by_machine
import recipecatalog.app.feature.recipes.generated.resources.recipe_translated_show_original
import recipecatalog.app.feature.recipes.generated.resources.recipe_translated_show_translation
import recipecatalog.app.feature.recipes.generated.resources.recipe_translating
import recipecatalog.app.feature.recipes.generated.resources.retry

/** Where a recipe is in being read in [language], the reader's own (RC-76). */
sealed interface TranslationState {
    val language: LanguageLabel

    /** The reader can ask for it. */
    data class Offered(override val language: LanguageLabel) : TranslationState

    data class InProgress(override val language: LanguageLabel) : TranslationState

    /** The server doesn't have it yet, and only makes new ones for people who are signed in. */
    data class NeedsSignIn(override val language: LanguageLabel) : TranslationState

    data class Failed(override val language: LanguageLabel, val error: DataError) : TranslationState

    /** The recipe's [text] in [language]; the screen shows it unless the reader chose the original (RC-79). */
    data class Ready(
        override val language: LanguageLabel,
        val text: TranslatedRecipe,
        val showingOriginal: Boolean = false,
    ) : TranslationState
}

/** What the reader can do about a recipe's translation. */
class TranslationCallbacks(
    /** Asks for the translation, the first time or again after a failure. */
    val onTranslate: () -> Unit = {},
    val onShowOriginal: (Boolean) -> Unit = {},
    val onSignIn: () -> Unit = {},
)

/**
 * The part of a recipe that offers its translation, says how making it is
 * going, and labels it once it shows (RC-76, RC-79). The recipe stays readable
 * under it all along. Screen readers hear every change.
 */
@Composable
internal fun TranslationBar(state: TranslationState, callbacks: TranslationCallbacks, modifier: Modifier = Modifier) {
    val language = state.language.name
    when (state) {
        is TranslationState.Offered -> OutlinedButton(onClick = callbacks.onTranslate, modifier) {
            Text(stringResource(Res.string.recipe_translate, language))
        }
        is TranslationState.InProgress -> ProgressMessage(stringResource(Res.string.recipe_translating, language), modifier)
        is TranslationState.NeedsSignIn -> MessageWithButton(
            stringResource(Res.string.recipe_translate_sign_in),
            stringResource(Res.string.recipe_list_sign_in),
            callbacks.onSignIn,
            modifier,
        )
        is TranslationState.Failed -> MessageWithButton(
            if (state.error is DataError.Rejected) state.error.message else stringResource(translateErrorMessage(state.error)),
            // Trying again is no use before tomorrow or next month.
            if (state.error.isLimit()) null else stringResource(Res.string.retry),
            callbacks.onTranslate,
            modifier,
        )
        is TranslationState.Ready ->
            if (state.showingOriginal) {
                OutlinedButton(onClick = { callbacks.onShowOriginal(false) }, modifier) {
                    Text(stringResource(Res.string.recipe_translated_show_translation, language))
                }
            } else {
                // The button moves under the label when they don't fit side by side.
                FlowRow(
                    modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(if (state.text.machineTranslated) Res.string.recipe_translated_by_machine else Res.string.recipe_translated),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { callbacks.onShowOriginal(true) }) {
                        Text(stringResource(Res.string.recipe_translated_show_original))
                    }
                }
            }
    }
}

/** A spinner beside [message], read out as one item when it appears. */
@Composable
internal fun ProgressMessage(message: String, modifier: Modifier = Modifier) {
    Row(
        modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator()
        Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

/** [message], read out when it appears, with [button] under it unless that's null. */
@Composable
internal fun MessageWithButton(message: String, button: String?, onClick: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
        if (button != null) OutlinedButton(onClick = onClick) { Text(button) }
    }
}

private fun DataError.isLimit() = this == DataError.DailyTranslationLimit || this == DataError.TranslationsPaused

private fun translateErrorMessage(error: DataError): StringResource = when (error) {
    DataError.Network -> Res.string.recipe_translate_error_network
    DataError.DailyTranslationLimit -> Res.string.recipe_translate_error_daily_limit
    DataError.TranslationsPaused -> Res.string.recipe_translate_error_paused
    DataError.TooManyRequests -> Res.string.error_too_many_requests
    else -> Res.string.recipe_translate_error_server
}
