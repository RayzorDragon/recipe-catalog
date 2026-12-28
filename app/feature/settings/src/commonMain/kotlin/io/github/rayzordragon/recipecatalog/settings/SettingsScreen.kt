package io.github.rayzordragon.recipecatalog.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.data.ThemeMode
import io.github.rayzordragon.recipecatalog.designsystem.BackButton
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.settings.generated.resources.Res
import recipecatalog.app.feature.settings.generated.resources.settings_appearance
import recipecatalog.app.feature.settings.generated.resources.settings_language
import recipecatalog.app.feature.settings.generated.resources.settings_language_open
import recipecatalog.app.feature.settings.generated.resources.settings_language_open_hint
import recipecatalog.app.feature.settings.generated.resources.settings_language_open_steps
import recipecatalog.app.feature.settings.generated.resources.settings_language_phone
import recipecatalog.app.feature.settings.generated.resources.settings_notifications
import recipecatalog.app.feature.settings.generated.resources.settings_notifications_blocked
import recipecatalog.app.feature.settings.generated.resources.settings_notifications_open_phone
import recipecatalog.app.feature.settings.generated.resources.settings_notifications_signed_out
import recipecatalog.app.feature.settings.generated.resources.settings_recipe_updates
import recipecatalog.app.feature.settings.generated.resources.settings_recipe_updates_hint
import recipecatalog.app.feature.settings.generated.resources.settings_theme_dark
import recipecatalog.app.feature.settings.generated.resources.settings_theme_light
import recipecatalog.app.feature.settings.generated.resources.settings_theme_system
import recipecatalog.app.feature.settings.generated.resources.settings_title

/**
 * App settings. Appearance: follow the phone, or always light or dark
 * (RC-57). Language, once the app has more than one: opens the phone's
 * setting, or offers the languages on older Android (RC-66). Notifications:
 * which ones the signed-in user gets on this phone (RC-41).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onThemeModeSelect: (ThemeMode) -> Unit = {},
    onLanguageSelect: (tag: String?) -> Unit = {},
    onOpenLanguageSettings: () -> Unit = {},
    onRecipeUpdatesChange: (Boolean) -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.settings_title)) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = MaterialTheme.spacing.medium),
        ) {
            SectionHeading(Res.string.settings_appearance)
            Column(Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    RadioOption(
                        stringResource(mode.label()),
                        selected = uiState.themeMode == mode,
                        onClick = { onThemeModeSelect(mode) },
                    )
                }
            }
            uiState.language?.let { language ->
                Spacer(Modifier.height(MaterialTheme.spacing.medium))
                SectionHeading(Res.string.settings_language)
                when (language) {
                    is LanguageSetting.InPhoneSettings -> PhoneLanguageSetting(language.opensLanguagePage, onOpenLanguageSettings)
                    is LanguageSetting.Picker -> LanguageOptions(language, onLanguageSelect)
                }
            }
            uiState.notifications?.let { notifications ->
                Spacer(Modifier.height(MaterialTheme.spacing.medium))
                SectionHeading(Res.string.settings_notifications)
                when (notifications) {
                    NotificationSetting.SignedOut -> Text(
                        stringResource(Res.string.settings_notifications_signed_out),
                        modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    is NotificationSetting.Choices ->
                        NotificationChoices(notifications, onRecipeUpdatesChange, onOpenNotificationSettings)
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: StringResource) {
    Text(
        stringResource(title),
        modifier = Modifier
            .padding(horizontal = MaterialTheme.spacing.medium)
            .semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Opens the phone's setting for the app's language, saying where to look unless that opens right away. */
@Composable
private fun PhoneLanguageSetting(opensLanguagePage: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick, role = Role.Button)
            .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
    ) {
        Text(stringResource(Res.string.settings_language_open), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(
                if (opensLanguagePage) Res.string.settings_language_open_hint else Res.string.settings_language_open_steps,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The phone's language, then each language by its own name, so people find theirs in any language. */
@Composable
private fun LanguageOptions(picker: LanguageSetting.Picker, onSelect: (tag: String?) -> Unit) {
    Column(Modifier.selectableGroup()) {
        RadioOption(
            stringResource(Res.string.settings_language_phone),
            selected = picker.chosen == null,
            onClick = { onSelect(null) },
        )
        picker.languages.forEach { language ->
            RadioOption(language.name, selected = picker.chosen == language.tag, onClick = { onSelect(language.tag) })
        }
    }
}

/** The "Recipe updates" switch, and a way to the phone's settings when those keep it from working. */
@Composable
private fun NotificationChoices(choices: NotificationSetting.Choices, onChange: (Boolean) -> Unit, onOpenPhoneSettings: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = choices.recipeUpdates, onValueChange = onChange, role = Role.Switch)
            .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = MaterialTheme.spacing.medium)) {
            Text(stringResource(Res.string.settings_recipe_updates), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(Res.string.settings_recipe_updates_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = choices.recipeUpdates, onCheckedChange = null)
    }
    if (choices.blocked) {
        Column(Modifier.padding(horizontal = MaterialTheme.spacing.medium)) {
            Text(
                stringResource(Res.string.settings_notifications_blocked),
                // Read out by TalkBack and VoiceOver as soon as it appears.
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = onOpenPhoneSettings) {
                Text(stringResource(Res.string.settings_notifications_open_phone))
            }
        }
    }
}

/** One radio row; the whole row is the touch target and reads as a radio button. */
@Composable
private fun RadioOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            label,
            modifier = Modifier.padding(start = MaterialTheme.spacing.medium),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

private fun ThemeMode.label(): StringResource = when (this) {
    ThemeMode.SYSTEM -> Res.string.settings_theme_system
    ThemeMode.LIGHT -> Res.string.settings_theme_light
    ThemeMode.DARK -> Res.string.settings_theme_dark
}
