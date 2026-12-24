package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.designsystem.generated.resources.Res
import recipecatalog.app.designsystem.generated.resources.language_change_action
import recipecatalog.app.designsystem.generated.resources.language_field_label
import recipecatalog.app.designsystem.generated.resources.language_picker_title
import recipecatalog.app.designsystem.generated.resources.language_search_label
import recipecatalog.app.designsystem.generated.resources.language_search_no_results
import recipecatalog.app.designsystem.generated.resources.language_unknown
import recipecatalog.app.designsystem.generated.resources.language_with_app_name
import recipecatalog.app.designsystem.generated.resources.language_with_app_name_spoken

/**
 * A language field (RC-108): shows [selected] by name and, when tapped, opens
 * a searchable list of [languages] to pick from. [onSelect] gets the picked
 * language's tag, the value to save. Codes are never shown. [selected] may
 * be a language that isn't offered, such as one from an older recipe; it's
 * shown by name and can be changed. Null means the phone knows no name for it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageField(
    selected: LanguageLabel?,
    languages: List<LanguageLabel>,
    onSelect: (tag: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val shown = selected?.let { languageText(it, spoken = false) } ?: stringResource(Res.string.language_unknown)
    val spoken = selected?.let { languageText(it, spoken = true) } ?: shown
    // clickable merges the row, so a screen reader hears "Language" then the name.
    ListItem(
        overlineContent = { Text(stringResource(Res.string.language_field_label)) },
        headlineContent = { Text(shown, Modifier.semantics { contentDescription = spoken }) },
        modifier = modifier.clickable(onClickLabel = stringResource(Res.string.language_change_action), role = Role.Button) {
            picking = true
        },
    )
    if (picking) {
        // Full height from the start: the search box brings up the keyboard.
        ModalBottomSheet(
            onDismissRequest = { picking = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            LanguageList(
                languages = languages,
                selectedTag = selected?.tag,
                onSelect = { tag ->
                    picking = false
                    onSelect(tag)
                },
            )
        }
    }
}

/**
 * The list inside [LanguageField]'s sheet: a search box, then each of
 * [languages] by its own name with the name in the app's language under it.
 * Searching matches either name.
 */
@Composable
fun LanguageList(
    languages: List<LanguageLabel>,
    selectedTag: String?,
    onSelect: (tag: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matching = languages.filter { it.matches(query) }
    Column(modifier.fillMaxWidth().padding(bottom = MaterialTheme.spacing.medium)) {
        Text(
            stringResource(Res.string.language_picker_title),
            modifier = Modifier
                .padding(horizontal = MaterialTheme.spacing.medium)
                .semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(Res.string.language_search_label)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(MaterialTheme.spacing.medium),
        )
        if (matching.isEmpty()) {
            Text(
                stringResource(Res.string.language_search_no_results, query.trim()),
                modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        LazyColumn(Modifier.selectableGroup()) {
            items(matching, key = { it.tag }) { language ->
                LanguageOption(language, selected = language.tag == selectedTag, onClick = { onSelect(language.tag) })
            }
        }
    }
}

@Composable
private fun LanguageOption(language: LanguageLabel, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(language.name, style = MaterialTheme.typography.bodyLarge)
            language.nameInAppLanguage?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * [language] as one line of text: "Español / Spanish", or "English" when
 * both names are the same. [spoken] puts a pause instead of the slash.
 */
@Composable
fun languageText(language: LanguageLabel, spoken: Boolean): String {
    val inApp = language.nameInAppLanguage ?: return language.name
    val format = if (spoken) Res.string.language_with_app_name_spoken else Res.string.language_with_app_name
    return stringResource(format, language.name, inApp)
}
