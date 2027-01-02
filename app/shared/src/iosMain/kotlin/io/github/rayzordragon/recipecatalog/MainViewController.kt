package io.github.rayzordragon.recipecatalog

import androidx.compose.ui.window.ComposeUIViewController
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.IosAppLanguage
import io.github.rayzordragon.recipecatalog.platform.IosDateFormat
import io.github.rayzordragon.recipecatalog.platform.IosLanguageNames
import io.github.rayzordragon.recipecatalog.platform.IosNumberFormat
import io.github.rayzordragon.recipecatalog.platform.IosShareService
import io.github.rayzordragon.recipecatalog.platform.PushNotifications
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * Entry point for the iOS app. The server address and the one for shared links
 * (RC-44) come from the app's Info.plist keys `ApiBaseUrl` and `ShareBaseUrl`,
 * which Config.xcconfig sets per build configuration.
 *
 * @param authService the Swift sign-in service, created once when the app starts.
 * @param push the Swift notifications service, likewise.
 */
fun MainViewController(authService: AuthService, push: PushNotifications) =
    ComposeUIViewController {
        App(
            apiBaseUrl = infoPlistText("ApiBaseUrl"),
            authService = authService,
            settingsPath = "${applicationSupportPath()}/settings.preferences_pb",
            draftPhotosPath = "${applicationSupportPath()}/draft-photos",
            languageNames = IosLanguageNames(),
            appLanguage = IosAppLanguage(),
            numberFormat = IosNumberFormat(),
            dateFormat = IosDateFormat(),
            push = push,
            shareService = IosShareService(baseUrl = infoPlistText("ShareBaseUrl")),
        )
    }

private fun infoPlistText(key: String): String =
    checkNotNull(NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String) { "$key is missing from Info.plist" }

/** Application Support, which iOS backs up but never shows the user. */
@OptIn(ExperimentalForeignApi::class)
private fun applicationSupportPath(): String {
    val directory: NSURL? = NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return checkNotNull(directory?.path) { "Application Support is not available" }
}
