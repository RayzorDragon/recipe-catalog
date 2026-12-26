package io.github.rayzordragon.recipecatalog.platform

import kotlinx.coroutines.flow.StateFlow

/**
 * The languages the app's own text exists in, as BCP 47 tags: English and
 * one per `composeResources/values-<lang>` folder. Android's
 * `locales_config.xml` and iOS's `CFBundleLocalizations` tell each phone's
 * settings the same list; `LocalizationTest` checks that they all match.
 */
val APP_LANGUAGES = listOf("en")

/**
 * The language the app is shown in, set apart from the phone's (RC-66). iOS
 * and Android 13+ have their own setting for this, so the app only opens it
 * ([openPhoneSettings]). Older Android has none: there the app offers a
 * picker and keeps the choice itself ([choose]). Each platform's entry point
 * passes one in (ADR 1, tier 1).
 */
interface AppLanguage {
    /** What can be chosen: [APP_LANGUAGES], except in tests. */
    val languages: List<String>

    /** True when the phone's settings have the app's language; [choose] is then not used. */
    val setInPhoneSettings: Boolean

    /**
     * True when [openPhoneSettings] opens the language setting itself. False
     * on iOS, whose link opens the app's page or, on some versions, the top of
     * Settings: people then need to be told where to look.
     */
    val opensLanguagePage: Boolean

    /**
     * The language picked in the app, or null to follow the phone. Always
     * null when [setInPhoneSettings]: the phone keeps that choice.
     */
    val chosen: StateFlow<String?>

    /**
     * The language the user wants now, as a BCP 47 tag: the one chosen for the
     * app, in it or in the phone's settings, otherwise the phone's first
     * language, even when the app has no text in it (RC-73).
     */
    fun current(): String

    /** Shows the app in [languageTag], one of [languages], or in the phone's language for null. */
    fun choose(languageTag: String?)

    /** Opens the phone's setting for this app's language. */
    fun openPhoneSettings()
}
