package io.github.rayzordragon.recipecatalog.account

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.MAX_DISPLAY_NAME_LENGTH
import io.github.rayzordragon.recipecatalog.data.DataError
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.account.generated.resources.Res
import recipecatalog.app.feature.account.generated.resources.display_name_error_hidden_characters
import recipecatalog.app.feature.account.generated.resources.display_name_error_network
import recipecatalog.app.feature.account.generated.resources.display_name_error_required
import recipecatalog.app.feature.account.generated.resources.display_name_error_server
import recipecatalog.app.feature.account.generated.resources.display_name_error_signed_out
import recipecatalog.app.feature.account.generated.resources.display_name_error_too_long
import recipecatalog.app.feature.account.generated.resources.display_name_error_too_many_requests
import recipecatalog.app.feature.account.generated.resources.display_name_explanation
import recipecatalog.app.feature.account.generated.resources.display_name_field
import recipecatalog.app.feature.account.generated.resources.display_name_heading
import recipecatalog.app.feature.account.generated.resources.display_name_loading
import recipecatalog.app.feature.account.generated.resources.display_name_remove
import recipecatalog.app.feature.account.generated.resources.display_name_removed
import recipecatalog.app.feature.account.generated.resources.display_name_retry
import recipecatalog.app.feature.account.generated.resources.display_name_save
import recipecatalog.app.feature.account.generated.resources.display_name_saved
import recipecatalog.app.feature.account.generated.resources.display_name_saving

/** What the display name section reports. */
class DisplayNameCallbacks(
    val onChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/**
 * The name others see on the signed-in user's recipes (RC-129): what it's
 * for, a field to set or change it, and a button that clears it. The parent
 * column spaces its parts.
 */
@Composable
internal fun DisplayNameSection(state: DisplayNameUiState, callbacks: DisplayNameCallbacks) {
    Text(
        stringResource(Res.string.display_name_heading),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    Text(stringResource(Res.string.display_name_explanation), style = MaterialTheme.typography.bodyMedium)
    when {
        state.loading -> Progress(stringResource(Res.string.display_name_loading))
        state.loadError != null -> {
            ErrorMessage(state.loadError.text())
            OutlinedButton(onClick = callbacks.onRetry, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.display_name_retry))
            }
        }
        else -> NameForm(state, callbacks)
    }
}

@Composable
private fun NameForm(state: DisplayNameUiState, callbacks: DisplayNameCallbacks) {
    val focusManager = LocalFocusManager.current
    val save = {
        // Closes the keyboard, so the outcome isn't behind it.
        focusManager.clearFocus()
        callbacks.onSave()
    }
    val problem = state.fieldError?.text()
    OutlinedTextField(
        value = state.text,
        onValueChange = callbacks.onChange,
        label = { Text(stringResource(Res.string.display_name_field)) },
        supportingText = problem?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
        isError = problem != null,
        readOnly = state.saving,
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { save() }),
        // Says what's wrong instead of only "invalid input".
        modifier = Modifier.fillMaxWidth().semantics { if (problem != null) error(problem) },
    )
    Button(onClick = save, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.display_name_save))
    }
    if (state.saved != null) {
        TextButton(
            onClick = {
                focusManager.clearFocus()
                callbacks.onRemove()
            },
            enabled = !state.saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.display_name_remove))
        }
    }
    if (state.saving) Progress(stringResource(Res.string.display_name_saving))
    state.error?.let { ErrorMessage(it.text()) }
    state.notice?.let { notice ->
        Text(
            stringResource(
                when (notice) {
                    DisplayNameNotice.Saved -> Res.string.display_name_saved
                    DisplayNameNotice.Removed -> Res.string.display_name_removed
                },
            ),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun Progress(label: String) {
    LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = label })
}

@Composable
private fun ErrorMessage(text: String) {
    Text(
        text,
        // Read out by TalkBack and VoiceOver as soon as it appears.
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** What's wrong with the name; a code this app doesn't know shows the server's own text (RC-68). */
@Composable
private fun FieldError.text(): String = when (code?.let(FieldErrorCode::fromName)) {
    FieldErrorCode.DISPLAY_NAME_REQUIRED -> stringResource(Res.string.display_name_error_required)
    FieldErrorCode.DISPLAY_NAME_TOO_LONG -> stringResource(Res.string.display_name_error_too_long, MAX_DISPLAY_NAME_LENGTH.toString())
    FieldErrorCode.INVALID_DISPLAY_NAME -> stringResource(Res.string.display_name_error_hidden_characters)
    else -> message
}

@Composable
private fun DataError.text(): String = when (this) {
    is DataError.Rejected -> message
    DataError.Network -> stringResource(Res.string.display_name_error_network)
    DataError.TooManyRequests -> stringResource(Res.string.display_name_error_too_many_requests)
    DataError.Unauthorized -> stringResource(Res.string.display_name_error_signed_out)
    else -> stringResource(Res.string.display_name_error_server)
}
