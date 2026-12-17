package io.github.rayzordragon.recipecatalog

import androidx.compose.ui.window.ComposeUIViewController
import io.github.rayzordragon.recipecatalog.platform.AuthService
import platform.Foundation.NSBundle

/**
 * Entry point for the iOS app. The server address comes from the app's
 * Info.plist key `ApiBaseUrl`, which Config.xcconfig sets per build configuration.
 *
 * @param authService the Swift sign-in service, created once when the app starts.
 */
fun MainViewController(authService: AuthService) =
    ComposeUIViewController { App(apiBaseUrl = infoPlistApiBaseUrl(), authService = authService) }

private fun infoPlistApiBaseUrl(): String =
    checkNotNull(NSBundle.mainBundle.objectForInfoDictionaryKey("ApiBaseUrl") as? String) {
        "ApiBaseUrl is missing from Info.plist"
    }
