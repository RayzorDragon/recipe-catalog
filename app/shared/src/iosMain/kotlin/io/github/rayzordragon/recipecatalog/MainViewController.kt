package io.github.rayzordragon.recipecatalog

import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSBundle

/**
 * Entry point for the iOS app. The server address comes from the app's
 * Info.plist key `ApiBaseUrl`, which Config.xcconfig sets per build configuration.
 */
fun MainViewController() = ComposeUIViewController { App(apiBaseUrl = infoPlistApiBaseUrl()) }

private fun infoPlistApiBaseUrl(): String =
    checkNotNull(NSBundle.mainBundle.objectForInfoDictionaryKey("ApiBaseUrl") as? String) {
        "ApiBaseUrl is missing from Info.plist"
    }
