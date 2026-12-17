package io.github.rayzordragon.recipecatalog

import androidx.compose.runtime.Composable
import io.github.rayzordragon.recipecatalog.data.dataModule
import io.github.rayzordragon.recipecatalog.designsystem.RecipeCatalogTheme
import io.github.rayzordragon.recipecatalog.navigation.AppNavigation
import io.github.rayzordragon.recipecatalog.recipes.recipesModule
import org.koin.compose.KoinApplication
import org.koin.core.module.Module

/**
 * Every Koin module of the app (ADR 4). `AppModulesTest` verifies the whole
 * graph, so a missing binding fails the tests instead of the app.
 */
fun appModules(apiBaseUrl: String): List<Module> = listOf(dataModule(apiBaseUrl), recipesModule)

/**
 * Root of the shared UI, used by both the Android and iOS apps. Starts Koin
 * with the platform's values; Swift and Android code never touch Koin (ADR 4).
 *
 * @param apiBaseUrl address of the recipe server, chosen by each app per build type.
 */
@Composable
fun App(apiBaseUrl: String) {
    KoinApplication(application = { modules(appModules(apiBaseUrl)) }) {
        RecipeCatalogTheme {
            AppNavigation()
        }
    }
}
