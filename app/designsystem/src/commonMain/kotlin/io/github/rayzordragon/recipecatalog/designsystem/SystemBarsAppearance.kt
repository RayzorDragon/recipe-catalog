package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.runtime.Composable

/**
 * Makes what the platform draws around the app match its theme (RC-57): the
 * status and navigation bar icons on Android; on iOS the status bar and the
 * system's own sheets, such as Sign in with Apple. On Android 12 and later it
 * also sets the theme of the next launch screen (RC-61); on iOS and older
 * Android that always follows the phone.
 *
 * @param darkTheme whether the app shows its dark colors.
 * @param followSystem true when that's the phone's own setting rather than
 * the user's choice in the app.
 */
@Composable
expect fun SystemBarsAppearance(darkTheme: Boolean, followSystem: Boolean)
