package io.github.rayzordragon.recipecatalog

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.setSingletonImageLoaderFactory
import io.github.rayzordragon.recipecatalog.account.accountModule
import io.github.rayzordragon.recipecatalog.data.PhotoLoaderFactory
import io.github.rayzordragon.recipecatalog.data.SettingsRepository
import io.github.rayzordragon.recipecatalog.data.ThemeMode
import io.github.rayzordragon.recipecatalog.data.dataModule
import io.github.rayzordragon.recipecatalog.designsystem.RecipeCatalogTheme
import io.github.rayzordragon.recipecatalog.designsystem.SystemBarsAppearance
import io.github.rayzordragon.recipecatalog.navigation.AppNavigation
import io.github.rayzordragon.recipecatalog.platform.AppLanguage
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.DateFormat
import io.github.rayzordragon.recipecatalog.platform.LanguageNames
import io.github.rayzordragon.recipecatalog.platform.LocalDateFormat
import io.github.rayzordragon.recipecatalog.platform.LocalNumberFormat
import io.github.rayzordragon.recipecatalog.platform.NumberFormat
import io.github.rayzordragon.recipecatalog.platform.PushNotifications
import io.github.rayzordragon.recipecatalog.platform.ShareService
import io.github.rayzordragon.recipecatalog.platform.platformModule
import io.github.rayzordragon.recipecatalog.recipes.recipesModule
import io.github.rayzordragon.recipecatalog.settings.settingsModule
import org.koin.compose.KoinApplication
import org.koin.compose.koinInject
import org.koin.core.module.Module

/**
 * Every Koin module of the app (ADR 4). `AppModulesTest` verifies the whole
 * graph, so a missing binding fails the tests instead of the app.
 */
fun appModules(
    apiBaseUrl: String,
    authService: AuthService,
    settingsPath: String,
    draftPhotosPath: String,
    languageNames: LanguageNames,
    appLanguage: AppLanguage,
    numberFormat: NumberFormat,
    push: PushNotifications,
    shareService: ShareService,
): List<Module> =
    listOf(
        dataModule(apiBaseUrl, settingsPath, draftPhotosPath),
        platformModule(authService, languageNames, appLanguage, numberFormat, push, shareService),
        recipesModule,
        accountModule,
        settingsModule,
        appModule,
    )

/**
 * Root of the shared UI, used by both the Android and iOS apps. Starts Koin
 * with the platform's values; Swift and Android code never touch Koin (ADR 4).
 *
 * @param apiBaseUrl address of the recipe server, chosen by each app per build type.
 * @param authService the platform's sign-in, created once per process: Koin
 * starts once and keeps the first values it was given.
 * @param settingsPath where the app keeps its settings file (RC-57): an
 * absolute path in the app's private storage, ending in `.preferences_pb`.
 * @param draftPhotosPath the folder for photos added to a recipe but not
 * uploaded yet (RC-50): an absolute path in the app's private storage.
 * @param languageNames the platform's names for languages (RC-108).
 * @param appLanguage the platform's setting for the app's language (RC-66), created once per process.
 * @param numberFormat how the phone writes decimals (RC-67).
 * @param dateFormat how the phone writes dates (RC-40).
 * @param push the phone's notifications (RC-41), created once per process.
 * @param shareService the phone's share sheet, for links to recipes (RC-44).
 */
@Composable
fun App(
    apiBaseUrl: String,
    authService: AuthService,
    settingsPath: String,
    draftPhotosPath: String,
    languageNames: LanguageNames,
    appLanguage: AppLanguage,
    numberFormat: NumberFormat,
    dateFormat: DateFormat,
    push: PushNotifications,
    shareService: ShareService,
) {
    KoinApplication(application = { modules(appModules(apiBaseUrl, authService, settingsPath, draftPhotosPath, languageNames, appLanguage, numberFormat, push, shareService)) }) {
        val photoLoader = koinInject<PhotoLoaderFactory>()
        setSingletonImageLoaderFactory(photoLoader::create)
        SyncPreferredLanguage()
        SyncPush()
        // The app root may read a repository directly: it knows every package (ADR 3).
        // Null until the settings file is read, a moment after launch.
        val settings = koinInject<SettingsRepository>()
        val themeMode by settings.themeMode.collectAsStateWithLifecycle(null)
        val matchWallpaper by settings.matchWallpaper.collectAsStateWithLifecycle(null)
        val darkTheme = isDarkTheme(themeMode ?: ThemeMode.SYSTEM, systemDark = isSystemInDarkTheme())
        themeMode?.let { SystemBarsAppearance(darkTheme = darkTheme, followSystem = it == ThemeMode.SYSTEM) }
        AppContent(darkTheme, themeKnown = themeMode != null && matchWallpaper != null, matchWallpaper = matchWallpaper == true) {
            CompositionLocalProvider(LocalNumberFormat provides numberFormat, LocalDateFormat provides dateFormat) {
                AppNavigation(push.recipeToOpen)
            }
        }
    }
}

/** Runs [PreferredLanguageSync] while the app is in the foreground. */
@Composable
private fun SyncPreferredLanguage() {
    val sync = koinInject<PreferredLanguageSync>()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(sync, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { sync.run() }
    }
}

/** Runs [PushSync] while the app is in front, so again after a permission question or the phone's settings. */
@Composable
private fun SyncPush() {
    val sync = koinInject<PushSync>()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(sync, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { sync.run() }
    }
}

/**
 * [content] in the app's theme. Until the user's choices are known
 * ([themeKnown]) it shows only the background, like the launch screen before
 * it, so the app never draws its first screen in the wrong theme (RC-61).
 * [matchWallpaper] uses the wallpaper's colors where the phone has them (RC-63).
 */
@Composable
internal fun AppContent(darkTheme: Boolean, themeKnown: Boolean, matchWallpaper: Boolean = false, content: @Composable () -> Unit) {
    RecipeCatalogTheme(darkTheme = darkTheme, matchWallpaper = matchWallpaper) {
        if (themeKnown) {
            content()
        } else {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
        }
    }
}

/** Whether to use the dark colors: the phone's choice for [ThemeMode.SYSTEM], otherwise the user's. */
internal fun isDarkTheme(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}
