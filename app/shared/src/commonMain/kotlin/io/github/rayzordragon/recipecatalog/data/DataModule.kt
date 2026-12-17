package io.github.rayzordragon.recipecatalog.data

import org.koin.dsl.module

/**
 * Koin bindings for the data layer (ADR 4).
 *
 * The HTTP client lives as long as the app's process: Koin starts once and
 * keeps running across Android configuration changes, so ViewModels that
 * survive a rotation keep a working client.
 *
 * @param apiBaseUrl address of the recipe server, chosen by each app per build type.
 */
fun dataModule(apiBaseUrl: String) = module {
    single { createHttpClient() }
    single<RecipeRepository> { KtorRecipeRepository(get(), apiBaseUrl) }
}
