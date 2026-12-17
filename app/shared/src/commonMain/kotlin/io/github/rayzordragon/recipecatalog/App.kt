package io.github.rayzordragon.recipecatalog

import androidx.compose.runtime.Composable
import io.github.rayzordragon.recipecatalog.account.accountModule
import io.github.rayzordragon.recipecatalog.data.dataModule
import io.github.rayzordragon.recipecatalog.designsystem.RecipeCatalogTheme
import io.github.rayzordragon.recipecatalog.navigation.AppNavigation
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.platformModule
import io.github.rayzordragon.recipecatalog.recipes.recipesModule
import org.koin.compose.KoinApplication
import org.koin.core.module.Module

/**
 * Every Koin module of the app (ADR 4). `AppModulesTest` verifies the whole
 * graph, so a missing binding fails the tests instead of the app.
 */
fun appModules(apiBaseUrl: String, authService: AuthService): List<Module> =
    listOf(dataModule(apiBaseUrl), platformModule(authService), recipesModule, accountModule)

/**
 * Root of the shared UI, used by both the Android and iOS apps. Starts Koin
 * with the platform's values; Swift and Android code never touch Koin (ADR 4).
 *
 * @param apiBaseUrl address of the recipe server, chosen by each app per build type.
 * @param authService the platform's sign-in, created once per process: Koin
 * starts once and keeps the first values it was given.
 */
@Composable
fun App(apiBaseUrl: String, authService: AuthService) {
    KoinApplication(application = { modules(appModules(apiBaseUrl, authService)) }) {
        RecipeCatalogTheme {
            AppNavigation()
        }
    }
}
